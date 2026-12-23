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

package cn.zclabs.panova.modules.system.infrastructure.security;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.security.session.RequestPermissionCache;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCacheTestSupport;
import cn.zclabs.panova.modules.system.application.service.SysMenuService;
import cn.zclabs.panova.modules.system.application.service.SysRoleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 当前用户缓存驱逐后，同一次请求再次鉴权不能沿用旧管理员权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
class SaTokenPermissionProviderRequestTest {

    @AfterEach
    void clearContext() {
        RequestPermissionCache.clear();
        RequestContextHolder.resetRequestAttributes();
        UserContextHolder.clear();
    }

    @Test
    void selfEvictionRevokesRequestAdminRoleAndOldPermissions() {
        RedisClient redis = mock(RedisClient.class);
        when(redis.hashGetListOptional(anyString(), anyString(), any())).thenReturn(Optional.empty());
        UserContextCache cache = new UserContextCache(redis,
            UserContextCacheTestSupport.settings(Duration.ofMinutes(10), _ -> "1"));
        SysRoleService roles = mock(SysRoleService.class);
        when(roles.listCodesByUserId(7L)).thenReturn(List.of("COMMON_USER"));
        SysMenuService menus = mock(SysMenuService.class);
        when(menus.listGrantedPermissions(any(), any(), isNull())).thenReturn(List.of());
        SaTokenPermissionProvider provider = new SaTokenPermissionProvider(
            mock(SessionContextCache.class), cache, menus, roles);

        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        RequestPermissionCache.bind("token", 7L, null);
        WorkspaceTestSupport.enter(null);
        WorkspaceTestSupport.bindUser(new UserContext(7L, "admin", "管理员", null, null,
            List.of(), List.of("PLATFORM_ADMIN"), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn("token");
            assertEquals(List.of("*"), provider.getPermissionList("7", "login"));

            cache.evict(7L);

            assertEquals(List.of(), provider.getPermissionList("7", "login"));
            assertEquals(List.of("COMMON_USER"), provider.getRoleList("7", "login"));
        }
        verify(roles, org.mockito.Mockito.atLeastOnce()).listCodesByUserId(7L);
    }
}
