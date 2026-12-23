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

package cn.zclabs.panova.modules.system.api.approval;

/**
 * 审批结果和详情由单据所属模块处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-19
 */
public interface ApprovalDocumentHandler {
    /**
     * 声明当前单据处理的审批事项
     *
     * @return {@link String} 业务事项编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    String approvalMatter();

    /**
     * 按单据所属模块的规则读取审批详情
     *
     * @param id 单据 ID
     * @return {@link Object} 单据详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    Object loadApprovalDocument(Long id);

    /**
     * 将审批结果同步到业务单据
     *
     * @param event 单据和审批状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    void confirmApproval(SysApprovalApi.Event event);
}
