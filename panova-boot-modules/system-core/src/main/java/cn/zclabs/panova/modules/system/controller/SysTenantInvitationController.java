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

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantInvitationCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantInvitationQueryDTO;
import cn.zclabs.panova.modules.system.application.service.SysTenantInvitationService;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantInvitationVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 租户工作区发出邀请并查看处理状态，被邀请人在个人中心接受或拒绝邀请
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "租户邀请管理")
@RequestMapping("/sys/tenant-invitation")
public class SysTenantInvitationController {

    private final SysTenantInvitationService sysTenantInvitationService;

    /**
     * 提交加入当前租户的邀请请求，只有符合条件的账号才会收到邀请
     *
     * @param createDTO 邀请请求，携带查找方式和受邀人的登录标识
     * @return {@link R} 请求提交结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @PostMapping
    @SaCheckPermission(SysTenantInvitationService.INVITE_PERMISSION)
    @ApiLog(ApiLogMode.NO_BODY)
    @Operation(summary = "邀请已有账号加入租户", description = "按登录账号、已验证的手机号或邮箱提交邀请。两个发起入口共用限额，超限时返回 HTTP 429。")
    public R<Void> invite(@Valid @RequestBody SysTenantInvitationCreateDTO createDTO) {
        sysTenantInvitationService.inviteByIdentifier(createDTO.identityType(), createDTO.identifier());
        return R.ok();
    }

    /**
     * 分页查询租户发出的邀请，租户工作区固定查当前租户，平台工作区按传入的 {@code tenantId} 查询
     *
     * @param queryDTO 查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @PostMapping("/page")
    @SaCheckPermission(SysTenantInvitationService.INVITE_PERMISSION)
    @Operation(summary = "分页查询租户邀请", description = "分页返回当前租户发出的邀请及其处理状态；租户管理员仅能查询当前租户")
    public R<RPage<SysTenantInvitationVO>> page(@Valid @RequestBody SysTenantInvitationQueryDTO queryDTO) {
        return R.ok(sysTenantInvitationService.pageInvitations(queryDTO));
    }

    /**
     * 撤销一条待处理邀请，租户工作区只能撤销当前租户发出的邀请
     *
     * @param id 邀请 ID
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @DeleteMapping("/{id}")
    @SaCheckPermission(SysTenantInvitationService.INVITE_PERMISSION)
    @Operation(summary = "撤销租户邀请", description = "撤销一条尚未处理的邀请，撤销后被邀请人不能再接受")
    public R<Void> cancel(@PathVariable Long id) {
        sysTenantInvitationService.cancelInvitation(id);
        return R.ok();
    }

    /**
     * 分页查询当前登录用户收到的邀请
     *
     * @param queryDTO 分页参数
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @PostMapping("/me/page")
    @SaCheckLogin
    @Operation(summary = "分页查询我的邀请", description = "返回当前登录用户收到的租户邀请，待处理的排在前面")
    public R<RPage<SysTenantInvitationVO>> myPage(@Valid @RequestBody SysTenantInvitationQueryDTO queryDTO) {
        return R.ok(sysTenantInvitationService.pageMyInvitations(queryDTO));
    }

    /**
     * 统计当前登录用户收到的尚未到期的待处理邀请
     *
     * @return {@link R} 待处理邀请总数，响应数据为十进制字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @GetMapping("/me/pending-count")
    @SaCheckLogin
    @Operation(summary = "统计我的待处理邀请", description = "返回当前登录用户收到的尚未到期的待处理邀请总数，数据为十进制字符串")
    public R<Long> myPendingCount() {
        return R.ok(sysTenantInvitationService.countMyPendingInvitations());
    }

    /**
     * 被邀请人接受有效邀请后，建立成员关系并绑定租户基础角色
     *
     * @param id 邀请 ID
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @PostMapping("/{id}/accept")
    @SaCheckLogin
    @Operation(summary = "接受租户邀请", description = "同意后建立租户成员关系；邀请过期或租户不可用时拒绝")
    public R<Void> accept(@PathVariable Long id) {
        sysTenantInvitationService.acceptInvitation(id);
        return R.ok();
    }

    /**
     * 被邀请人拒绝有效邀请后，将邀请标记为已拒绝
     *
     * @param id 邀请 ID
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @PostMapping("/{id}/reject")
    @SaCheckLogin
    @Operation(summary = "拒绝租户邀请", description = "拒绝后加入流程结束，不建立成员关系")
    public R<Void> reject(@PathVariable Long id) {
        sysTenantInvitationService.rejectInvitation(id);
        return R.ok();
    }
}
