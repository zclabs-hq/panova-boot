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
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.ratelimit.RateLimit;
import cn.zclabs.panova.modules.system.application.dto.message.*;
import cn.zclabs.panova.modules.system.application.service.SysMessageDeliveryService;
import cn.zclabs.panova.modules.system.application.service.SysMessageSceneService;
import cn.zclabs.panova.modules.system.application.service.SysMessageService;
import cn.zclabs.panova.modules.system.application.service.SysUserService;
import cn.zclabs.panova.modules.system.controller.vo.message.*;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 发送记录：查看各渠道的投递结果、手动发送通知、取消预约
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "发送记录")
@RequestMapping("/sys/message")
public class SysMessageController {

    private final SysMessageDeliveryService sysMessageDeliveryService;
    private final SysMessageSceneService sysMessageSceneService;
    private final SysMessageService sysMessageService;
    private final SysUserService sysUserService;

    /**
     * 分页查询发送记录
     *
     * @param queryDTO 查询条件
     * @return {@link R} 发送记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @PostMapping("/page")
    @SaCheckPermission("sys:message-record:page")
    @Operation(summary = "分页查询发送记录",
        description = "默认返回当前工作区的消息，按计划发送时间倒序；平台具有租户查询权限时可查询指定租户或全部工作区的消息")
    public R<RPage<SysMessageVO>> page(@RequestBody SysMessageQueryDTO queryDTO) {
        return R.ok(sysMessageService.pageMessages(queryDTO));
    }

    /**
     * 按接收人分页查询投递明细
     *
     * @param id       消息 ID
     * @param queryDTO 分页、关键字、渠道和状态
     * @return {@link R} 接收人及其各渠道投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @PostMapping("/{id}/deliveries/page")
    @SaCheckPermission("sys:message-record:page")
    @Operation(summary = "按接收人分页查询投递明细", description = "每位接收人一行，带各渠道投递；关键字匹配名称、账号，或完整邮箱、手机号；地址只返回脱敏值")
    public R<RPage<SysMessageDeliveryReceiverVO>> pageDeliveries(@Parameter(description = "消息 ID") @PathVariable Long id,
                                                                 @RequestBody SysMessageDeliveryQueryDTO queryDTO) {
        return R.ok(sysMessageService.pageDeliveryReceivers(id, queryDTO));
    }

    /**
     * 查询投递统计
     *
     * @param id 消息 ID
     * @return {@link R} 接收人数和按渠道、状态的投递数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @GetMapping("/{id}/deliveries/stats")
    @SaCheckPermission("sys:message-record:page")
    @Operation(summary = "查询投递统计", description = "接收人数，以及按渠道和状态的投递数")
    public R<SysMessageDeliveryStatsVO> deliveryStats(@Parameter(description = "消息 ID") @PathVariable Long id) {
        return R.ok(sysMessageService.getDeliveryStats(id));
    }

    /**
     * 查看一条投递的完整接收地址
     *
     * @param id         消息 ID
     * @param deliveryId 投递 ID
     * @return {@link R} 完整地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @GetMapping("/{id}/deliveries/{deliveryId}/address")
    @RateLimit(key = "'message:delivery-address:' + #currentUserId", max = 30)
    @SaCheckPermission("sys:message-record:view-address")
    @Operation(summary = "查看投递的完整地址", description = "返回邮件或短信投递的完整邮箱、手机号，每次查看记入操作日志；站内信没有地址")
    public R<SysMessageDeliveryAddressVO> getDeliveryAddress(@Parameter(description = "消息 ID") @PathVariable Long id,
                                                             @Parameter(description = "投递 ID") @PathVariable Long deliveryId) {
        return R.ok(sysMessageDeliveryService.getDeliveryAddress(id, deliveryId));
    }

    /**
     * 手动发送表单的下拉选项
     *
     * @return {@link R} 手动发送场景、接收人可选项和渠道账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @GetMapping("/manual/options")
    @SaCheckPermission("sys:message-record:send")
    @Operation(summary = "查询手动发送选项", description = "返回手动发送场景、当前工作区的接收人可选项和渠道账号")
    public R<SysMessageManualSendOptionsVO> manualOptions() {
        return R.ok(SysMessageManualSendOptionsVO.builder()
            .scene(sysMessageSceneService.getScene(SysNoticeMessageSceneProvider.MANUAL.code()))
            .receivers(sysUserService.getContextOptions())
            .channels(sysMessageSceneService.listChannelOptions())
            .build());
    }

    /**
     * 手动发送通知
     *
     * @param sendDTO 发送内容
     * @return {@link R} 消息 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @PostMapping("/manual")
    @SaCheckPermission("sys:message-record:send")
    @Operation(summary = "手动发送通知", description = "保存本次范围、渠道和正文，不修改公共场景；可以预约发送时间")
    public R<Long> sendManual(@Valid @RequestBody SysMessageManualSendDTO sendDTO) {
        return R.ok(sysMessageService.sendManual(sendDTO));
    }

    /**
     * 取消尚未开始处理的消息
     *
     * @param id 消息 ID
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @PostMapping("/{id}/cancel")
    @SaCheckPermission("sys:message-record:cancel")
    @Operation(summary = "取消发送", description = "只能取消等待发送时间或等待处理的消息")
    public R<Void> cancel(@Parameter(description = "消息 ID") @PathVariable Long id) {
        sysMessageService.cancelMessage(id);
        return R.ok();
    }

    /**
     * 修改手动预约的发送时间
     *
     * @param id            消息 ID
     * @param rescheduleDTO 新的发送时间
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @PutMapping("/{id}/send-at")
    @SaCheckPermission("sys:message-record:send")
    @Operation(summary = "修改发送时间", description = "只能修改尚未开始处理的手动预约，新时间须晚于当前时间")
    public R<Void> reschedule(@Parameter(description = "消息 ID") @PathVariable Long id,
                              @Valid @RequestBody SysMessageRescheduleDTO rescheduleDTO) {
        sysMessageService.rescheduleMessage(id, rescheduleDTO.sendAt(), rescheduleDTO.version());
        return R.ok();
    }

    /**
     * 重试一条失败的投递
     *
     * @param id         消息 ID
     * @param deliveryId 投递 ID
     * @param retryDTO   操作原因
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @PostMapping("/{id}/deliveries/{deliveryId}/retry")
    @SaCheckPermission("sys:message-record:retry")
    @Operation(summary = "重试投递", description = "按当前的账号、模板和设置重新生成内容后发送，尝试次数清零")
    public R<Void> retry(@Parameter(description = "消息 ID") @PathVariable Long id,
                         @Parameter(description = "投递 ID") @PathVariable Long deliveryId,
                         @Valid @RequestBody SysMessageDeliveryRetryDTO retryDTO) {
        sysMessageDeliveryService.retryDelivery(id, deliveryId, retryDTO.reason());
        return R.ok();
    }

    /**
     * 查询平台发送记录可选择的租户
     *
     * @param keyword 名称或编码
     * @return {@link R} 租户 ID 与名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @GetMapping("/tenants")
    @SaCheckPermission("sys:message-record:tenant-query")
    @Operation(summary = "搜索发送记录所属租户", description = "仅平台可用，按关键字搜索租户，最多返回 20 个租户的 ID 与名称，供发送记录筛选使用")
    public R<java.util.Map<Long, String>> tenantOptions(
        @Parameter(description = "租户名称或编码，留空时返回前 20 个租户") @RequestParam(required = false) String keyword) {
        return R.ok(sysMessageService.getRecordTenantOptions(keyword));
    }
}
