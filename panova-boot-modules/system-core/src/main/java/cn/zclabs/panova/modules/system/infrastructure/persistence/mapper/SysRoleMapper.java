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

package cn.zclabs.panova.modules.system.infrastructure.persistence.mapper;

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRoleDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * 角色 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Mapper
public interface SysRoleMapper extends BaseMapper<SysRoleDO> {

    /**
     * 查询用户的角色编码，包括直接分配和通过岗位继承的角色，结果已去重
     *
     * @param userId          用户 ID
     * @param platformContext 是否平台工作区
     * @return {@link List} 角色编码列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<String> selectCodesByUserId(@Param("userId") Long userId,
                                     @Param("platformContext") boolean platformContext);

    /**
     * 跨工作区查询特权平台角色绑定，租户邀请和账号保护也要检查已停用的角色
     *
     * @param userId       用户 ID
     * @param baseRoleCode 需排除的基础角色编码（{@code COMMON_USER}），排除后仅特权平台角色参与判定
     * @return {@code boolean} true 表示用户至少持有一个未删除、非基础角色的平台角色绑定
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @InterceptorIgnore(tenantLine = "true")
    boolean selectExistsPlatformRoleByUserId(@Param("userId") Long userId,
                                             @Param("baseRoleCode") String baseRoleCode);

    /**
     * 判断用户能否以平台身份登录，不受当前工作区的租户条件影响
     *
     * @param userId       用户 ID
     * @param baseRoleCode 默认基础角色编码
     * @return {@code boolean} 用户是否绑定了启用的特权平台角色
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    @InterceptorIgnore(tenantLine = "true")
    boolean selectExistsEnabledPlatformRoleByUserId(@Param("userId") Long userId,
                                                    @Param("baseRoleCode") String baseRoleCode);

    /**
     * 查询用户的角色，包括直接分配和通过岗位继承的角色，结果已去重
     *
     * @param userId          用户 ID
     * @param platformContext 是否平台工作区
     * @param enabledOnly     是否只返回已启用角色；登录上下文和鉴权必须为 true
     * @return {@link List} 角色 数据对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysRoleDO> selectByUserId(@Param("userId") Long userId,
                                   @Param("platformContext") boolean platformContext,
                                   @Param("enabledOnly") boolean enabledOnly);

    /**
     * 批量查询拥有指定角色的用户 ID（含直接分配与岗位继承，已去重）
     * 只查用户 ID，供清除会话或删除前检查使用，避免每个角色单独查询一次
     *
     * @param roleIds         角色 ID 集合（不可为空）
     * @param platformContext 是否平台工作区
     * @return {@link List} 用户 ID 列表（去重）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<Long> selectAllocatedUserIdsByRoleIds(@Param("roleIds") Collection<Long> roleIds,
                                               @Param("platformContext") boolean platformContext);

}
