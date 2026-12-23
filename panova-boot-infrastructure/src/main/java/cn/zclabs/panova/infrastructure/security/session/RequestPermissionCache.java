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

package cn.zclabs.panova.infrastructure.security.session;

import cn.zclabs.panova.infrastructure.web.HttpRequestUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Getter;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 缓存本请求首次读取的按钮权限，绑定在 Servlet 请求属性上，只属于本次请求和令牌，不放入按用户共享的缓存
 * 会话、工作区和设备类型从 {@link cn.zclabs.panova.common.context.UserContextHolder} 读取，本类只保存权限归属的令牌、用户和工作区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public final class RequestPermissionCache {

    /**
     * Servlet 请求属性名
     */
    private static final String ATTRIBUTE = RequestPermissionCache.class.getName();

    /**
     * 已校验的访问令牌
     */
    @Getter
    private final String tokenValue;
    /**
     * 已校验的用户 ID
     */
    @Getter
    private final Long userId;
    /**
     * 本请求权限所属的租户 ID，平台为 null；临时切换工作区时不能复用另一工作区的权限
     */
    @Getter
    private Long tenantId;
    /**
     * 本请求首次读取的按钮权限，空列表表示已加载但没有权限
     */
    private List<String> permissions;
    /**
     * 当前用户的缓存被清除后，禁止本请求继续使用此前读取的角色和权限
     */
    private boolean authorizationInvalidated;

    /**
     * 保存调用方在登录入口已校验的令牌身份与工作区
     *
     * @param tokenValue 当前访问令牌
     * @param userId     当前用户 ID
     * @param tenantId   当前租户 ID，平台为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private RequestPermissionCache(String tokenValue, Long userId, Long tenantId) {
        this.tokenValue = tokenValue;
        this.userId = userId;
        this.tenantId = tenantId;
    }

    /**
     * 供登录入口将已校验身份绑定到当前 Servlet 请求；没有 Servlet 请求时不绑定
     *
     * @param tokenValue 当前访问令牌
     * @param userId     当前用户 ID
     * @param tenantId   当前租户 ID，平台为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static void bind(String tokenValue, Long userId, Long tenantId) {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        if (request == null) {
            return;
        }

        request.setAttribute(ATTRIBUTE, new RequestPermissionCache(tokenValue, userId, tenantId));
    }

    /**
     * 返回入口已绑定的请求权限缓存；非 HTTP 调用或入口尚未绑定时为空
     *
     * @return {@link RequestPermissionCache} 已绑定的请求缓存；不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static RequestPermissionCache current() {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        return request == null ? null : (RequestPermissionCache) request.getAttribute(ATTRIBUTE);
    }

    /**
     * 移除当前请求属性中的缓存
     * 在请求开始、交给异步线程处理或请求完成时调用
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static void clear() {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        if (request == null) {
            return;
        }

        request.removeAttribute(ATTRIBUTE);
    }

    /**
     * 只核对令牌、用户和工作区是否与缓存一致，不重新校验登录态或权限
     *
     * @param tokenValue 待核对的访问令牌
     * @param userId     待核对的用户 ID
     * @param tenantId   待核对的租户 ID；平台身份为 null
     * @return {@code boolean} 三项均相同时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean matches(String tokenValue, Long userId, Long tenantId) {
        return Objects.equals(this.tokenValue, tokenValue) && Objects.equals(this.userId, userId)
            && Objects.equals(this.tenantId, tenantId);
    }

    /**
     * 登录记录切换成功后改为目标工作区，写入已提前加载的目标权限并清除失效标记；切换失败时不调用本方法
     *
     * @param targetTenantId    已切换的目标租户 ID
     * @param targetPermissions 目标工作区的按钮权限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public void switchWorkspace(Long targetTenantId, List<String> targetPermissions) {
        tenantId = targetTenantId;
        permissions = List.copyOf(targetPermissions);
        authorizationInvalidated = false;
    }

    /**
     * 判断本请求保存的角色与权限是否仍允许复用
     *
     * @return {@code boolean} 本请求的角色和权限仍可复用时为 true；令牌是否有效由登录校验判断
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean authorizationValid() {
        return !authorizationInvalidated;
    }

    /**
     * 当前用户的缓存被清除后，丢弃本请求已读取的权限，并让后续校验重新读取角色
     * 后续鉴权由权限提供者重新读取共享缓存或数据库；日志身份不受此标记影响
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public void invalidateAuthorization() {
        permissions = null;
        authorizationInvalidated = true;
    }

    /**
     * 读取本请求已保存的按钮权限，不触发数据库或共享缓存查询
     *
     * @return {@link Optional} 本请求已读取的权限；未加载时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public Optional<List<String>> permissions() {
        return Optional.ofNullable(permissions);
    }

    /**
     * 保存本请求首次读取的权限；空列表表示已加载但没有权限
     *
     * @param loaded 按钮权限列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public void permissions(List<String> loaded) {
        this.permissions = List.copyOf(loaded);
    }
}
