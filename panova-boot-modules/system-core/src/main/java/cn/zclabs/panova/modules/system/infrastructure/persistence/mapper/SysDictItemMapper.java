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

import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemQueryDTO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDictItemDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * 字典项 MyBatis Mapper 接口，查询按父字典归属限定子项的可见范围
 * {@code sys_dict_item} 通过 {@code @TenantIgnoreTable} 跳过自动租户条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Mapper
public interface SysDictItemMapper extends BaseMapper<SysDictItemDO> {

    /**
     * 按主键查询当前工作区可见的字典项
     * 平台工作区只取平台字典的子项，租户工作区同时取平台字典和当前租户字典的子项
     *
     * @param id       字典项 ID
     * @param tenantId 当前租户 ID；以平台身份登录时传 null，只看平台字典的子项
     * @return {@link SysDictItemDO} 字典项数据对象；不存在或父字典不可见时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SysDictItemDO selectVisibleById(@Param("id") Long id, @Param("tenantId") Long tenantId);

    /**
     * 按主键集合查询当前工作区可见的字典项，可见范围与 {@link #selectVisibleById} 一致
     *
     * @param ids      字典项 ID 集合
     * @param tenantId 当前租户 ID；以平台身份登录时传 null
     * @return {@link List} 可见字典项数据对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysDictItemDO> selectVisibleByIds(@Param("ids") Collection<Long> ids, @Param("tenantId") Long tenantId);

    /**
     * 分页查询当前工作区可见的字典项，按父字典归属限定范围，再按查询对象筛选
     *
     * @param page     分页参数
     * @param tenantId 当前租户 ID；平台身份传 null，只查询平台字典的子项
     * @param query    业务过滤条件
     * @return {@link IPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    IPage<SysDictItemDO> selectVisiblePage(IPage<SysDictItemDO> page, @Param("tenantId") Long tenantId,
                                           @Param("query") SysDictItemQueryDTO query);

    /**
     * 查询当前工作区全部启用字典项，仅保留启用父字典下的启用项；供前端全量下拉选项
     *
     * @param tenantId 当前租户 ID；平台身份传 null，只查询平台字典的子项
     * @return {@link List} 启用字典项列表，按字典编码、排序升序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysDictItemDO> selectAllEnabled(@Param("tenantId") Long tenantId);

    /**
     * 按编码从启用字典中选出父字典，优先选当前租户字典，其次选平台字典
     * 仅返回所选字典下的启用项，找不到启用字典时返回空列表
     *
     * @param dictCode 字典编码
     * @param tenantId 当前租户 ID；平台身份传 null，只查询平台字典的子项
     * @return {@link List} 启用字典项列表，按排序升序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysDictItemDO> selectEnabledByCode(@Param("dictCode") String dictCode, @Param("tenantId") Long tenantId);
}
