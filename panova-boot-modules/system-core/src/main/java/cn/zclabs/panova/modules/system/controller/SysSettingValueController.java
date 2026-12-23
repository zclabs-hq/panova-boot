/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev). All rights reserved.
 *
 * This file is part of Panova and is licensed under the Panova Source License, Version 1.0.
 * Free for personal, non-commercial study and internal, non-production evaluation only.
 * Commercial use, production deployment, and customer delivery require prior authorization.
 *
 * Provided "AS IS", without warranty of any kind.
 * See the LICENSE file in the repository root for full terms and authorization requests.
 */

package cn.zclabs.panova.modules.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueRestoreDTO;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueSaveDTO;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.application.service.SysSettingValueService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingViewVO;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * 平台设置控制器，提供强类型平台值与指定租户值接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "系统设置")
@RequestMapping("/sys/setting-value")
public class SysSettingValueController {

    private final SysFileService sysFileService;
    private final SysSettingValueService sysSettingValueService;

    /**
     * @return {@link R} 平台生效设置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @GetMapping("/platform")
    @SaCheckPermission("sys:setting-value:read")
    @Operation(summary = "查询平台设置", description = "按代码默认值与平台已保存值逐字段合并，返回全部强类型设置组与编辑版本元数据")
    public R<SysSettingViewVO> getPlatformSettings() {
        return R.ok(sysSettingValueService.getPlatformSettingsForEdit());
    }

    /**
     * @param tenantId 租户 ID
     * @return {@link R} 指定租户生效设置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @GetMapping("/tenant/{tenantId}")
    @SaCheckPermission("sys:setting-value:read")
    @Operation(summary = "查询指定租户设置", description = "按默认值、平台值和指定租户值逐字段合并，同时返回字段可见性、编辑能力和取值来源")
    public R<SysSettingViewVO> getTenantSettings(@PathVariable Long tenantId) {
        return R.ok(sysSettingValueService.getTenantSettings(tenantId));
    }

    /**
     * @param saveDTO 设置组保存请求
     * @return {@link R} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @PutMapping("/platform")
    @SaCheckPermission("sys:setting-value:update")
    @Operation(summary = "保存平台设置组", description = "按 settingKey 保存对应设置组的完整对象，作为未覆盖租户字段的继承来源")
    public R<Long> savePlatform(@Valid @RequestBody SysSettingValueSaveDTO saveDTO) {
        return R.ok(sysSettingValueService.savePlatform(saveDTO));
    }

    /**
     * @param tenantId 租户 ID
     * @param saveDTO  设置组保存请求
     * @return {@link R} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @PutMapping("/tenant/{tenantId}")
    @SaCheckPermission("sys:setting-value:update")
    @Operation(summary = "保存指定租户设置组", description = "按 settingKey 与字段访问策略保存指定租户的设置组；平台专属字段不会写入租户值")
    public R<Long> saveTenant(@PathVariable Long tenantId, @Valid @RequestBody SysSettingValueSaveDTO saveDTO) {
        return R.ok(sysSettingValueService.saveTenant(tenantId, saveDTO));
    }

    /**
     * @param tenantId   租户 ID
     * @param restoreDTO 设置组编码及预期覆盖记录 ID 和版本
     * @return {@link R} 是否发生变化
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @DeleteMapping("/tenant/{tenantId}")
    @SaCheckPermission("sys:setting-value:update")
    @Operation(summary = "恢复指定租户设置组继承", description = "校验原覆盖记录 ID 和版本后删除指定租户该设置组的覆盖值")
    public R<Boolean> removeTenantValue(@PathVariable Long tenantId,
                                        @Valid @RequestBody SysSettingValueRestoreDTO restoreDTO) {
        return R.ok(sysSettingValueService.removeTenantValue(tenantId, restoreDTO.settingKey(), restoreDTO.id(),
            restoreDTO.version()));
    }

    /**
     * 上传邮件页眉 Logo，返回的文件 ID 由前端写入消息设置后随设置一起保存
     * 文件归属当前工作区：平台上传的 Logo 可供平台和沿用平台设置的租户使用，租户上传的仅本租户可用
     *
     * @param file Logo 图片
     * @return {@link R} 登记后的文件
     * @throws IOException 读取上传内容失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @PostMapping(value = "/message/email-logo", consumes = "multipart/form-data")
    @SaCheckPermission(value = {"sys:setting-value:update", "sys:tenant-setting:update"}, mode = SaMode.OR)
    @Operation(summary = "上传邮件 Logo", description = "仅接受 PNG、JPEG、GIF，大小不超过 512KB")
    public R<SysFileVO> uploadEmailLogo(@RequestPart("file") MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > MessageSetting.EMAIL_LOGO_MAX_BYTES) {
            throw BizException.i18n("message.setting.logo-too-large", MessageSetting.EMAIL_LOGO_MAX_KB);
        }
        if (!MessageSetting.isEmailLogoType(file.getContentType())) {
            throw BizException.i18n("message.setting.logo-type");
        }
        try (InputStream stream = file.getInputStream()) {
            SysFileUploadDTO dto = SysFileUploadDTO.builder()
                .name(file.getOriginalFilename())
                .businessModule(SystemFileTypes.EMAIL_LOGO.module())
                .businessType(SystemFileTypes.EMAIL_LOGO.type())
                .build();
            return R.ok(sysFileService.create(dto, stream));
        }
    }

    /**
     * 获取当前请求识别到的客户端真实 IP，供 IP 白名单设置页展示当前访问来源提示
     *
     * @return {@link R} 客户端 IP 地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @GetMapping("/client-ip")
    @SaCheckPermission(value = {"sys:setting-value:read", "sys:tenant-setting:read"}, mode = SaMode.OR)
    @Operation(summary = "查询当前客户端 IP", description = "返回服务端识别到的当前请求来源 IP，便于管理员配置 IP 白名单时核对当前访问来源")
    public R<String> getClientIp() {
        return R.ok(IpUtils.getClientIp());
    }
}
