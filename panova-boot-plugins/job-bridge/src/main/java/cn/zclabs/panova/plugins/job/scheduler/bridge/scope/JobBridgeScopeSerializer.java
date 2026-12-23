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

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimits;
import cn.zclabs.panova.plugins.job.scheduler.bridge.constants.JobDataResources;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeHeader.FilterNode;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeHeader.ResourceScope;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeHeader.ScopeMode;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeHeader.ScopeRule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 计算用户对调度数据的读写范围，供调度服务检查
 * <p>
 * 读取当前登录用户在 {@code job.executor}、{@code job.task}、{@code job.execution} 上的读写规则，
 * 合并为管理请求中的 {@link JobBridgeScopeHeader}，没有写权限时在主应用拒绝请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Slf4j
@RequiredArgsConstructor
public class JobBridgeScopeSerializer {

    /**
     * 使用分组外触发地址所需的执行器编辑权限标识
     */
    public static final String EXECUTOR_UPDATE_PERMISSION = "job:executor:update";

    /**
     * 调度协议允许的分组嵌套层数，对应系统设置 maxDepth
     */
    private static final int MAX_FILTER_DEPTH = 10;

    /**
     * 调度协议允许每个角色分支包含的规则数，对应系统设置 maxRules
     */
    private static final int MAX_FILTER_RULES = 200;

    /**
     * 调度协议允许一条规则包含的筛选值数量，对应系统设置 maxMultiValues
     */
    private static final int MAX_FILTER_MULTI_VALUES = 500;

    /**
     * 主应用角色数据范围运行时提供方
     */
    private final ObjectProvider<DataScopeRuntimeProvider> runtimeProviderProvider;

    /**
     * 主应用高级筛选上限提供方，与主系统筛选编译使用同一套生效上限
     */
    private final ObjectProvider<TableFilterLimitProvider> limitProviderProvider;

    /**
     * 确认当前调用方为已登录的平台工作区用户
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public void assertPlatformUser() {
        WorkspaceContextGuard.assertPlatform();
        Long userId = UserContextHolder.require().userId();
        if (userId == null || userId <= 0) {
            throw BizException.of(ResultCode.API_PERMISSION_DENIED);
        }
    }

    /**
     * 计算当前平台用户的三项调度资源读写范围及外部触发地址权限标识
     *
     * @return {@link JobBridgeScopeHeader} 数据范围快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobBridgeScopeHeader buildHeader() {
        assertPlatformUser();
        ResourceScope executor = resourceScope(JobDataResources.EXECUTOR);
        ResourceScope task = resourceScope(JobDataResources.TASK);
        ResourceScope execution = resourceScope(JobDataResources.EXECUTION);
        boolean canUseExternalAddress = StpUtil.isLogin() && StpUtil.hasPermission(EXECUTOR_UPDATE_PERMISSION);
        return new JobBridgeScopeHeader(executor, task, execution, canUseExternalAddress);
    }

    /**
     * 校验指定调度资源在当前快照下具备写范围，全无权限时本地直接拒绝
     *
     * @param header       当前请求的数据范围快照
     * @param resourceCode 调度资源编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public void requireWritableScope(JobBridgeScopeHeader header, String resourceCode) {
        ResourceScope target = switch (resourceCode) {
            case JobDataResources.EXECUTOR -> header.executor();
            case JobDataResources.TASK -> header.task();
            case JobDataResources.EXECUTION -> header.execution();
            default -> null;
        };
        if (target == null || target.write() == null || target.write().mode() == ScopeMode.NONE) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }
    }

    /**
     * 计算单个调度资源的读与写范围规则
     *
     * @param resourceCode 资源编码
     * @return {@link ResourceScope} 读写规则对
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private ResourceScope resourceScope(String resourceCode) {
        return new ResourceScope(
            ruleOf(resourceCode, DataScopeAction.READ),
            ruleOf(resourceCode, DataScopeAction.WRITE));
    }

    /**
     * 合并同一资源动作下的多角色授权规则；调度核心表无归属列，仅认可 ALL 与 CUSTOM_FILTER
     * <p>
     * 任一 CUSTOM_FILTER 分支中存在超限、空节点或无法转换的子节点时，整条分支按失效拒绝，不丢弃局部限制条件
     *
     * @param resourceCode 资源编码
     * @param action       READ 或 WRITE
     * @return {@link ScopeRule} 合并各角色后得到的数据范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private ScopeRule ruleOf(String resourceCode, DataScopeAction action) {
        // 1. 查询当前用户在目标资源与动作上的角色数据范围分配列表
        DataScopeRuntimeProvider provider = runtimeProviderProvider == null ? null : runtimeProviderProvider.getIfAvailable();
        if (provider == null) {
            return new ScopeRule(ScopeMode.NONE, List.of());
        }
        List<DataScopeAssignment> assignments = provider.listAssignments(resourceCode, action);
        if (ObjectUtils.isEmpty(assignments)) {
            return new ScopeRule(ScopeMode.NONE, List.of());
        }

        // 2. 合并各角色的授权，有无条件的 ALL 即可访问全部数据，否则逐个转换角色的筛选条件
        TableFilterLimits limits = effectiveLimits();
        List<FilterNode> customFilters = new ArrayList<>();
        for (DataScopeAssignment assignment : assignments) {
            if (assignment == null) {
                continue;
            }
            DataScopeType type = assignment.type();
            boolean hasFilter = assignment.filter() != null && ObjectUtils.isNotEmpty(assignment.filter().getChildren());
            if (type == DataScopeType.ALL) {
                // ALL 不允许附加筛选条件，误配置筛选时当前分支作废
                if (!hasFilter) {
                    return new ScopeRule(ScopeMode.ALL, List.of());
                }
                continue;
            }
            if (type == DataScopeType.CUSTOM_FILTER && hasFilter) {
                try {
                    customFilters.add(convertBranch(assignment.filter(), limits));
                } catch (IllegalArgumentException ex) {
                    log.warn("调度数据范围规则转换失败，已拒绝当前角色分支: resourceCode={}, action={}, reason={}",
                        resourceCode, action, ex.getMessage());
                }
            }
        }

        // 3. 只保留有效角色的筛选条件，所有角色都无有效规则时拒绝访问
        if (customFilters.isEmpty()) {
            return new ScopeRule(ScopeMode.NONE, List.of());
        }
        return new ScopeRule(ScopeMode.CUSTOM, List.copyOf(customFilters));
    }

    /**
     * 取系统配置和调度协议两者中较小的筛选上限
     *
     * @return {@link TableFilterLimits} 生效上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private TableFilterLimits effectiveLimits() {
        TableFilterLimitProvider provider = limitProviderProvider == null ? null : limitProviderProvider.getIfAvailable();
        TableFilterLimits configured = provider == null ? TableFilterLimits.defaults() : provider.currentLimits();
        if (configured == null) {
            return new TableFilterLimits(0, 0, 0, 0);
        }
        return new TableFilterLimits(
            Math.min(configured.maxDepth(), MAX_FILTER_DEPTH),
            Math.min(configured.maxRules(), MAX_FILTER_RULES),
            configured.maxSorts(),
            Math.min(configured.maxMultiValues(), MAX_FILTER_MULTI_VALUES));
    }

    /**
     * 完整转换单个角色的授权筛选树，任一子节点不合法或超限时抛出异常以拒绝整条分支
     *
     * @param root   角色筛选树根节点
     * @param limits 当前生效的复杂度上限
     * @return {@link FilterNode} 完整的桥接筛选树
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static FilterNode convertBranch(FilterExpression.Group root, TableFilterLimits limits) {
        if (limits.maxDepth() <= 0 || limits.maxRules() <= 0 || limits.maxMultiValues() <= 0) {
            throw new IllegalArgumentException("invalid filter limits");
        }
        return new BranchConverter(limits).convertGroup(root, 1);
    }

    /**
     * 转换单个角色的筛选条件，分组深度与规则数量的计算方式与 {@code FilterExpressionCompilation} 一致
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static final class BranchConverter {

        /**
         * 当前分支生效的复杂度上限
         */
        private final TableFilterLimits limits;

        /**
         * 当前分支已转换的规则条数
         */
        private int ruleCount;

        /**
         * 构造分支转换器
         *
         * @param limits 复杂度上限
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private BranchConverter(TableFilterLimits limits) {
            this.limits = limits;
        }

        /**
         * 严格转换筛选分组节点，空分组、非法连接符、超深或含非法子节点时整支拒绝
         *
         * @param group 分组节点
         * @param depth 当前分组层数，根节点为 1
         * @return {@link FilterNode} 转换后的分组节点
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private FilterNode convertGroup(FilterExpression.Group group, int depth) {
            // 1. 校验分组节点类型、嵌套深度上限、逻辑连接符与非空子节点
            if (group == null || group.getNodeType() != FilterExpression.NodeType.GROUP) {
                throw new IllegalArgumentException("invalid group node");
            }
            if (depth > limits.maxDepth()) {
                throw new IllegalArgumentException("filter depth %d exceeds limit %d".formatted(depth, limits.maxDepth()));
            }
            if (group.getLogic() == null) {
                throw new IllegalArgumentException("group logic is required");
            }
            if (ObjectUtils.isEmpty(group.getChildren())) {
                throw new IllegalArgumentException("group children cannot be empty");
            }

            // 2. 递归转换子分组与叶子规则，组装不可变桥接分组节点
            List<FilterNode> children = new ArrayList<>(group.getChildren().size());
            for (FilterExpression child : group.getChildren()) {
                if (child instanceof FilterExpression.Group childGroup) {
                    children.add(convertGroup(childGroup, depth + 1));
                } else if (child instanceof FilterExpression.Rule rule) {
                    children.add(convertRule(rule));
                } else {
                    throw new IllegalArgumentException("unsupported or null child node");
                }
            }
            return new FilterNode(FilterExpression.NodeType.GROUP.name(), group.getLogic().name(),
                List.copyOf(children), null, null, null);
        }

        /**
         * 严格转换单条规则节点，校验规则条数、字段名、操作符与多选值数量上限
         *
         * @param rule 规则节点
         * @return {@link FilterNode} 转换后的规则节点
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private FilterNode convertRule(FilterExpression.Rule rule) {
            // 1. 校验规则节点类型、累计规则总数上限及字段与操作符必填
            if (rule.getNodeType() != FilterExpression.NodeType.RULE) {
                throw new IllegalArgumentException("invalid rule node");
            }
            ruleCount++;
            if (ruleCount > limits.maxRules()) {
                throw new IllegalArgumentException("filter rules exceed limit %d".formatted(limits.maxRules()));
            }
            if (StringUtils.isBlank(rule.getFieldKey()) || rule.getOperator() == null) {
                throw new IllegalArgumentException("rule fieldKey and operator are required");
            }

            // 2. 校验多值操作符集合非空且不超过单条多值上限，输出桥接规则节点
            if (rule.getOperator() == FilterOperator.IN || rule.getOperator() == FilterOperator.NOT_IN) {
                if (!(rule.getValue() instanceof Collection<?> values) || values.isEmpty()
                    || values.size() > limits.maxMultiValues()) {
                    throw new IllegalArgumentException("multi-value rule exceeds limit or is empty");
                }
            }
            return new FilterNode(FilterExpression.NodeType.RULE.name(), null, null,
                rule.getFieldKey(), rule.getOperator().name(), rule.getValue());
        }
    }
}
