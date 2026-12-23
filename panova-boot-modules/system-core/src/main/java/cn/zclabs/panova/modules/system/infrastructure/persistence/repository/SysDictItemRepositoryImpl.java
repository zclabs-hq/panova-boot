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
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysDictItemAssembler;
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.dict.item.SysDictItemVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDictItem;
import cn.zclabs.panova.modules.system.domain.repository.SysDictItemRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDictItemDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysDictItemMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 字典项仓储实现；{@code sys_dict_item} 不走 {@code TenantLineInnerInterceptor} 自动租户条件，
 * 可见范围由父字典归属决定：租户身份看到平台字典与当前租户字典的子项，平台身份只看到平台字典的子项
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Repository
@RequiredArgsConstructor
public class SysDictItemRepositoryImpl
    extends AbstractRepositoryImpl<SysDictItem, SysDictItemVO, SysDictItemQueryDTO, SysDictItemDO, SysDictItemMapper>
    implements SysDictItemRepository {

    private final SysDictItemMapper sysDictItemMapper;

    private final SysDictItemAssembler sysDictItemAssembler;

    @Override
    protected SysDictItemMapper mapper() {
        return sysDictItemMapper;
    }

    @Override
    protected SysDictItemAssembler assembler() {
        return sysDictItemAssembler;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public SysDictItem findById(Long id) {
        return sysDictItemAssembler.toEntity(sysDictItemMapper.selectVisibleById(id, UserContextHolder.tenantId()));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public SysDictItemVO findVOById(Long id) {
        return sysDictItemAssembler.toVO(sysDictItemMapper.selectVisibleById(id, UserContextHolder.tenantId()));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public List<SysDictItem> findByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return List.of();
        }
        return sysDictItemMapper.selectVisibleByIds(ids, UserContextHolder.tenantId()).stream()
            .map(sysDictItemAssembler::toEntity).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public List<SysDictItemVO> findEnabledByCode(String dictCode) {
        return sysDictItemMapper.selectEnabledByCode(dictCode, UserContextHolder.tenantId()).stream()
            .map(sysDictItemAssembler::toVO).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public List<SysDictItemVO> findAllEnabled() {
        return sysDictItemMapper.selectAllEnabled(UserContextHolder.tenantId()).stream()
            .map(sysDictItemAssembler::toVO).toList();
    }

    @Override
    public void removeByDictIds(Collection<Long> dictIds) {
        LambdaQueryWrapper<SysDictItemDO> wrapper = QueryConditions.lambda(SysDictItemDO.class)
            .inAlways(SysDictItemDO::getDictId, dictIds).build();
        sysDictItemMapper.delete(wrapper);
    }

    @Override
    public List<SysDictItem> findByDictId(Long dictId) {
        LambdaQueryWrapper<SysDictItemDO> wrapper = QueryConditions.lambda(SysDictItemDO.class)
            .eqAlways(SysDictItemDO::getDictId, dictId).orderByAsc(SysDictItemDO::getSort).build();
        return findEntityList(wrapper);
    }

    @Override
    public List<SysDictItem> findByDictIds(Collection<Long> dictIds) {
        if (ObjectUtils.isEmpty(dictIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysDictItemDO> wrapper = QueryConditions.lambda(SysDictItemDO.class)
            .inAlways(SysDictItemDO::getDictId, dictIds)
            .orderByAsc(SysDictItemDO::getDictId)
            .orderByAsc(SysDictItemDO::getSort)
            .build();
        return findEntityList(wrapper);
    }

    @Override
    public void saveAll(Collection<SysDictItem> items) {
        saveBatch(items);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public RPage<SysDictItemVO> findPage(SysDictItemQueryDTO queryDTO) {
        IPage<SysDictItemDO> page = PageSupport.toPage(queryDTO);
        IPage<SysDictItemDO> itemPage = sysDictItemMapper.selectVisiblePage(page, UserContextHolder.tenantId(), queryDTO);
        return PageSupport.toResult(itemPage).map(sysDictItemAssembler::toVO);
    }
}
