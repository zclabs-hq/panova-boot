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
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelTestDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysMessageChannelService;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageChannelDriverVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageChannelVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 邮件、短信渠道账号，仅平台工作区可用；密钥只写不读
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "消息渠道配置")
@RequestMapping("/sys/message-channel")
public class SysMessageChannelController
    extends AbstractController<SysMessageChannelVO, SysMessageChannelQueryDTO, SysMessageChannelCreateDTO, SysMessageChannelUpdateDTO, SysMessageChannelService> {

    private final SysMessageChannelService sysMessageChannelService;

    @Override
    protected SysMessageChannelService service() {
        return sysMessageChannelService;
    }

    /**
     * 已启用的驱动及配置项
     *
     * @return {@link R} 驱动
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @GetMapping("/drivers")
    @SaCheckPermission("sys:message-channel:page")
    @Operation(summary = "查询渠道驱动", description = "返回已启用插件提供的驱动、配置项和服务商能力，用于渲染账号表单")
    public R<List<SysMessageChannelDriverVO>> listDrivers() {
        return R.ok(sysMessageChannelService.listDrivers());
    }

    /**
     * 启用或停用渠道账号
     *
     * @param id        账号 ID
     * @param updateDTO 目标状态
     * @return {@link R} 空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @PatchMapping("/{id}/status")
    @SaCheckPermission("sys:message-channel:update")
    @Operation(summary = "启用或停用渠道账号", description = "停用后不再发送新消息，等待重试的投递记为失败；默认账号不能停用")
    public R<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody SysEnableStatusUpdateDTO updateDTO) {
        sysMessageChannelService.updateStatus(id, updateDTO.getStatus());
        return R.ok();
    }

    /**
     * 设为默认账号
     *
     * @param id 账号 ID
     * @return {@link R} 空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @PatchMapping("/{id}/default")
    @SaCheckPermission("sys:message-channel:update")
    @Operation(summary = "设为默认账号", description = "默认账号是该渠道类型未绑定账号的场景的实际投递路线，改变默认账号即改变这些场景的发送账号；场景显式绑定的账号不变")
    public R<Void> setDefault(@PathVariable Long id) {
        sysMessageChannelService.setDefault(id);
        return R.ok();
    }

    /**
     * 连接测试
     *
     * @param testDTO 测试配置
     * @return {@link R} 空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @PostMapping("/test")
    @RateLimit(key = "'message-channel:test:' + #currentUserId", max = 5)
    @SaCheckPermission("sys:message-channel:test")
    @Operation(summary = "渠道连接测试", description = "连接服务商并完成认证，不发送消息，也不保存配置")
    public R<Void> test(@RequestBody SysMessageChannelTestDTO testDTO) {
        sysMessageChannelService.test(testDTO);
        return R.ok();
    }
}
