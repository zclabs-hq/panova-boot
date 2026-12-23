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

import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.application.dto.identity.SysIdentityQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.identity.SysIdentityVO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;

import java.util.Collection;
import java.util.List;

/**
 * 登录身份仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
public interface SysIdentityRepository extends Repository<SysIdentity, SysIdentityVO, SysIdentityQueryDTO, Long> {

    /**
     * 按身份类型与登录标识查询身份，不区分是否已验证；用于判断标识是否已被占用
     *
     * @param identityType 登录身份类型
     * @param identifier   存储格式的登录标识
     * @return {@link SysIdentity} 登录身份；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    SysIdentity findByTypeAndIdentifier(IdentityType identityType, String identifier);

    /**
     * 按身份类型与登录标识查询已验证的身份，供登录和发送登录验证码使用
     *
     * @param identityType 登录身份类型
     * @param identifier   存储格式的登录标识
     * @return {@link SysIdentity} 已验证的登录身份；不存在或未验证返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    SysIdentity findVerifiedByTypeAndIdentifier(IdentityType identityType, String identifier);

    /**
     * 按用户与身份类型查询身份，每个用户每种方式至多一条
     *
     * @param userId       用户ID
     * @param identityType 登录身份类型
     * @return {@link SysIdentity} 登录身份；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    SysIdentity findByUserIdAndType(Long userId, IdentityType identityType);

    /**
     * 按用户与身份类型查询已验证的身份，供验证身份时选择验证码接收地址
     *
     * @param userId       用户ID
     * @param identityType 登录身份类型
     * @return {@link SysIdentity} 已验证的登录身份；不存在或未验证返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    SysIdentity findVerifiedByUserIdAndType(Long userId, IdentityType identityType);

    /**
     * 批量查询多个用户已验证的身份，供消息中心选择内部用户的邮件和短信地址，一次准备只查一次
     *
     * @param userIds       用户ID
     * @param identityTypes 登录身份类型
     * @return {@link List} 已验证的登录身份；用户或类型为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    List<SysIdentity> findVerifiedByUserIds(Collection<Long> userIds, Collection<IdentityType> identityTypes);

    /**
     * 批量查询多个用户启用且已验证的身份，供消息中心读取即时通讯绑定标识
     *
     * @param userIds       用户ID
     * @param identityTypes 登录身份类型
     * @return {@link List} 启用且已验证的登录身份；用户或类型为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    List<SysIdentity> findEnabledVerifiedByUserIds(Collection<Long> userIds, Collection<IdentityType> identityTypes);

    /**
     * 查询用户的全部登录身份
     *
     * @param userId 用户ID
     * @return {@link List} 登录身份列表，按创建时间升序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    List<SysIdentity> findByUserId(Long userId);

    /**
     * 统计用户的登录身份数量
     *
     * @param userId 用户ID
     * @return {@code long} 登录身份数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    long countByUserId(Long userId);

    /**
     * 判断指定身份类型与登录标识是否已存在；账号忽略大小写比较
     *
     * @param identityType 登录身份类型
     * @param identifier   登录标识
     * @return {@code boolean} true 表示已存在
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    boolean existsByTypeAndIdentifier(IdentityType identityType, String identifier);

    /**
     * 批量逻辑删除指定用户的全部登录身份，释放账号、邮箱、手机号及扫码平台绑定
     *
     * @param userIds 用户 ID 集合，空集合不执行删除
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    void removeByUserIds(Collection<Long> userIds);
}
