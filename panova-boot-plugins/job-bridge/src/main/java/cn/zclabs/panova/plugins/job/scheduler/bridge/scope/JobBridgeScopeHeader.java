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

package cn.zclabs.panova.plugins.job.scheduler.bridge.scope;

import java.util.List;

/**
 * 管理请求正文中发给 {@code panova-job-server} 的数据范围和地址权限
 *
 * @param executor                     执行器（job.executor）读写数据范围
 * @param task                         任务（job.task）读写数据范围
 * @param execution                    执行记录（job.execution）读写数据范围
 * @param canUseExternalTriggerAddress 调用方是否拥有分组外触发地址所需的执行器编辑权限
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobBridgeScopeHeader(ResourceScope executor,
                                   ResourceScope task,
                                   ResourceScope execution,
                                   boolean canUseExternalTriggerAddress) {

    /**
     * 单个数据资源的读写规则对
     *
     * @param read  读范围规则
     * @param write 写范围规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public record ResourceScope(ScopeRule read, ScopeRule write) {
    }

    /**
     * 单个动作的数据范围模式及自定义筛选树列表（多角色之间按 OR 合并）
     *
     * @param mode    范围模式（ALL、NONE 或 CUSTOM）
     * @param filters CUSTOM 模式下的筛选表达式根节点集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public record ScopeRule(ScopeMode mode, List<FilterNode> filters) {
    }

    /**
     * 跨进程传递的数据范围模式
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public enum ScopeMode {
        /**
         * 全量可见或可写
         */
        ALL,

        /**
         * 不可见或不可写任何行
         */
        NONE,

        /**
         * 按允许参与筛选的字段和对应规则过滤
         */
        CUSTOM
    }

    /**
     * 结构化筛选表达式节点，兼容 Panova {@code FilterExpression} 的分组与规则树结构
     *
     * @param nodeType 节点类型（GROUP 或 RULE）
     * @param logic    分组连接符（AND 或 OR）
     * @param children 子节点集合
     * @param fieldKey 允许参与筛选的字段标识
     * @param operator 筛选操作符名称
     * @param value    筛选比较值（标量、数组或双端区间）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public record FilterNode(String nodeType,
                             String logic,
                             List<FilterNode> children,
                             String fieldKey,
                             String operator,
                             Object value) {
    }
}
