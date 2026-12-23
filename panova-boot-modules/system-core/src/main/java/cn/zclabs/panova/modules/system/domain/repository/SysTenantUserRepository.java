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

package cn.zclabs.panova.modules.system.domain.repository;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUserProfileQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUserQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUserProfileVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;

import java.util.Collection;
import java.util.List;

/**
 * 租户成员仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public interface SysTenantUserRepository extends Repository<SysTenantUser, SysTenantUserVO, SysTenantUserQueryDTO, Long> {

    /**
     * 分页查询指定租户的成员，同时返回用户资料和成员状态
     *
     * @param queryDTO 过滤条件（账号 / 昵称 / 真实姓名 / 手机号 / 成员状态）
     * @param tenantId 要查询的租户 ID，应用服务必须根据当前登录身份校验后传入
     * @return {@link RPage} 租户用户分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    RPage<SysTenantUserProfileVO> findUserProfilePage(SysTenantUserProfileQueryDTO queryDTO, Long tenantId);

    /**
     * 查询指定用户的全部活跃租户成员关系（去除逻辑删除）
     *
     * @param userId 用户ID
     * @return {@link List} 租户成员关系列表（按租户ID升序）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysTenantUser> findActiveByUserId(Long userId);

    /**
     * 查询某个租户内的指定用户成员关系
     *
     * @param tenantId 租户ID
     * @param userId   用户ID
     * @return {@link SysTenantUser} 成员关系；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    SysTenantUser findByTenantIdAndUserId(Long tenantId, Long userId);

    /**
     * 判断指定 (tenantId, userId) 关系是否已存在
     *
     * @param tenantId 租户ID
     * @param userId   用户ID
     * @return {@code boolean} true 表示已存在
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean existsByTenantIdAndUserId(Long tenantId, Long userId);

    /**
     * 统计指定租户的活跃成员数量
     *
     * @param tenantId 租户ID
     * @return {@code long} 活跃成员数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    long countActiveByTenantId(Long tenantId);

    /**
     * 求当前租户有效成员与给定用户 ID 的交集
     *
     * @param tenantId 租户 ID
     * @param userIds  用户 ID 集合
     * @return {@link List} 仍有效的用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findActiveUserIdsByTenantIdAndUserIds(Long tenantId, Collection<Long> userIds);

    /**
     * 求指定租户成员与给定用户 ID 的交集，启用和停用的成员都算
     *
     * @param tenantId 租户 ID
     * @param userIds  用户 ID 集合
     * @return {@link List} 属于该租户的用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findUserIdsByTenantIdAndUserIds(Long tenantId, Collection<Long> userIds);

    /**
     * 查询指定租户内一批用户的成员关系，启用和停用的成员都算
     *
     * @param tenantId 租户 ID
     * @param userIds  用户 ID 集合
     * @return {@link List} 成员关系
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysTenantUser> findByTenantIdAndUserIds(Long tenantId, Collection<Long> userIds);

    /**
     * 按成员记录 ID、租户和预期版本号原子递增版本号与更新审计字段
     *
     * @param memberId        租户成员记录 ID
     * @param tenantId        所属租户 ID
     * @param expectedVersion 预期乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean incrementVersion(Long memberId, Long tenantId, Integer expectedVersion);

    /**
     * 按租户和用户 ID 递增有效成员记录版本号与更新审计字段
     *
     * @param tenantId 所属租户 ID
     * @param userId   用户 ID
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean incrementVersionByTenantAndUser(Long tenantId, Long userId);

    /**
     * 查询有效的所有者和租户管理员，重复身份只返回一次
     *
     * @param tenantId 租户 ID
     * @return {@link List} 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findActiveAdminUserIds(Long tenantId);
}
