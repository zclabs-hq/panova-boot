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

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileOverviewVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysFileDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysFileMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 文件记录仓储实现，只读写 sys_file，不关联业务表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
@Repository
@RequiredArgsConstructor
public class SysFileRepositoryImpl implements SysFileRepository {

    private final SysFileMapper sysFileMapper;

    private final SysFileAssembler sysFileAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public RPage<SysFileVO> findPage(SysFileQueryDTO query) {
        String source = query.getBusinessSource();
        FileBusinessType businessSource = StringUtils.isBlank(source) ? null : FileBusinessType.parse(source);
        IPage<SysFileDO> page = sysFileMapper.selectFilePage(
            PageSupport.toPage(query), query, businessSource, UserContextHolder.tenantId());
        return PageSupport.toResult(page).map(sysFileAssembler::toVO);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public List<SysFileOverviewVO> findOverview() {
        return sysFileMapper.selectOverview(UserContextHolder.tenantId());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public SysFile findById(Long id) {
        return sysFileAssembler.toEntity(sysFileMapper.selectById(id));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public List<SysFile> findActiveByIds(List<Long> ids) {
        return sysFileMapper.selectActiveByIds(ids).stream().map(sysFileAssembler::toEntity).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public List<SysFile> findAllById(List<Long> ids) {
        return sysFileMapper.selectByIds(ids).stream().map(sysFileAssembler::toEntity).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public List<SysFileVO> findByBusiness(String module, String type, Long businessId) {
        return findByBusinessIds(module, type, List.of(businessId));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public List<SysFileVO> findByBusinessIds(String module, String type, Collection<Long> businessIds) {
        QueryConditions<SysFileDO> conditions = QueryConditions.lambda(SysFileDO.class)
            .eqAlways(SysFileDO::getBusinessType, type)
            .inAlways(SysFileDO::getBusinessId, businessIds);
        if (module == null) {
            conditions.isNull(SysFileDO::getBusinessModule);
        } else {
            conditions.eqAlways(SysFileDO::getBusinessModule, module);
        }
        Long tenantId = UserContextHolder.tenantId();
        if (tenantId == null) {
            conditions.isNull(SysFileDO::getTenantId);
        } else {
            conditions.eqAlways(SysFileDO::getTenantId, tenantId);
        }
        return sysFileMapper.selectList(conditions.build()).stream().map(sysFileAssembler::toVO).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public void save(SysFile file) {
        SysFileDO data = sysFileAssembler.toDO(file);
        sysFileMapper.insert(data);
        file.setId(data.getId());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public void updateBinding(SysFile file) {
        int updated = sysFileMapper.updateBinding(sysFileAssembler.toDO(file));
        if (updated != 1) {
            throw BizException.i18n("file.conflict");
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public void removeAll(List<SysFile> files) {
        int updated = sysFileMapper.updateDeleted(files.stream().map(sysFileAssembler::toDO).toList());
        if (updated != files.size()) {
            throw BizException.i18n("file.conflict");
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @Override
    public void unbindAll(List<SysFile> files) {
        int updated = sysFileMapper.updateUnbound(files.stream().map(sysFileAssembler::toDO).toList());
        if (updated != files.size()) {
            throw BizException.i18n("file.conflict");
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public List<SysFile> findDeletedBatch(long afterId, int limit) {
        return DataScopeContextHolder.callUnscoped(
            () -> sysFileMapper.selectDeletedBatch(afterId, limit).stream().map(sysFileAssembler::toEntity).toList());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public boolean existsByStorageCode(String storageCode) {
        return DataScopeContextHolder.callUnscoped(() -> sysFileMapper.selectStorageReferenced(storageCode));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-30
     */
    @Override
    public void removePurged(List<Long> ids) {
        if (ids.isEmpty()) {
            return;
        }

        DataScopeContextHolder.runUnscoped(() -> sysFileMapper.deletePurged(ids));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public List<SysFile> findBusinessFiles(String module, String type, List<Long> businessIds) {
        return sysFileMapper.selectBusinessFiles(module, type, businessIds, UserContextHolder.tenantId())
            .stream()
            .map(sysFileAssembler::toEntity)
            .toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public List<String> findBusinessSources() {
        return sysFileMapper.selectBusinessSources(UserContextHolder.tenantId()).stream()
            .map(row -> FileBusinessType.of(row.getBusinessModule(), row.getBusinessType()).code())
            .toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public Set<String> findRegisteredKeys(String storageCode, List<String> objectKeys, Instant since) {
        if (objectKeys.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(sysFileMapper.selectRegisteredKeys(storageCode, objectKeys, since));
    }

    @Override
    public long countQuotaBytes(Long tenantId) {
        return sysFileMapper.selectQuotaBytes(tenantId, SystemFileTypes.TASK_RESULT);
    }
}
