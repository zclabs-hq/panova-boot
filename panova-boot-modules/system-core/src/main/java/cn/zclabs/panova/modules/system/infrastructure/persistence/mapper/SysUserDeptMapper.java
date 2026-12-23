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

import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDeptDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * 用户部门关联 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper
public interface SysUserDeptMapper extends BaseMapper<SysUserDeptDO> {

    /**
     * 查询用户所在的启用且未删除部门，带主部门和负责标记，停用部门不进入登录摘要
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userId   用户 ID
     * @return {@link List} 启用部门的关联与名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserDeptVO> selectSnapshotRowsByUserId(@Param("tenantId") Long tenantId, @Param("userId") Long userId);

    /**
     * 关联读取部门上下文摘要，跳过已删除或停用的部门，限定当前工作区
     *
     * @param tenantId 租户 ID；平台工作区为 null，只返回平台归属的部门关联
     * @param userId   用户 ID
     * @return {@link List} 部门摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserContextVO.DeptSummary> selectContextSummariesByUserId(@Param("tenantId") Long tenantId,
                                                                      @Param("userId") Long userId);

    /**
     * 查询这些用户在指定工作区的部门归属及直属上级，只含未删除的部门
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userIds  用户 ID 集合，不能为空
     * @return {@link List} 部门归属
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserDeptVO> selectLeaderRowsByUserIds(@Param("tenantId") Long tenantId,
                                                  @Param("userIds") Collection<Long> userIds);

    /**
     * 查询这些用户在指定工作区的主部门归属，只含未删除的部门，字段与 {@link #selectLeaderRowsByUserIds} 相同
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userIds  用户 ID 集合，不能为空
     * @return {@link List} 主部门归属，每人至多一行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserDeptVO> selectPrimaryRowsByUserIds(@Param("tenantId") Long tenantId,
                                                   @Param("userIds") Collection<Long> userIds);

    /**
     * 查询指定工作区某部门内已设置直属上级的归属
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param deptId   部门 ID
     * @return {@link List} 已设置上级的归属
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserDeptVO> selectLeaderLinksByDeptId(@Param("tenantId") Long tenantId, @Param("deptId") Long deptId);

    /**
     * 查询指定工作区这些部门的负责人，部门已删除或停用时不返回
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param deptIds  部门 ID，不能为空
     * @return {@link List} 负责人归属行，只含用户 ID 和部门 ID，按部门、用户排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserDeptVO> selectPrincipalRowsByDeptIds(@Param("tenantId") Long tenantId,
                                                     @Param("deptIds") Collection<Long> deptIds);
}
