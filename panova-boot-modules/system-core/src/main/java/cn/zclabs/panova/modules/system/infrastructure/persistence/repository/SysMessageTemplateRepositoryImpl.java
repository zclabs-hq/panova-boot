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

import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageTemplateAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageTemplateRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageTemplateDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageTemplateMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 消息模板仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Repository
@RequiredArgsConstructor
public class SysMessageTemplateRepositoryImpl implements SysMessageTemplateRepository {

    private final SysMessageTemplateMapper sysMessageTemplateMapper;

    private final SysMessageTemplateAssembler sysMessageTemplateAssembler;

    @Override
    public List<SysMessageTemplate> findAll() {
        return sysMessageTemplateMapper.selectList(null).stream().map(sysMessageTemplateAssembler::toEntity).toList();
    }

    @Override
    public SysMessageTemplate findById(Long id) {
        return sysMessageTemplateAssembler.toEntity(sysMessageTemplateMapper.selectById(id));
    }

    @Override
    public SysMessageTemplate findByCode(Long tenantId, String code) {
        LambdaQueryWrapper<SysMessageTemplateDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysMessageTemplateDO::getCode, code)
            .build();
        return sysMessageTemplateAssembler.toEntity(sysMessageTemplateMapper.selectOne(wrapper));
    }

    @Override
    public List<SysMessageTemplate> findVisibleByCodes(Long tenantId, Collection<String> codes) {
        if (codes.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapper<SysMessageTemplateDO> wrapper = visibleConditions(tenantId)
            .inAlways(SysMessageTemplateDO::getCode, codes)
            .build();
        return preferWorkspace(sysMessageTemplateMapper.selectList(wrapper));
    }

    @Override
    public List<SysMessageTemplate> findAllVisible(Long tenantId) {
        LambdaQueryWrapper<SysMessageTemplateDO> wrapper = visibleConditions(tenantId)
            .orderByAsc(SysMessageTemplateDO::getCode)
            .build();
        return preferWorkspace(sysMessageTemplateMapper.selectList(wrapper));
    }

    @Override
    public boolean existsByCode(Long tenantId, String code) {
        LambdaQueryWrapper<SysMessageTemplateDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysMessageTemplateDO::getCode, code)
            .build();
        return sysMessageTemplateMapper.exists(wrapper);
    }

    @Override
    public boolean existsTenantByCode(String code) {
        LambdaQueryWrapper<SysMessageTemplateDO> wrapper = QueryConditions.lambda(SysMessageTemplateDO.class)
            .isNotNull(SysMessageTemplateDO::getTenantId)
            .eqAlways(SysMessageTemplateDO::getCode, code)
            .build();
        return sysMessageTemplateMapper.exists(wrapper);
    }

    @Override
    public boolean existsByName(Long tenantId, String name, Long excludeId) {
        LambdaQueryWrapper<SysMessageTemplateDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysMessageTemplateDO::getName, name)
            .ne(SysMessageTemplateDO::getId, excludeId)
            .build();
        return sysMessageTemplateMapper.exists(wrapper);
    }

    @Override
    public void save(SysMessageTemplate template) {
        SysMessageTemplateDO dataObject = sysMessageTemplateAssembler.toDO(template);
        sysMessageTemplateMapper.insert(dataObject);
        template.setId(dataObject.getId());
    }

    @Override
    public boolean update(SysMessageTemplate template) {
        return sysMessageTemplateMapper.updateById(sysMessageTemplateAssembler.toDO(template)) > 0;
    }

    @Override
    public boolean remove(Long id, Integer version) {
        LambdaQueryWrapper<SysMessageTemplateDO> wrapper = QueryConditions.lambda(SysMessageTemplateDO.class)
            .eqAlways(SysMessageTemplateDO::getId, id)
            .eqAlways(SysMessageTemplateDO::getVersion, version)
            .build();
        return sysMessageTemplateMapper.delete(wrapper) > 0;
    }

    /**
     * 工作区可以使用的模板：平台只看平台模板，租户看本租户和平台的模板
     *
     * @param tenantId 租户 ID，平台为空
     * @return {@link QueryConditions} 条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private QueryConditions<SysMessageTemplateDO> visibleConditions(Long tenantId) {
        if (tenantId == null) {
            return workspaceConditions(null);
        }
        return QueryConditions.lambda(SysMessageTemplateDO.class).and(conditions -> conditions
            .isNull(SysMessageTemplateDO::getTenantId).or().eqAlways(SysMessageTemplateDO::getTenantId, tenantId));
    }

    /**
     * 本工作区的模板排在平台模板之前，编码相同的平台模板不再返回；平台以后新增的编码可能与租户已有的重复，
     * 这时租户的引用仍指向自己的模板
     *
     * @param dataObjects 本工作区和平台的模板，各自已按需要的顺序排列
     * @return {@link List} 模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<SysMessageTemplate> preferWorkspace(List<SysMessageTemplateDO> dataObjects) {
        Set<String> owned = dataObjects.stream().filter(dataObject -> dataObject.getTenantId() != null)
            .map(SysMessageTemplateDO::getCode).collect(Collectors.toSet());
        return Stream.concat(
                dataObjects.stream().filter(dataObject -> dataObject.getTenantId() != null),
                dataObjects.stream().filter(dataObject -> dataObject.getTenantId() == null
                    && !owned.contains(dataObject.getCode())))
            .map(sysMessageTemplateAssembler::toEntity).toList();
    }

    /**
     * 按工作区限定：平台为租户 ID 为空，租户为本租户
     *
     * @param tenantId 租户 ID，平台为空
     * @return {@link QueryConditions} 查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private QueryConditions<SysMessageTemplateDO> workspaceConditions(Long tenantId) {
        QueryConditions<SysMessageTemplateDO> conditions = QueryConditions.lambda(SysMessageTemplateDO.class);
        if (tenantId == null) {
            return conditions.isNull(SysMessageTemplateDO::getTenantId);
        }
        return conditions.eqAlways(SysMessageTemplateDO::getTenantId, tenantId);
    }

    @Override
    public boolean existsBySmsChannelCode(String code) {
        return sysMessageTemplateMapper.exists(QueryConditions.lambda(SysMessageTemplateDO.class)
            .eqAlways(SysMessageTemplateDO::getSmsChannelCode, code)
            .build());
    }
}
