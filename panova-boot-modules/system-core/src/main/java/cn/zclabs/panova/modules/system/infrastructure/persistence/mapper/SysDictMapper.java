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

import cn.zclabs.panova.modules.system.application.dto.dict.SysDictQueryDTO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDictDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * 字典 MyBatis Mapper 接口；{@code sys_dict} 不走 {@code TenantLineInnerInterceptor} 自动租户条件，
 * DO 上标注 {@code @TenantIgnoreTable}
 * 同时查询平台默认与当前租户字典，租户有自定义内容时优先返回
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Mapper
public interface SysDictMapper extends BaseMapper<SysDictDO> {

    /**
     * 按主键查询当前工作区可见的字典：平台身份只看平台记录，租户身份看平台与当前租户记录
     *
     * @param id       字典 ID
     * @param tenantId 当前租户 ID；以平台身份登录时传 null
     * @return {@link SysDictDO} 字典数据对象；不存在或不在当前工作区时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SysDictDO selectMergedById(@Param("id") Long id, @Param("tenantId") Long tenantId);

    /**
     * 按主键集合查询当前工作区可见的字典，可见范围与 {@link #selectMergedById} 一致
     *
     * @param ids      字典 ID 集合
     * @param tenantId 当前租户 ID；以平台身份登录时传 null
     * @return {@link List} 可见字典数据对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysDictDO> selectMergedByIds(@Param("ids") Collection<Long> ids, @Param("tenantId") Long tenantId);

    /**
     * 按字典编码查询，租户记录排在平台默认记录之前以实现租户优先；{@code tenantId} 为空时只查询平台记录
     *
     * @param code     字典编码
     * @param tenantId 当前租户 ID；以平台身份登录时传 null
     * @return {@link SysDictDO} 合并后的字典数据对象；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SysDictDO selectMergedByCode(@Param("code") String code, @Param("tenantId") Long tenantId);

    /**
     * 按字典编码集合批量查询，同编码时租户记录排在平台默认记录之前；{@code tenantId} 为空时只查询平台记录
     *
     * @param codes    字典编码集合
     * @param tenantId 当前租户 ID；以平台身份登录时传 null
     * @return {@link List} 合并后的字典数据对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysDictDO> selectMergedByCodes(@Param("codes") Collection<String> codes, @Param("tenantId") Long tenantId);

    /**
     * 查询平台和当前租户合并后同类字典的最大排序
     *
     * @param tenantId 当前租户 ID；平台身份传 null，只查询平台记录
     * @param builtin  是否内置：0-否 1-是
     * @return {@link Integer} 最大排序；没有同类字典时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    Integer selectMergedMaxSort(@Param("tenantId") Long tenantId, @Param("builtin") Integer builtin);

    /**
     * 分页查询字典：内层 {@code DISTINCT ON} 按编码选出优先记录（同编码时租户覆盖平台），外层再按名称、编码和状态筛选并排序
     *
     * @param page     分页参数
     * @param tenantId 当前租户 ID；平台身份传 null，只查询平台记录
     * @param query    业务过滤条件
     * @return {@link IPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    IPage<SysDictDO> selectMergedPage(IPage<SysDictDO> page, @Param("tenantId") Long tenantId,
                                      @Param("query") SysDictQueryDTO query);
}
