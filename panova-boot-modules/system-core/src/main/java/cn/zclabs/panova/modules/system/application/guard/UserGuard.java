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

package cn.zclabs.panova.modules.system.application.guard;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.enums.UserAccount;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 当前登录用户身份与受保护账号操作校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Slf4j
@Component
public class UserGuard {

    /**
     * 校验当前用户能否读取目标用户的资料：本人直接放行，读取他人须持有指定权限
     *
     * @param targetUserId 目标用户 ID
     * @param permission   读取其他用户所需的权限标识
     * @param resourceName 被读取资源的名称，用于拒绝访问日志
     * @throws BizException 当前用户既不是目标用户也缺少指定权限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public void assertSelfOrPermission(Long targetUserId, String permission, String resourceName) {
        if (Objects.equals(targetUserId, UserContextHolder.userId()) || StpUtil.hasPermission(permission)) {
            return;
        }
        log.warn("拒绝读取其他用户的{}, callerUserId={}, targetUserId={}",
            resourceName, UserContextHolder.userId(), targetUserId);
        throw BizException.of(ResultCode.FORBIDDEN);
    }

    /**
     * 判断当前登录用户是否为系统受保护的 admin 账号（不区分大小写）
     *
     * @return {@code boolean} true 表示当前登录账号为 admin
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isCurrentAdminAccount() {
        return UserAccount.isAdmin(UserContextHolder.get().account());
    }

    /**
     * 校验当前用户是否允许操作受保护的 admin 账号
     *
     * @param user 目标用户，不存在时不限制
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public void assertProtectedAdminOperable(SysUser user) {
        if (user == null || !UserAccount.isAdmin(user.getAccount()) || isCurrentAdminAccount()) {
            return;
        }
        throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.user.builtin.admin-change-forbidden");
    }

    /**
     * 判断当前登录用户是否为平台工作区内的平台管理员
     *
     * @return {@code boolean} true 表示当前用户为平台管理员
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isCurrentPlatformAdmin() {
        return RoleCode.isPlatformAdmin(UserContextHolder.get().roleCodes(), UserContextHolder.tenantId());
    }
}
