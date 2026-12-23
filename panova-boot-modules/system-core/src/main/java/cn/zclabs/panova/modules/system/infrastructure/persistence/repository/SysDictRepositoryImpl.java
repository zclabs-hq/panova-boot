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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysDictAssembler;
import cn.zclabs.panova.modules.system.application.dto.dict.SysDictQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.dict.SysDictVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;
import cn.zclabs.panova.modules.system.domain.repository.SysDictRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDictDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysDictMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 字典仓储实现；{@code sys_dict} 不走 {@code TenantLineInnerInterceptor} 自动租户条件，
 * 租户身份会合并读取平台默认字典和当前租户字典，同编码时租户值优先
 * 平台身份只读平台默认字典；写入审计字段由 {@code AuditFieldFillHandler} 处理，租户身份自动写入租户标识，平台身份保持平台范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Repository
@RequiredArgsConstructor
public class SysDictRepositoryImpl
    extends AbstractRepositoryImpl<SysDict, SysDictVO, SysDictQueryDTO, SysDictDO, SysDictMapper> implements SysDictRepository {

    private final SysDictMapper sysDictMapper;

    private final SysDictAssembler sysDictAssembler;

    @Override
    protected SysDictMapper mapper() {
        return sysDictMapper;
    }

    @Override
    protected SysDictAssembler assembler() {
        return sysDictAssembler;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public SysDict findById(Long id) {
        return sysDictAssembler.toEntity(sysDictMapper.selectMergedById(id, UserContextHolder.tenantId()));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public SysDictVO findVOById(Long id) {
        return sysDictAssembler.toVO(sysDictMapper.selectMergedById(id, UserContextHolder.tenantId()));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public List<SysDict> findByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return List.of();
        }
        return sysDictMapper.selectMergedByIds(ids, UserContextHolder.tenantId()).stream()
            .map(sysDictAssembler::toEntity).toList();
    }

    /**
     * 按字典编码查询，当前租户有自定义字典时优先返回，否则返回平台默认字典；平台身份只查询平台默认记录
     *
     * @param code 字典编码
     * @return {@link SysDict} 合并后的字典实体；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public SysDict findByCode(String code) {
        Long tenantId = UserContextHolder.tenantId();
        return sysDictAssembler.toEntity(sysDictMapper.selectMergedByCode(code, tenantId));
    }

    /**
     * 按字典编码集合批量查询，同编码时当前租户字典优先于平台默认字典；平台身份只查询平台默认记录
     *
     * @param codes 字典编码集合
     * @return {@link List} 合并后的字典实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public List<SysDict> findByCodes(Collection<String> codes) {
        if (ObjectUtils.isEmpty(codes)) {
            return List.of();
        }
        return sysDictMapper.selectMergedByCodes(codes, UserContextHolder.tenantId()).stream()
            .map(sysDictAssembler::toEntity).toList();
    }

    /**
     * 查询平台和当前租户合并后同类字典的最大排序，平台身份只看平台字典
     *
     * @param builtin 是否内置字典
     * @return {@link Integer} 最大排序；没有同类字典时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public Integer findMaxSort(boolean builtin) {
        return sysDictMapper.selectMergedMaxSort(UserContextHolder.tenantId(), FlagUtils.toValue(builtin));
    }

    /**
     * 分页查询字典：内层 {@code DISTINCT ON (code)} 完成"平台 ∪ 当前租户"合并，外层按业务过滤条件筛选
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public RPage<SysDictVO> findPage(SysDictQueryDTO queryDTO) {
        Long tenantId = UserContextHolder.tenantId();
        IPage<SysDictDO> page = PageSupport.toPage(queryDTO);
        IPage<SysDictDO> dictPage = sysDictMapper.selectMergedPage(page, tenantId, queryDTO);
        return PageSupport.toResult(dictPage).map(sysDictAssembler::toVO);
    }
}
