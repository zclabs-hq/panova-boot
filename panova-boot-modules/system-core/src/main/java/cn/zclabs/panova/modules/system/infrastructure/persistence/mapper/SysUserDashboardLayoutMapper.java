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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDashboardLayoutDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 用户个人工作台布局 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Mapper
public interface SysUserDashboardLayoutMapper extends BaseMapper<SysUserDashboardLayoutDO> {

    /**
     * 查询指定用户在目标工作区与租户下的有效布局记录
     *
     * @param userId        用户 ID
     * @param workspaceType 工作区类型编码
     * @param tenantId      租户 ID，平台后台为空
     * @return {@link SysUserDashboardLayoutDO} 布局记录，无记录时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    SysUserDashboardLayoutDO selectByScope(@Param("userId") Long userId,
                                           @Param("workspaceType") Integer workspaceType,
                                           @Param("tenantId") Long tenantId);

    /**
     * 首次插入工作台布局，初始版本为 0，并发冲突由唯一索引拒绝
     *
     * @param layout 待插入的布局，含主键、归属范围、布局原文与当前操作人
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    int insertLayout(@Param("layout") SysUserDashboardLayoutDO layout);

    /**
     * 按预期版本号更新已有工作台布局并递增版本
     *
     * @param layout          待写入的布局，含归属范围、布局原文（可为空）与当前操作人
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    int updateLayoutByVersion(@Param("layout") SysUserDashboardLayoutDO layout,
                              @Param("expectedVersion") Integer expectedVersion);

    /**
     * 按预期版本号置空指定用户与工作区的工作台布局并保留行，刷新修改审计并递增版本号
     *
     * @param layout          归属范围（用户、工作区类型、租户）与当前操作人
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    int updateLayoutToNull(@Param("layout") SysUserDashboardLayoutDO layout,
                           @Param("expectedVersion") Integer expectedVersion);
}
