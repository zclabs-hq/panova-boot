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

package cn.zclabs.panova.infrastructure.security.satoken;

import cn.dev33.satoken.jwt.StpLogicJwtForSimple;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.dev33.satoken.stp.parameter.SaLogoutParameter;
import cn.zclabs.panova.infrastructure.web.HttpRequestUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;

import java.util.Objects;

/**
 * 在原 HTTP 请求线程内复用同一令牌的正常用户 ID，写入令牌时停用并清理缓存
 * 登录异常及权限仍由 Sa-Token 判断，外部撤销和过期在下一请求重新读取
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
public class RequestScopedJwtStpLogic extends StpLogicJwtForSimple {

    /**
     * 请求属性名，保存本次请求查到的用户 ID 和当前能否复用的状态
     */
    private static final String REQUEST_SCOPE_ATTRIBUTE = RequestScopedJwtStpLogic.class.getName() + ".TOKEN_MAPPING";

    /**
     * 请求进入 MVC 时创建一份空记录，记住当前处理线程
     * 异步请求再次进入 MVC 时重新创建，不沿用上一次处理的结果
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static void beginRequestScope() {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        if (request == null) {
            return;
        }

        request.setAttribute(REQUEST_SCOPE_ATTRIBUTE, new RequestScope(Thread.currentThread()));
    }

    /**
     * 请求完成或交给异步线程时移除用户 ID 记录
     * 异步线程即使还能看到同一个 Servlet 请求，也不能使用入口线程查到的结果
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static void clearRequestScope() {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        if (request == null) {
            return;
        }

        request.removeAttribute(REQUEST_SCOPE_ATTRIBUTE);
    }

    /**
     * 仅在原请求线程复用同一令牌的正常用户 ID，其他调用仍由 Sa-Token 读取
     * 无用户、踢出等状态码及查询异常均不缓存
     *
     * @param tokenValue 待查询的令牌
     * @return {@link String} 用户 ID 或 Sa-Token 登录状态码；令牌无记录时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    public String getLoginIdNotHandle(String tokenValue) {
        // 1. 只对当前请求线程正在使用的令牌尝试复用
        RequestScope scope = currentScope();
        if (scope == null || scope.owner != Thread.currentThread() || StringUtils.isBlank(tokenValue)
            || !Objects.equals(tokenValue, getTokenValue())) {
            return super.getLoginIdNotHandle(tokenValue);
        }
        TokenMapping cached;
        long generation;
        boolean mutating;
        // 2. 一次取出已查到的用户 ID、写入计数和进行中的写操作数
        synchronized (scope) {
            cached = scope.mapping;
            generation = scope.generation;
            mutating = scope.mutationDepth > 0;
        }
        // 3. 令牌正在被本请求修改时照常查询 Redis，不保存操作中途的结果
        if (mutating) {
            return super.getLoginIdNotHandle(tokenValue);
        }
        // 4. 同一账号体系和令牌已查到正常用户 ID，直接复用该 ID
        if (cached != null && Objects.equals(cached.loginType(), getLoginType())
            && Objects.equals(cached.tokenValue(), tokenValue)) {
            return cached.loginId();
        }
        // 5. 没有可复用结果时按 Sa-Token 原逻辑查询
        String loginId = super.getLoginIdNotHandle(tokenValue);
        // 6. 查询期间没有令牌写入，且结果是正常 ID，才留给本请求后续读取
        if (isValidLoginId(loginId)) {
            synchronized (scope) {
                if (scope.generation == generation && scope.mutationDepth == 0) {
                    scope.mapping = new TokenMapping(getLoginType(), tokenValue, loginId);
                }
            }
        }
        return loginId;
    }

    /**
     * 新令牌与用户 ID 写入 Redis 前后都清本请求已保存的 ID，写入失败也不沿用旧值
     *
     * @param tokenValue 令牌
     * @param loginId    用户 ID
     * @param timeout    映射有效期，单位为秒
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    public void saveTokenToIdMapping(String tokenValue, Object loginId, long timeout) {
        RequestScope scope = beginMutation();
        try {
            super.saveTokenToIdMapping(tokenValue, loginId, timeout);
        } finally {
            endMutation(scope);
        }
    }

    /**
     * 修改令牌对应的用户 ID 前后都清本请求结果，踢出与顶替写入的状态码也走这里
     *
     * @param tokenValue 令牌
     * @param loginId    新的映射值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    public void updateTokenToIdMapping(String tokenValue, Object loginId) {
        RequestScope scope = beginMutation();
        try {
            super.updateTokenToIdMapping(tokenValue, loginId);
        } finally {
            endMutation(scope);
        }
    }

    /**
     * 删除令牌对应的用户 ID 前后都清本请求结果，删除失败也不复用旧值
     *
     * @param tokenValue 令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    public void deleteTokenToIdMapping(String tokenValue) {
        RequestScope scope = beginMutation();
        try {
            super.deleteTokenToIdMapping(tokenValue);
        } finally {
            endMutation(scope);
        }
    }

    /**
     * 按令牌注销、踢出或顶替时，先停用本请求保存的 ID
     * 注销前事件抛错或框架提前返回时，旧 ID 也不会重新用于本请求
     *
     * @param tokenValue      待处理令牌
     * @param logoutParameter 原框架注销参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    public void _logoutByTokenValue(String tokenValue, SaLogoutParameter logoutParameter) {
        RequestScope scope = beginMutation();
        try {
            super._logoutByTokenValue(tokenValue, logoutParameter);
        } finally {
            endMutation(scope);
        }
    }

    /**
     * 按账号撤销多个终端时，先停用本请求保存的 ID
     * 即使账号会话读取失败或处理到一半抛错，后续读取也要重新查询
     *
     * @param loginId         待处理账号 ID
     * @param logoutParameter 原框架注销参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    public void _logout(Object loginId, SaLogoutParameter logoutParameter) {
        RequestScope scope = beginMutation();
        try {
            super._logout(loginId, logoutParameter);
        } finally {
            endMutation(scope);
        }
    }

    /**
     * 按单个终端撤销时先停用本请求保存的 ID，注销前事件抛错也不恢复旧值
     *
     * @param session         当前账号会话
     * @param terminal        待移除终端
     * @param logoutParameter 原框架注销参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    public void _removeTerminal(SaSession session, SaTerminalInfo terminal, SaLogoutParameter logoutParameter) {
        RequestScope scope = beginMutation();
        try {
            super._removeTerminal(session, terminal, logoutParameter);
        } finally {
            endMutation(scope);
        }
    }

    /**
     * 续期直接修改映射 TTL，整个写入过程暂停快照命中及回填
     * 同步续期事件中的读取也查实际映射，写入结束后才恢复请求内复用
     *
     * @param tokenValue 待续期令牌
     * @param timeout    新的有效期，单位为秒
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    public void renewTimeout(String tokenValue, long timeout) {
        RequestScope scope = beginMutation();
        try {
            super.renewTimeout(tokenValue, timeout);
        } finally {
            endMutation(scope);
        }
    }

    /**
     * 当前请求改用另一令牌时清除已保存的 ID，即使后来切回原令牌也重新查询
     *
     * @param tokenValue     新令牌
     * @param loginParameter 原框架登录参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    public void setTokenValue(String tokenValue, SaLoginParameter loginParameter) {
        RequestScope scope = beginMutation();
        try {
            super.setTokenValue(tokenValue, loginParameter);
        } finally {
            endMutation(scope);
        }
    }

    /**
     * 直接改写请求中的当前令牌时，也清除先前令牌查到的 ID
     *
     * @param tokenValue 新令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    public void setTokenValueToStorage(String tokenValue) {
        RequestScope scope = beginMutation();
        try {
            super.setTokenValueToStorage(tokenValue);
        } finally {
            endMutation(scope);
        }
    }

    /**
     * 读取 MVC 入口放在 Servlet 请求属性中的记录；没有记录时不自行创建
     *
     * @return {@link RequestScope} 本次请求的令牌查询记录；不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static RequestScope currentScope() {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        if (request == null) {
            return null;
        }
        Object scope = request.getAttribute(REQUEST_SCOPE_ATTRIBUTE);
        return scope instanceof RequestScope requestScope ? requestScope : null;
    }

    /**
     * 修改令牌前清理用户 ID 缓存并递增嵌套写操作计数，阻止较早的查询回写旧值
     *
     * @return {@link RequestScope} 写入开始时取得的本次请求令牌查询记录；没有 Servlet 请求时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static RequestScope beginMutation() {
        // 1. 找到 MVC 入口留下的本请求记录；非 HTTP 调用不增加缓存状态
        RequestScope scope = currentScope();
        if (scope != null) {
            // 2. 清旧 ID，并在同一锁内标记写入开始，阻止旧 GET 晚回写
            synchronized (scope) {
                scope.generation++;
                scope.mapping = null;
                scope.mutationDepth++;
            }
        }
        return scope;
    }

    /**
     * 写操作结束时再次让旧结果失效，并将尚未结束的写操作数减一
     * 只有所有嵌套写操作都结束，本请求后续读取才能再次缓存正常用户 ID
     *
     * @param scope 写入开始时取得的同一条令牌查询记录；没有 Servlet 请求时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static void endMutation(RequestScope scope) {
        if (scope == null) {
            return;
        }

        // 1. 写入成功或失败都让旧结果失效
        synchronized (scope) {
            scope.generation++;
            scope.mapping = null;

            // 2. 嵌套写入全部结束后，后续读取才可重新保存正常 ID
            scope.mutationDepth--;
        }
    }

    /**
     * 保存本次 HTTP 请求查到的用户 ID，以及当前是否允许复用
     * 创建时记住请求处理线程；异步或其他线程即使持有同一 Servlet 请求，也照常查询 Redis
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static final class RequestScope {
        /**
         * 创建这份记录的请求线程，只有它能复用已查到的用户 ID
         */
        private final Thread owner;
        /**
         * 写操作开始和结束时递增；查询前后计数不同就不缓存结果
         */
        private long generation;
        /**
         * 尚未结束的写操作数量，含嵌套调用；归零后才允许复用
         */
        private int mutationDepth;
        /**
         * 本请求查到的正常用户 ID 及其令牌、账号体系，只在锁内访问
         */
        private TokenMapping mapping;

        /**
         * 创建仅供指定请求线程使用的空缓存状态
         *
         * @param owner 创建这份记录的请求处理线程
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-01
         */
        private RequestScope(Thread owner) {
            this.owner = owner;
        }
    }

    /**
     * 将正常用户 ID 与令牌、账号体系一起保存，避免换令牌或账号体系时串用
     * 这里只保存映射值，不保存权限或登录校验结果
     *
     * @param loginType  账号体系
     * @param tokenValue 访问令牌
     * @param loginId    用户 ID 字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private record TokenMapping(String loginType, String tokenValue, String loginId) {
    }
}
