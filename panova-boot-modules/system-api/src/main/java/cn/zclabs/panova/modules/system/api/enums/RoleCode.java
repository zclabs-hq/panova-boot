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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.enums.ContractEnum;
import lombok.Getter;
import org.apache.commons.lang3.ObjectUtils;

import java.util.Arrays;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 系统内置角色编码，统一管理代码中使用的固定角色名称
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@ContractEnum
public enum RoleCode {

    /**
     * 普通用户，新用户创建后默认绑定，仅持有登录与个人资料相关权限
     */
    COMMON_USER("COMMON_USER"),

    /**
     * 平台管理员，不属于任何租户，拥有平台全部权限和菜单；初始化数据会创建该角色并分配给内置管理员账号
     */
    PLATFORM_ADMIN("PLATFORM_ADMIN"),

    /**
     * 租户管理员（每个租户独有），新建租户时自动创建并绑定到所有者
     */
    TENANT_ADMIN("TENANT_ADMIN");

    /**
     * 系统内置角色编码集合，供内置角色保护规则判断
     */
    private static final Set<String> BUILTIN_CODES = Arrays.stream(values())
        .map(RoleCode::getCode)
        .collect(Collectors.toUnmodifiableSet());

    /**
     * 角色授权和默认角色查找使用的稳定编码
     */
    private final String code;

    /**
     * 初始化枚举值
     *
     * @param code 业务编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    RoleCode(String code) {
        this.code = code;
    }

    /**
     * 判断给定编码集合中是否包含平台管理员
     *
     * @param codes 角色编码集合
     * @return {@code boolean} true 表示包含平台管理员角色
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static boolean containsPlatformAdmin(Collection<String> codes) {
        return ObjectUtils.isNotEmpty(codes) && codes.contains(PLATFORM_ADMIN.code);
    }

    /**
     * 判断给定编码集合中是否包含租户管理员
     *
     * @param codes 角色编码集合
     * @return {@code boolean} true 表示包含租户管理员角色
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static boolean containsTenantAdmin(Collection<String> codes) {
        return ObjectUtils.isNotEmpty(codes) && codes.contains(TENANT_ADMIN.code);
    }

    /**
     * 判断当前身份是否为所在工作区的内置管理员：平台后台看平台管理员，租户工作区看租户管理员
     *
     * @param codes   当前身份的角色编码
     * @param session 当前工作区会话，为空时视为非管理员
     * @return {@code boolean} true 表示当前工作区的内置管理员
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static boolean isWorkspaceAdmin(Collection<String> codes, UserContext.Session session) {
        if (session == null) {
            return false;
        }
        return session.isPlatform() ? containsPlatformAdmin(codes) : session.isTenant() && containsTenantAdmin(codes);
    }

    /**
     * 判断已绑定的用户是否为其工作区的管理员，未绑定用户或会话时返回 false
     *
     * @param user 当前用户，可为空
     * @return {@code boolean} 当前身份拥有工作区内置管理员角色时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static boolean isWorkspaceAdmin(UserContext user) {
        return user != null && isWorkspaceAdmin(user.roleCodes(), user.session());
    }

    /**
     * 判断给定编码是否属于系统内置角色
     *
     * @param code 角色编码
     * @return {@code boolean} true 表示该编码为系统内置角色
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static boolean isBuiltin(String code) {
        return ObjectUtils.isNotEmpty(code) && BUILTIN_CODES.contains(code);
    }

    /**
     * 判断当前身份是否为平台管理员：只认平台工作区内的平台管理员编码，租户内同名角色不算
     *
     * @param codes    当前身份的角色编码
     * @param tenantId 当前租户 ID；平台工作区为 {@code null}
     * @return {@code boolean} true 表示平台工作区内的平台管理员
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static boolean isPlatformAdmin(Collection<String> codes, Long tenantId) {
        return tenantId == null && containsPlatformAdmin(codes);
    }

    /**
     * 判断当前身份是否为租户管理员：只认租户工作区内的租户管理员编码，平台内同名角色不算
     *
     * @param codes    当前身份的角色编码
     * @param tenantId 当前租户 ID；平台工作区为 {@code null}
     * @return {@code boolean} true 表示租户工作区内的租户管理员
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static boolean isTenantAdmin(Collection<String> codes, Long tenantId) {
        return tenantId != null && containsTenantAdmin(codes);
    }

    /**
     * 判断编码是否为系统保留编码；忽略大小写和首尾空白，外部新建或改名的角色不能使用
     *
     * @param code 角色编码
     * @return {@code boolean} true 表示该编码被系统保留
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static boolean isReserved(String code) {
        return ObjectUtils.isNotEmpty(code) && BUILTIN_CODES.stream().anyMatch(builtin -> builtin.equalsIgnoreCase(code.trim()));
    }

}
