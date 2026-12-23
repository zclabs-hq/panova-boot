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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserTableLayoutDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 用户表格列布局 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-27
 */
@Mapper
public interface SysUserTableLayoutMapper extends BaseMapper<SysUserTableLayoutDO> {

    /**
     * 按用户、工作区与表格标识查询有效列布局行（包含已重置为空的行以返回版本）
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @param tableKey 表格标识
     * @return {@link SysUserTableLayoutDO} 布局记录，从未保存时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    SysUserTableLayoutDO selectByScope(@Param("userId") Long userId,
                                       @Param("tenantId") Long tenantId,
                                       @Param("tableKey") String tableKey);

    /**
     * 首次插入用户表格列布局，并发重复创建由唯一索引拒绝
     *
     * @param layout 待插入的布局记录
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    int insertLayout(@Param("layout") SysUserTableLayoutDO layout);

    /**
     * 按作用域和预期版本更新已有列布局并递增版本号
     *
     * @param layout          待写入的布局内容与审计信息
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    int updateLayoutByVersion(@Param("layout") SysUserTableLayoutDO layout,
                              @Param("expectedVersion") Integer expectedVersion);

    /**
     * 按作用域和预期版本将列布局置空并递增版本号，保留原行以便后续编辑继续校验版本
     *
     * @param layout          目标作用域与修改审计信息
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    int updateLayoutToNullByVersion(@Param("layout") SysUserTableLayoutDO layout,
                                    @Param("expectedVersion") Integer expectedVersion);
}
