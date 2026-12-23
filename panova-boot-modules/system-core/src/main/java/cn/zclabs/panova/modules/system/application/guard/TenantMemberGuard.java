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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 校验租户成员的所有者保护、租户归属及共享账号限制
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TenantMemberGuard {

    private final SysTenantRepository sysTenantRepository;
    private final SysTenantUserRepository sysTenantUserRepository;
    private final SysUserRepository sysUserRepository;

    /**
     * 租户工作区下断言目标用户都是本租户成员，启用和停用的成员都算；平台工作区不限制
     * 不是成员时按用户不存在处理，不透露该账号是否在别处存在
     *
     * @param userIds 目标用户 ID
     * @throws BizException 任一用户不是本租户成员时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public void assertCurrentTenantMembers(Collection<Long> userIds) {
        if (!UserContextHolder.session().isTenant() || ObjectUtils.isEmpty(userIds)) {
            return;
        }
        Long tenantId = UserContextHolder.tenantId();
        Set<Long> targetIds = userIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> memberIds = Set.copyOf(sysTenantUserRepository.findUserIdsByTenantIdAndUserIds(tenantId, targetIds));
        if (!memberIds.containsAll(targetIds)) {
            log.warn("目标用户不属于当前租户，操作已拒绝: tenantId={}, userIds={}", tenantId, targetIds);
            throw BizException.i18n(ResultCode.NOT_FOUND, "system.user.not-found");
        }
    }

    /**
     * 租户工作区下断言单个目标用户是本租户成员；平台工作区不限制
     *
     * @param userId 目标用户 ID
     * @throws BizException 用户不是本租户成员时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public void assertCurrentTenantMember(Long userId) {
        if (userId == null) {
            return;
        }

        assertCurrentTenantMembers(List.of(userId));
    }

    /**
     * 断言租户工作区中的账号未加入其他租户且无平台角色，平台后台不限制
     * 共享账号的全局资料和凭据只允许平台管理员或本人维护
     *
     * @param userId 目标用户 ID
     * @throws BizException 账号为共享账号时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public void assertExclusiveToCurrentTenant(Long userId) {
        if (!UserContextHolder.session().isTenant() || userId == null) {
            return;
        }
        Long tenantId = UserContextHolder.tenantId();
        if (!sysUserRepository.findSharedAccountIds(tenantId, List.of(userId)).isEmpty()) {
            log.warn("共享账号不能由租户修改资料或密码，操作已拒绝: tenantId={}, userId={}", tenantId, userId);
            throw BizException.i18n("system.user.shared-account.forbidden");
        }
    }

    /**
     * 断言目标用户不是租户所有者，避免移除或禁用后失去管理员
     * 租户不存在时不阻止操作
     *
     * @param tenantId 租户ID
     * @param userId   目标用户ID
     * @throws BizException 目标用户为该租户所有者时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public void assertNotTenantOwner(Long tenantId, Long userId) {
        if (tenantId == null || userId == null) {
            return;
        }
        if (Optional.ofNullable(sysTenantRepository.findById(tenantId))
            .map(SysTenant::getOwnerUserId)
            .filter(ownerUserId -> Objects.equals(ownerUserId, userId))
            .isPresent()) {
            log.warn("租户所有者不能直接维护成员关系，操作已拒绝: tenantId={}, ownerUserId={}", tenantId, userId);
            throw BizException.i18n("system.tenant-user.admin.guard");
        }
    }

    /**
     * 批量断言给定成员均非各自租户的所有者
     * 一次查询所有相关租户并建立“租户 → 所有者”映射，避免逐成员查询；找不到租户时按无所有者处理，不阻止操作
     *
     * @param memberships 待校验的成员关系集合
     * @throws BizException 任一成员为其所在租户的所有者时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    @SuppressWarnings("LoggingSimilarMessage")
    public void assertNoneAreTenantOwner(Collection<SysTenantUser> memberships) {
        if (ObjectUtils.isEmpty(memberships)) {
            return;
        }
        Set<Long> tenantIds = memberships.stream().map(SysTenantUser::getTenantId).filter(Objects::nonNull)
            .collect(Collectors.toSet());
        Map<Long, Long> ownerByTenant = sysTenantRepository.findByIds(tenantIds).stream()
            .filter(tenant -> tenant.getOwnerUserId() != null)
            .collect(Collectors.toMap(SysTenant::getId, SysTenant::getOwnerUserId));
        memberships.forEach(membership -> {
            if (Objects.equals(ownerByTenant.get(membership.getTenantId()), membership.getUserId())) {
                log.warn("租户所有者不能直接维护成员关系，操作已拒绝: tenantId={}, ownerUserId={}", membership.getTenantId(), membership.getUserId());
                throw BizException.i18n("system.tenant-user.admin.guard");
            }
        });
    }
}
