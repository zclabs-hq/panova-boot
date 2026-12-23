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

package cn.zclabs.panova.infrastructure.persistence.tenant;

import cn.zclabs.panova.common.context.UserContextHolder;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.apache.commons.lang3.ObjectUtils;

/**
 * 向租户拦截器提供当前租户 ID，平台身份不追加条件，租户身份按 tenant_id 过滤
 * 忽略表和 CTE 别名由 {@link TenantIgnoreTableRegistry} 判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@RequiredArgsConstructor
public class TenantLineScopeHandler implements TenantLineHandler {

    /**
     * 行级隔离使用的租户 ID 列名
     */
    private static final String TENANT_ID_COLUMN = "tenant_id";

    /**
     * 不追加统一租户条件的表
     */
    private final TenantIgnoreTableRegistry tenantIgnoreTableRegistry;

    /**
     * 返回当前租户 ID 表达式，租户身份缺少 tenantId 时拒绝执行
     *
     * @return {@link Expression} 租户 ID 字面量表达式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    public Expression getTenantId() {
        Long tenantId = UserContextHolder.tenantId();
        if (ObjectUtils.isEmpty(tenantId)) {
            throw new IllegalStateException("请先进入租户工作区，再继续操作");
        }
        return new LongValue(tenantId);
    }

    /**
     * 返回行级隔离追加条件使用的租户列名
     *
     * @return {@link String} 租户列名 {@code tenant_id}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    public String getTenantIdColumn() {
        return TENANT_ID_COLUMN;
    }

    /**
     * 判断指定名称是否不需要追加统一租户条件：当前为平台身份，或名称属于 {@link TenantIgnoreTableRegistry} 时跳过
     *
     * @param tableName 物理表名，或 {@code WITH RECURSIVE} 定义的 CTE 别名
     * @return {@code boolean} true 表示不添加租户条件，查询范围由表归属或 RepositoryImpl 的业务查询语义保证
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    public boolean ignoreTable(String tableName) {
        if (UserContextHolder.session().isPlatform()) {
            return true;
        }
        return tenantIgnoreTableRegistry.isIgnored(tableName);
    }
}
