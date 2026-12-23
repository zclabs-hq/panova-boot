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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserTableViewDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 用户保存视图 Mapper
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-20
 */
@Mapper
public interface SysUserTableViewMapper extends BaseMapper<SysUserTableViewDO> {

    /**
     * 查询用户在指定访问范围和表格下的全部视图
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @param tableKey 表格标识
     * @return {@link List} 视图列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    List<SysUserTableViewDO> selectAllScoped(@Param("userId") Long userId, @Param("tenantId") Long tenantId,
                                             @Param("tableKey") String tableKey);

    /**
     * 统计用户在指定访问范围和表格下保存的视图数量
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @param tableKey 表格标识
     * @return {@code long} 保存视图数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    long selectScopedCount(@Param("userId") Long userId, @Param("tenantId") Long tenantId,
                           @Param("tableKey") String tableKey);

    /**
     * 按 ID 和完整访问范围查询视图
     *
     * @param id       视图 ID
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @return {@link SysUserTableViewDO} 视图，不存在时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    SysUserTableViewDO selectOneScoped(@Param("id") Long id, @Param("userId") Long userId,
                                       @Param("tenantId") Long tenantId);

    /**
     * 统计同一访问范围和表格下的同名视图
     *
     * @param userId     用户 ID
     * @param tenantId   租户 ID，平台工作区为 {@code null}
     * @param tableKey   表格标识
     * @param name       视图名称
     * @param excludedId 更新时排除的视图 ID
     * @return {@code int} 匹配数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    int selectNameCount(@Param("userId") Long userId, @Param("tenantId") Long tenantId,
                        @Param("tableKey") String tableKey, @Param("name") String name,
                        @Param("excludedId") Long excludedId);

    /**
     * 在完整访问范围约束下更新视图
     *
     * @param entity   视图数据
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    int updateScoped(@Param("entity") SysUserTableViewDO entity, @Param("userId") Long userId,
                     @Param("tenantId") Long tenantId);

    /**
     * 在完整访问范围约束下软删除视图
     *
     * @param id              视图 ID
     * @param userId          用户 ID
     * @param tenantId        租户 ID，平台工作区为 {@code null}
     * @param tableKey        表格标识
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    int deleteScoped(@Param("id") Long id, @Param("userId") Long userId,
                     @Param("tenantId") Long tenantId, @Param("tableKey") String tableKey,
                     @Param("expectedVersion") Integer expectedVersion);

    /**
     * 清除当前表格已有的默认视图
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @param tableKey 表格标识
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    int updateClearDefaultScoped(@Param("userId") Long userId, @Param("tenantId") Long tenantId,
                                 @Param("tableKey") String tableKey);

    /**
     * 把访问范围内的指定视图设为默认视图
     *
     * @param id       视图 ID
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @param tableKey 表格标识
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    int updateSetDefaultScoped(@Param("id") Long id, @Param("userId") Long userId,
                               @Param("tenantId") Long tenantId, @Param("tableKey") String tableKey);
}
