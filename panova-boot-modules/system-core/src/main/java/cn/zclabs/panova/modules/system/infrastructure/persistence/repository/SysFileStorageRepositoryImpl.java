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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysFileStorageAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFileStorage;
import cn.zclabs.panova.modules.system.domain.repository.SysFileStorageRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysFileStorageDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysFileStorageMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 文件存储实例配置仓储实现；{@code sys_file_storage} 在租户排除清单中，读取不追加租户条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
@Repository
@RequiredArgsConstructor
public class SysFileStorageRepositoryImpl
    extends AbstractRepositoryImpl<SysFileStorage, SysFileStorageVO, SysFileStorageQueryDTO, SysFileStorageDO, SysFileStorageMapper>
    implements SysFileStorageRepository {

    private final SysFileStorageMapper sysFileStorageMapper;

    private final SysFileStorageAssembler sysFileStorageAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    protected SysFileStorageMapper mapper() {
        return sysFileStorageMapper;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    protected SysFileStorageAssembler assembler() {
        return sysFileStorageAssembler;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    public SysFileStorage findByCode(String code) {
        if (StringUtils.isBlank(code)) {
            return null;
        }
        SysFileStorageDO dataObject = sysFileStorageMapper.selectOne(
            QueryConditions.lambda(SysFileStorageDO.class).eqAlways(SysFileStorageDO::getCode, code).build());
        return sysFileStorageAssembler.toEntity(dataObject);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    public SysFileStorage findDefault() {
        SysFileStorageDO dataObject = sysFileStorageMapper.selectOne(QueryConditions.lambda(SysFileStorageDO.class)
            .eqAlways(SysFileStorageDO::getIsDefault, FlagUtils.toValue(true))
            .build());
        return sysFileStorageAssembler.toEntity(dataObject);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    public List<SysFileStorage> findAll() {
        return findEntityList(QueryConditions.lambda(SysFileStorageDO.class)
            .orderByDesc(SysFileStorageDO::getIsDefault)
            .orderByAsc(SysFileStorageDO::getCreatedAt, SysFileStorageDO::getId)
            .build());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    public boolean existsByCode(String code) {
        return exists(QueryConditions.lambda(SysFileStorageDO.class).eqAlways(SysFileStorageDO::getCode, code).build());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    public int updateStatus(Long id, Integer status) {
        UpdateConditions<SysFileStorageDO> conditions = UpdateConditions.lambda(SysFileStorageDO.class)
            .eq(SysFileStorageDO::getId, id)
            .ne(SysFileStorageDO::getStatus, status)
            .set(SysFileStorageDO::getStatus, status)
            .setSql("version = version + 1");
        if (CommonStatus.DISABLED.matches(status)) {
            conditions.eq(SysFileStorageDO::getIsDefault, FlagUtils.toValue(false));
        }
        return sysFileStorageMapper.update(null, conditions.build());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    public int clearDefault() {
        LambdaUpdateWrapper<SysFileStorageDO> wrapper = UpdateConditions.lambda(SysFileStorageDO.class)
            .eq(SysFileStorageDO::getIsDefault, FlagUtils.toValue(true))
            .set(SysFileStorageDO::getIsDefault, FlagUtils.toValue(false))
            .setSql("version = version + 1")
            .build();
        return sysFileStorageMapper.update(null, wrapper);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    public int markDefault(Long id) {
        LambdaUpdateWrapper<SysFileStorageDO> wrapper = UpdateConditions.lambda(SysFileStorageDO.class)
            .eq(SysFileStorageDO::getId, id)
            .eq(SysFileStorageDO::getStatus, CommonStatus.ENABLED.getCode())
            .eq(SysFileStorageDO::getIsDefault, FlagUtils.toValue(false))
            .set(SysFileStorageDO::getIsDefault, FlagUtils.toValue(true))
            .setSql("version = version + 1")
            .build();
        return sysFileStorageMapper.update(null, wrapper);
    }

    /**
     * 名称或标识关键字、驱动和状态筛选，默认存储在前
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    public RPage<SysFileStorageVO> findPage(SysFileStorageQueryDTO queryDTO) {
        String keyword = queryDTO.getKeyword();
        QueryConditions<SysFileStorageDO> conditions = QueryConditions.lambda(SysFileStorageDO.class)
            .eq(SysFileStorageDO::getProvider, StringUtils.trimToNull(queryDTO.getProvider()))
            .eq(SysFileStorageDO::getStatus, queryDTO.getStatus());
        if (StringUtils.isNotBlank(keyword)) {
            conditions.and(nested -> nested.likeAlways(SysFileStorageDO::getName, keyword)
                .or()
                .likeAlways(SysFileStorageDO::getCode, keyword));
        }
        LambdaQueryWrapper<SysFileStorageDO> wrapper = conditions
            .orderByDesc(SysFileStorageDO::getIsDefault)
            .orderByAsc(SysFileStorageDO::getCreatedAt, SysFileStorageDO::getId)
            .build();
        return findPage(queryDTO, wrapper);
    }
}
