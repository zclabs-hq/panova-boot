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

package cn.zclabs.panova.modules.system.infrastructure.datascope.baseline;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.DataScopeRuleCache;
import cn.zclabs.panova.modules.system.infrastructure.datascope.SysDataScopeRuntimeProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Map;

import static cn.zclabs.panova.modules.system.infrastructure.datascope.baseline.EntryQueryBaselineStats.ITERATIONS;
import static cn.zclabs.panova.modules.system.infrastructure.datascope.baseline.EntryQueryBaselineStats.WARMUP;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 同一请求按资源和读写动作复用角色规则，延迟只记录，不设置时间门槛
 * @since 1.0.0 - 2026-02-22
 */
@Tag("data-scope-baseline")
class DataScopeAssignmentPerformanceBaselineTest {

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void repeatedResourceActionUsesRequestCache() {
        UserContext user = mock(UserContext.class);
        when(user.roleIds()).thenReturn(List.of(2L));
        UserContextHolder.set(user);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        DataScopeRuleCache cache = mock(DataScopeRuleCache.class);
        when(cache.list(List.of(2L), "sales.order", "READ"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "READ", "SELF", null, null)));
        when(cache.list(List.of(2L), "sales.order", "WRITE"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "WRITE", "NONE", null, null)));
        SysDataScopeRuntimeProvider provider = new SysDataScopeRuntimeProvider(cache,
            mock(SysDeptRepository.class), mock(SysOrgRepository.class), mock(SysTenantUserRepository.class));
        var read = provider.listAssignments("sales.order", DataScopeAction.READ);
        long[] latency = EntryQueryBaselineStats.measure(WARMUP, ITERATIONS,
            () -> assertSame(read, provider.listAssignments("sales.order", DataScopeAction.READ)));
        assertNotEquals(read, provider.listAssignments("sales.order", DataScopeAction.WRITE));
        verify(cache, times(1)).list(List.of(2L), "sales.order", "READ");
        verify(cache, times(1)).list(List.of(2L), "sales.order", "WRITE");
        provider.listAssignments("other.resource", DataScopeAction.READ);
        verify(cache).list(List.of(2L), "other.resource", "READ");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        provider.listAssignments("sales.order", DataScopeAction.READ);
        verify(cache, times(2)).list(List.of(2L), "sales.order", "READ");
        EntryQueryBaselineStats.Report report = new EntryQueryBaselineStats.Report("resource-assignments");
        report.add("request_cache_hit", latency, Map.of("ruleCacheLoads_per_hit", 0L));
        report.print();
    }
}
