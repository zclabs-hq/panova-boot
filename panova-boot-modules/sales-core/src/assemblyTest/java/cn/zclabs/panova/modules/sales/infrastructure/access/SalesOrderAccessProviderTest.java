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

package cn.zclabs.panova.modules.sales.infrastructure.access;

import cn.zclabs.panova.modules.system.api.approval.SysApprovalApi;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 销售订单的单据读取判断：附件和操作记录共用，订单在读取范围内或能查看它的审批时可读，主表名固定为订单表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
class SalesOrderAccessProviderTest {

    /**
     * 按读取范围查询订单的仓储替身
     */
    private final SalesOrderRepository orders = mock(SalesOrderRepository.class);

    /**
     * 审批查看判断替身
     */
    private final SysApprovalApi viewerApi = mock(SysApprovalApi.class);

    /**
     * 被测读取判断
     */
    private final SalesOrderAccessProvider provider = new SalesOrderAccessProvider(orders, providerOf(viewerApi));

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    private static <T> ObjectProvider<T> providerOf(T instance) {
        return new ObjectProvider<>() {
            @Override
            public T getObject() {
                return instance;
            }

            @Override
            public T getObject(Object... args) {
                return instance;
            }

            @Override
            public T getIfAvailable() {
                return instance;
            }

            @Override
            public T getIfUnique() {
                return instance;
            }

            @Override
            public Stream<T> stream() {
                return instance == null ? Stream.empty() : Stream.of(instance);
            }
        };
    }

    @Test
    void orderInReadScopeIsReadable() {
        WorkspaceTestSupport.enter(9L);
        when(orders.findById(100L)).thenReturn(new SalesOrder());

        assertTrue(provider.canRead(100L));
    }

    @Test
    void orderOutOfReadScopeIsNotReadable() {
        WorkspaceTestSupport.enter(9L);

        assertFalse(provider.canRead(999L));
    }

    @Test
    void approvalViewerOutOfReadScopeIsReadable() {
        // 审批人没有订单的数据权限，能查看这张订单的审批时可以读附件
        WorkspaceTestSupport.enter(9L);
        when(viewerApi.canViewDocument("sales.order.confirm", 999L)).thenReturn(true);

        assertTrue(provider.canRead(999L));
    }

    @Test
    void platformSessionCannotReadTenantOrder() {
        // 平台会话读取租户订单附件时直接拒绝，不再检查审批查看权限
        WorkspaceTestSupport.enter(null);
        when(orders.findById(100L)).thenReturn(new SalesOrder());
        when(viewerApi.canViewDocument("sales.order.confirm", 100L)).thenReturn(true);

        assertFalse(provider.canRead(100L));
    }

    @Test
    void platformSessionFiltersNothingReadable() {
        WorkspaceTestSupport.enter(null);
        when(orders.findByIds(List.of(100L))).thenReturn(List.of(new SalesOrder()));

        assertEquals(Set.of(), provider.filterReadable(List.of(100L)));
    }

    @Test
    void platformSessionCannotWriteTenantOrder() {
        WorkspaceTestSupport.enter(null);
        when(orders.findById(100L)).thenReturn(new SalesOrder());

        assertFalse(provider.canWrite(100L));
    }

    @Test
    void missingIdIsNotReadable() {
        WorkspaceTestSupport.enter(9L);

        assertFalse(provider.canRead(null));
        verifyNoInteractions(orders, viewerApi);
    }
}
