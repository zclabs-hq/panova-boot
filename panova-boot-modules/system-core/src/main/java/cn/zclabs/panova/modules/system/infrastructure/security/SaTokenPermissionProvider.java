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

import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.security.impersonation.ImpersonationAuditHook;
import cn.zclabs.panova.infrastructure.security.session.RequestPermissionCache;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.service.SysMenuService;
import cn.zclabs.panova.modules.system.application.service.SysRoleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * Sa-Token 权限和角色数据适配实现，按用户与租户维度优先读取缓存，未命中时从数据库加载
 * 平台管理员直接返回 {@code ["*"]}，租户管理员默认拥有本租户已开通的全部菜单权限
 * <p>
 * 参考 Sa-Token 官方文档「将权限数据放在缓存里」的实践：<a href="https://sa-token.cc/doc.html#/fun/jur-cache">jur-cache</a>
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SaTokenPermissionProvider implements StpInterface {

    private final SessionContextCache sessionContextCache;
    private final UserContextCache userContextCache;

    private final SysMenuService sysMenuService;
    private final SysRoleService sysRoleService;

    /**
     * 获取账号的按钮权限标识列表（Sa-Token 鉴权默认入口）
     *
     * @param loginId   登录账号 ID（由 Sa-Token 框架回传）
     * @param loginType 登录类型
     * @return {@link List} 按钮权限标识列表
     * @throws NumberFormatException {@code loginId} 无法转成 Long 时由 {@link Long#valueOf(String)} 抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        Long userId = Long.valueOf(loginId.toString());
        // 不同租户的角色和权限不同，缓存键必须同时包含用户 ID 和租户 ID
        Long tenantId = currentTenantId();
        List<String> roleCodes = loadRoleCodes(userId, tenantId);
        // 平台工作区的平台管理员拥有全部权限，无需查询数据库；租户内同名角色不享有该特权
        if (RoleCode.isPlatformAdmin(roleCodes, tenantId)) {
            return List.of(Chars.ASTERISK);
        }
        // 空权限也是本请求已加载的结果，只有未加载时才读共享缓存
        RequestPermissionCache requestCache = currentRequestCache(userId, tenantId);
        if (requestCache != null && requestCache.permissions().isPresent()) {
            return requestCache.permissions().orElseThrow();
        }
        List<String> permissions = userContextCache.getPermissions(userId, tenantId)
            .orElseGet(() -> loadAndCachePermissions(userId, tenantId, roleCodes));
        if (requestCache != null) {
            requestCache.permissions(permissions);
        }
        return permissions;
    }

    /**
     * 获取账号的角色编码列表
     *
     * @param loginId   登录账号 ID
     * @param loginType 登录类型
     * @return {@link List} 角色编码列表
     * @throws NumberFormatException {@code loginId} 无法转成 Long 时由 {@link Long#valueOf(String)} 抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Long userId = Long.valueOf(loginId.toString());
        Long tenantId = currentTenantId();
        return loadRoleCodes(userId, tenantId);
    }

    /**
     * 读取线程上实际绑定的会话，已绑定的平台会话直接返回 null
     * 未建立会话时只为代入令牌读取该令牌的会话缓存，不写回线程，也不按用户所属关系另选租户；普通令牌按平台处理
     *
     * @return {@link Long} 当前租户 ID；平台身份为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private Long currentTenantId() {
        UserContext.Session bound = UserContextHolder.peekSession();
        if (bound != null) {
            return bound.tenantId();
        }

        if (!Objects.equals(ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION, StpUtil.getLoginDeviceType())) {
            return null;
        }
        String tokenValue = StpUtil.getTokenValue();
        if (StringUtils.isBlank(tokenValue)) {
            return null;
        }
        // 尚未绑定代入会话时，只按当前令牌查找目标租户
        Long tenantId = sessionContextCache.get(tokenValue)
            .filter(UserContext.Session::isTenant)
            .map(UserContext.Session::tenantId)
            .orElse(null);
        log.warn("代入请求未建立会话，按令牌会话缓存计算权限, tenantId={}", tenantId);
        return tenantId;
    }

    /**
     * 仅在令牌、用户和工作区都匹配且授权仍有效时，使用本次请求已读取的角色
     * 查询其他用户或本次请求的权限已失效时，从共享缓存或数据库读取
     *
     * @param userId   用户 ID
     * @param tenantId 当前租户 ID；平台身份为 {@code null}
     * @return {@link List} 角色编码列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private List<String> loadRoleCodes(Long userId, Long tenantId) {
        if (currentRequestCache(userId, tenantId) != null) {
            UserContext user = UserContextHolder.peek();
            if (user != null && Objects.equals(user.userId(), userId)) {
                return user.roleCodes();
            }
        }
        return userContextCache.get(userId, tenantId)
            .map(UserContext::roleCodes)
            .orElseGet(() -> sysRoleService.listCodesByUserId(userId));
    }

    /**
     * 仅复用入口已建立、尚未失效且与当前令牌、用户、工作区一致的请求缓存
     * 本方法只决定能否复用，令牌有效性仍由入口登录校验负责
     *
     * @param userId   权限调用方传入的用户 ID
     * @param tenantId 当前工作区租户 ID；平台身份为 null
     * @return {@link RequestPermissionCache} 可复用的请求缓存；条件不符时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private RequestPermissionCache currentRequestCache(Long userId, Long tenantId) {
        RequestPermissionCache cache = RequestPermissionCache.current();
        return cache != null && cache.authorizationValid()
            && cache.matches(StpUtil.getTokenValue(), userId, tenantId) ? cache : null;
    }

    /**
     * 权限缓存未命中时按身份取该用户被授予的菜单，并把按钮权限写入缓存
     *
     * @param userId    用户 ID
     * @param tenantId  当前租户 ID；平台身份为 {@code null}
     * @param roleCodes 当前用户在该租户下的角色编码，交给统一入口判定身份
     * @return {@link List} 按钮权限标识列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private List<String> loadAndCachePermissions(Long userId, Long tenantId, List<String> roleCodes) {
        // 平台超管已在 getPermissionList 顶部用 ["*"]
        // 按当前身份查询授权菜单并提取按钮权限，与登录预热使用相同规则
        List<String> permissions = sysMenuService.listGrantedPermissions(userId, roleCodes, tenantId);
        userContextCache.savePermissions(userId, tenantId, permissions);
        log.debug("用户权限缓存穿透回填, userId={}, tenantId={}, size={}", userId, tenantId, permissions.size());
        return permissions;
    }
}
