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
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.infrastructure.ratelimit.RateLimit;
import cn.zclabs.panova.infrastructure.scaffold.AbstractController;
import cn.zclabs.panova.modules.system.application.dto.SysEnableStatusUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageTestDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysFileStorageService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageDriverVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 文件存储配置，仅平台工作区可用；密钥只写不读
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "存储配置")
@RequestMapping("/sys/file-storage")
public class SysFileStorageController
    extends AbstractController<SysFileStorageVO, SysFileStorageQueryDTO, SysFileStorageCreateDTO, SysFileStorageUpdateDTO, SysFileStorageService> {

    private final SysFileStorageService sysFileStorageService;

    @Override
    protected SysFileStorageService service() {
        return sysFileStorageService;
    }

    /**
     * 已启用的驱动及配置项
     *
     * @return {@link R} 驱动列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @GetMapping("/drivers")
    @SaCheckPermission("sys:file-storage:page")
    @Operation(summary = "查询存储驱动", description = "返回已启用插件提供的驱动及其配置项，用于渲染存储配置表单")
    public R<List<SysFileStorageDriverVO>> listDrivers() {
        return R.ok(sysFileStorageService.listDrivers());
    }

    /**
     * 启用或停用存储
     *
     * @param id        配置 ID
     * @param updateDTO 目标状态
     * @return {@link R} 无数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @PatchMapping("/{id}/status")
    @SaCheckPermission("sys:file-storage:update")
    @Operation(summary = "启用或停用存储", description = "停用后不再接收新上传，已有文件仍可读取；默认存储不能停用")
    public R<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody SysEnableStatusUpdateDTO updateDTO) {
        sysFileStorageService.updateStatus(id, updateDTO.getStatus());
        return R.ok();
    }

    /**
     * 设为平台默认存储
     *
     * @param id 配置 ID
     * @return {@link R} 无数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @PatchMapping("/{id}/default")
    @SaCheckPermission("sys:file-storage:update")
    @Operation(summary = "设为默认存储", description = "未指定存储的租户将新文件上传到默认存储；只能选择已启用的存储")
    public R<Void> setDefault(@PathVariable Long id) {
        sysFileStorageService.setDefault(id);
        return R.ok();
    }

    /**
     * 连接测试
     *
     * @param testDTO 表单中的配置
     * @return {@link R} 无数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @PostMapping("/test")
    @RateLimit(key = "'file-storage:test:' + #currentUserId", max = 30)
    @SaCheckPermission("sys:file-storage:test")
    @Operation(summary = "存储连接测试", description = "写入、读取并删除一个探针对象，不保存配置")
    public R<Void> test(@RequestBody SysFileStorageTestDTO testDTO) {
        sysFileStorageService.test(testDTO);
        return R.ok();
    }
}
