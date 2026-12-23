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

package cn.zclabs.panova.infrastructure.datascope.write;

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.datascope.DataScopeOwnershipBuilder;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;

/**
 * 在操作外部系统前预校验 WRITE 归属范围，仅检查归属人、组织和部门
 * 完整授权筛选由 {@link DataScopeWriteVerifyInnerInterceptor} 在写入后复查，普通保存无需调用本组件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Component
public class DataScopeWriteGuard {

    /**
     * 合并角色结构范围的归属计算器
     */
    private final DataScopeOwnershipBuilder ownershipBuilder;

    /**
     * 注入归属范围构建器
     *
     * @param ownershipBuilder 归属范围构建器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Autowired
    public DataScopeWriteGuard(DataScopeOwnershipBuilder ownershipBuilder) {
        this.ownershipBuilder = ownershipBuilder;
    }

    /**
     * 兼容仅传资源目录与运行时提供方的构造方式
     *
     * @param dataResourceRegistry 数据资源目录
     * @param runtimeProvider      运行时授权范围提供方
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public DataScopeWriteGuard(DataResourceRegistry dataResourceRegistry, DataScopeRuntimeProvider runtimeProvider) {
        this(new DataScopeOwnershipBuilder(dataResourceRegistry, runtimeProvider));
    }

    /**
     * 校验单条记录的归属是否符合 WRITE 结构范围
     * <p>
     * 归属字段可为空，空值不匹配对应维度；归属人、组织或部门任一维度命中即可通过预校验
     *
     * @param resourceCode   已注册的数据资源编码
     * @param ownerId        归属人 ID，可为空
     * @param organizationId 组织 ID，可为空
     * @param departmentId   部门 ID，可为空
     * @throws BizException             非豁免上下文不完整、工作区不匹配、缺少 WRITE 授权或归属越权时
     * @throws IllegalArgumentException 数据资源编码未注册时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public void assertCreatable(String resourceCode, Long ownerId, Long organizationId, Long departmentId) {
        assertCreatable(resourceCode, List.of(new Ownership(ownerId, organizationId, departmentId)));
    }

    /**
     * 批量检查去重后的记录归属，任一项越权则整批拒绝
     * 空集合或 UNSCOPED 跳过，其余调用须有完整身份；授权筛选留待写入后复查
     *
     * @param resourceCode 已注册的数据资源编码
     * @param ownerships   拟写入记录的归属集合，{@code null} 或空集合无需校验
     * @throws BizException             非豁免上下文不完整、工作区不匹配、缺少 WRITE 授权或任一归属越权时
     * @throws IllegalArgumentException 数据资源编码未注册时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public void assertCreatable(String resourceCode, Collection<Ownership> ownerships) {
        // 1. 空集合和明确声明 UNSCOPED 的调用无需校验，其余调用必须具备完整身份
        if (ObjectUtils.isEmpty(ownerships)) {
            return;
        }
        DataScopeContext context = DataScopeContextHolder.get();
        if (context != null && context.isUnscoped()) {
            return;
        }
        // 数据范围或用户上下文缺失时拒绝写入，不能从空身份推导默认授权
        if (context == null || !context.isComplete() || !UserContextHolder.isPresent()) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }

        // 2. 合并 WRITE 结构归属范围，缺少有效授权或工作区不匹配时拒绝写入
        DataScopeOwnershipBuilder.AllowedOwnership ownership = ownershipBuilder.buildForWritePrecheck(resourceCode);
        if (ownership.isEmpty()) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }
        if (ownership.unrestricted()) {
            return;
        }

        // 3. 归属去重后逐项匹配，任一归属越权都拒绝整批
        boolean allowed = new HashSet<>(ownerships).stream()
            .allMatch(item -> item != null && ownership.allows(item.ownerId(), item.orgId(), item.deptId()));
        if (!allowed) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }
    }

    /**
     * 拟写入记录的归属快照，供写入前按 WRITE 结构范围批量校验
     * <p>
     * 不包含授权筛选字段，不代表完整的写权限判定结果；空 ID 不匹配对应归属维度
     *
     * @param ownerId 归属人 ID，可为空
     * @param orgId   组织 ID，可为空
     * @param deptId  部门 ID，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public record Ownership(Long ownerId, Long orgId, Long deptId) {
    }
}
