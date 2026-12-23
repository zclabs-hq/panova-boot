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

import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleUserVO;
import cn.zclabs.panova.modules.system.controller.vo.user.role.SysUserRolePageVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserRoleDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 用户角色关联 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Mapper
public interface SysUserRoleMapper extends BaseMapper<SysUserRoleDO> {

    /**
     * 分页查询指定角色的用户关联（含用户详情）
     *
     * @param page            分页参数
     * @param roleId          角色ID
     * @param keyword         关键词（姓名或账号模糊查询）
     * @param platformContext 是否平台工作区
     * @return {@link IPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    IPage<SysRoleUserVO> selectAllocatedUsersPageByRoleId(IPage<SysUserRolePageVO> page, @Param("roleId") Long roleId,
                                                          @Param("keyword") String keyword,
                                                          @Param("platformContext") boolean platformContext);

    /**
     * 查询直接绑定了指定平台角色的用户，平台角色和平台绑定的 tenant_id 都为空
     *
     * @param roleCode 角色编码
     * @return {@link List} 用户 ID，按 ID 升序且不重复
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<Long> selectPlatformUserIdsByRoleCode(@Param("roleCode") String roleCode);

}
