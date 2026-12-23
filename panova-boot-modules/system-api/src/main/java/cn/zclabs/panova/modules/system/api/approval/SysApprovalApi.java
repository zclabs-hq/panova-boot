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

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 供业务模块选择性调用的审批能力
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-19
 */
public interface SysApprovalApi {
    /**
     * 提交结果
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    enum Result {
        /**
         * 已启动审批
         */
        STARTED,
        /**
         * 符合自动通过条件
         */
        AUTO_APPROVED,
        /**
         * 未匹配审批流程
         */
        NO_FLOW
    }

    /**
     * 发起时的选人结果
     *
     * @param assigneeSelected 各节点选定的审批人
     * @param ccAppend         各节点追加的抄送人
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    record Selection(Map<String, List<Long>> assigneeSelected, Map<String, List<Long>> ccAppend) {
        /**
         * 使用流程预设人员
         *
         * @return {@link Selection} 未指定审批人与抄送人的选择
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-19
         */
        public static Selection empty() {
            return new Selection(Map.of(), Map.of());
        }
    }

    /**
     * 提交与试算共用的审批请求
     *
     * @param matter     业务事项编码
     * @param businessId 业务单据 ID
     * @param billNo     单据编号
     * @param orgId      业务组织 ID
     * @param deptId     归属部门 ID
     * @param variables  审批条件所需的业务变量
     * @param selection  发起时的选人结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    record Command(String matter, Long businessId, String billNo, Long orgId, Long deptId,
                   Map<String, Object> variables, Selection selection) {
    }

    /**
     * 需要同步到业务单据的审批状态
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    enum Status {
        /**
         * 审批中
         */
        IN_PROGRESS,
        /**
         * 退回发起人
         */
        BACK_TO_INITIATOR,
        /**
         * 审批通过
         */
        APPROVED,
        /**
         * 审批拒绝
         */
        REJECTED,
        /**
         * 审批终止
         */
        TERMINATED
    }

    /**
     * 通知单据所属模块的审批事件
     *
     * @param businessId 单据 ID
     * @param status     最新审批状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    record Event(Long businessId, Status status) {
    }

    /**
     * 提交业务单据审批
     *
     * @param command 审批请求
     * @return {@link Result} 提交结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    Result submit(Command command);

    /**
     * 按当前单据试算审批路径
     *
     * @param command 审批请求
     * @return {@link Object} 审批预览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    Object preview(Command command);

    /**
     * 撤销单据审批
     *
     * @param matter     事项编码
     * @param businessId 单据 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    void cancel(String matter, Long businessId);

    /**
     * 筛选已终止审批的单据
     *
     * @param matter 事项编码
     * @param ids    候选单据 ID
     * @return {@link Set} 已终止的单据 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    Set<Long> filterTerminatedDocuments(String matter, Collection<Long> ids);

    /**
     * 按审批查看权限筛选单据
     *
     * @param matter 事项编码
     * @param ids    候选单据 ID
     * @return {@link Set} 可查看的单据 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    Set<Long> filterViewableDocuments(String matter, Collection<Long> ids);

    /**
     * 判断当前用户是否可从审批中查看单据
     *
     * @param matter     事项编码
     * @param businessId 单据 ID
     * @return {@code boolean} 是否可查看
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    boolean canViewDocument(String matter, Long businessId);
}
