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

import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.FileTemplateType;
import cn.zclabs.panova.modules.system.application.assembler.SysFileTemplateAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysFileTemplate;
import cn.zclabs.panova.modules.system.domain.repository.SysFileTemplateRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysFileTemplateDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysFileTemplateMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 单据模板仓储实现，表不经过租户拦截器，按工作区显式拼租户条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-13
 */
@Repository
@RequiredArgsConstructor
public class SysFileTemplateRepositoryImpl implements SysFileTemplateRepository {

    private final SysFileTemplateMapper sysFileTemplateMapper;

    private final SysFileTemplateAssembler sysFileTemplateAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @Override
    public SysFileTemplate findById(Long tenantId, Long id) {
        LambdaQueryWrapper<SysFileTemplateDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysFileTemplateDO::getId, id)
            .build();
        return sysFileTemplateAssembler.toEntity(sysFileTemplateMapper.selectOne(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public List<SysFileTemplate> findByWorkspace(Long tenantId, String businessModule, String businessType,
                                                 FileTemplateType templateType, String locale) {
        LambdaQueryWrapper<SysFileTemplateDO> wrapper = workspaceConditions(tenantId)
            .eq(SysFileTemplateDO::getBusinessModule, businessModule)
            .eq(SysFileTemplateDO::getBusinessType, businessType)
            .eq(SysFileTemplateDO::getTemplateType, templateType == null ? null : templateType.name())
            .eq(SysFileTemplateDO::getLocale, locale)
            .build()
            .orderByAsc(SysFileTemplateDO::getBusinessModule, SysFileTemplateDO::getBusinessType,
                SysFileTemplateDO::getTemplateType, SysFileTemplateDO::getSort, SysFileTemplateDO::getCode,
                SysFileTemplateDO::getLocale, SysFileTemplateDO::getFileFormat);
        return toEntities(sysFileTemplateMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public List<SysFileTemplate> findGroup(Long tenantId, String businessModule, String businessType,
                                           FileTemplateType templateType, String code, String locale) {
        LambdaQueryWrapper<SysFileTemplateDO> wrapper = businessConditions(workspaceConditions(tenantId),
            businessModule, businessType, templateType)
            .eqAlways(SysFileTemplateDO::getCode, code)
            .eq(SysFileTemplateDO::getLocale, locale)
            .build()
            .orderByAsc(SysFileTemplateDO::getLocale, SysFileTemplateDO::getFileFormat);
        return toEntities(sysFileTemplateMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @Override
    public List<SysFileTemplate> findWithPlatform(Long tenantId, String businessModule, String businessType,
                                                  FileTemplateType templateType) {
        QueryConditions<SysFileTemplateDO> conditions = QueryConditions.lambda(SysFileTemplateDO.class);
        if (tenantId == null) {
            conditions.isNull(SysFileTemplateDO::getTenantId);
        } else {
            conditions.and(scope -> scope.eqAlways(SysFileTemplateDO::getTenantId, tenantId).or()
                .isNull(SysFileTemplateDO::getTenantId));
        }
        LambdaQueryWrapper<SysFileTemplateDO> wrapper = businessConditions(conditions, businessModule, businessType,
            templateType)
            .build()
            .orderByAsc(SysFileTemplateDO::getSort, SysFileTemplateDO::getCode, SysFileTemplateDO::getLocale,
                SysFileTemplateDO::getFileFormat);
        return toEntities(sysFileTemplateMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public boolean existsGroup(Long tenantId, String businessModule, String businessType,
                               FileTemplateType templateType, String code) {
        return sysFileTemplateMapper.exists(businessConditions(workspaceConditions(tenantId),
            businessModule, businessType, templateType)
            .eqAlways(SysFileTemplateDO::getCode, code)
            .build());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public boolean exists(Long tenantId, String businessModule, String businessType, FileTemplateType templateType,
                          String code, String locale, FileFormat fileFormat) {
        QueryConditions<SysFileTemplateDO> conditions = businessConditions(workspaceConditions(tenantId),
            businessModule, businessType, templateType)
            .eqAlways(SysFileTemplateDO::getCode, code)
            .eqAlways(SysFileTemplateDO::getLocale, locale);
        if (fileFormat == null) {
            conditions.isNull(SysFileTemplateDO::getFileFormat);
        } else {
            conditions.eqAlways(SysFileTemplateDO::getFileFormat, fileFormat.name());
        }
        return sysFileTemplateMapper.exists(conditions.build());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @Override
    public boolean existsVersion(Long tenantId, Long id, int version) {
        return sysFileTemplateMapper.exists(workspaceConditions(tenantId)
            .eqAlways(SysFileTemplateDO::getId, id)
            .eqAlways(SysFileTemplateDO::getVersion, version)
            .build());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @Override
    public void save(SysFileTemplate template) {
        SysFileTemplateDO dataObject = sysFileTemplateAssembler.toDO(template);
        sysFileTemplateMapper.insert(dataObject);
        template.setId(dataObject.getId());
        template.setVersion(dataObject.getVersion());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @Override
    public boolean update(SysFileTemplate template) {
        return sysFileTemplateMapper.updateById(sysFileTemplateAssembler.toDO(template)) > 0;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @Override
    public boolean removeByIdAndVersion(Long tenantId, Long id, Integer expectedVersion) {
        LambdaUpdateWrapper<SysFileTemplateDO> wrapper = UpdateConditions.lambda(SysFileTemplateDO.class)
            .eq(SysFileTemplateDO::getId, id)
            .eq(SysFileTemplateDO::getVersion, expectedVersion)
            .eq(SysFileTemplateDO::getDeleted, FlagUtils.toValue(false))
            .workspace(SysFileTemplateDO::getTenantId, tenantId)
            .set(SysFileTemplateDO::getDeleted, FlagUtils.toValue(true))
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysFileTemplateMapper.update(null, wrapper) == 1;
    }

    /**
     * 按工作区限定租户条件，平台为租户 ID 为空的行
     *
     * @param tenantId 工作区租户，平台为 null
     * @return {@link QueryConditions} 带租户条件的查询
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static QueryConditions<SysFileTemplateDO> workspaceConditions(Long tenantId) {
        QueryConditions<SysFileTemplateDO> conditions = QueryConditions.lambda(SysFileTemplateDO.class);
        if (tenantId == null) {
            return conditions.isNull(SysFileTemplateDO::getTenantId);
        }
        return conditions.eqAlways(SysFileTemplateDO::getTenantId, tenantId);
    }

    /**
     * 限定业务和模板类型
     *
     * @param conditions     已带工作区条件的查询
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param templateType   模板类型
     * @return {@link QueryConditions} 同一个查询
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static QueryConditions<SysFileTemplateDO> businessConditions(QueryConditions<SysFileTemplateDO> conditions,
                                                                         String businessModule, String businessType, FileTemplateType templateType) {
        return conditions
            .eqAlways(SysFileTemplateDO::getBusinessModule, businessModule)
            .eqAlways(SysFileTemplateDO::getBusinessType, businessType)
            .eqAlways(SysFileTemplateDO::getTemplateType, templateType.name());
    }

    /**
     * 持久化对象批量转领域对象
     *
     * @param rows 持久化对象
     * @return {@link List} 模板，顺序不变
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private List<SysFileTemplate> toEntities(List<SysFileTemplateDO> rows) {
        return rows.stream().map(sysFileTemplateAssembler::toEntity).toList();
    }
}
