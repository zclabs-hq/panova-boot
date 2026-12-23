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
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.api.enums.TenantStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantAssembler;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.model.TenantDailyGrowth;
import cn.zclabs.panova.modules.system.domain.model.TenantDashboardSummary;
import cn.zclabs.panova.modules.system.domain.model.TenantPlanDistribution;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTenantMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 租户仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Repository
@RequiredArgsConstructor
public class SysTenantRepositoryImpl
    extends AbstractRepositoryImpl<SysTenant, SysTenantVO, SysTenantQueryDTO, SysTenantDO, SysTenantMapper>
    implements SysTenantRepository {

    private final SysTenantMapper sysTenantMapper;

    private final SysTenantAssembler sysTenantAssembler;

    @Override
    protected SysTenantMapper mapper() {
        return sysTenantMapper;
    }

    @Override
    protected SysTenantAssembler assembler() {
        return sysTenantAssembler;
    }

    @Override
    public Map<Long, String> findUsableNameMapByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return Map.of();
        }
        return sysTenantMapper.selectUsableNames(List.copyOf(ids), LocalDate.now(SysTenant.EXPIRATION_ZONE)).stream()
            .collect(Collectors.toMap(SysTenantDO::getId, SysTenantDO::getName));
    }

    @Override
    public boolean existsByCode(String code, Long excludeId) {
        if (StringUtils.isBlank(code)) {
            return false;
        }
        return sysTenantMapper.selectCodeExists(code, excludeId);
    }

    @Override
    public boolean existsByName(String name, Long excludeId) {
        if (StringUtils.isBlank(name)) {
            return false;
        }
        LambdaQueryWrapper<SysTenantDO> wrapper = QueryConditions.lambda(SysTenantDO.class)
            .eqAlways(SysTenantDO::getName, name)
            .neIf(SysTenantDO::getId, excludeId, excludeId != null)
            .build();
        return sysTenantMapper.exists(wrapper);
    }

    @Override
    public boolean existsByFullName(String fullName, Long excludeId) {
        if (StringUtils.isBlank(fullName)) {
            return false;
        }
        LambdaQueryWrapper<SysTenantDO> wrapper = QueryConditions.lambda(SysTenantDO.class)
            .eqAlways(SysTenantDO::getFullName, fullName)
            .neIf(SysTenantDO::getId, excludeId, excludeId != null)
            .build();
        return sysTenantMapper.exists(wrapper);
    }

    @Override
    public int updateStatus(Long id, Integer status, Integer version) {
        if (id == null || status == null || version == null) {
            return 0;
        }
        // 更新条件须匹配读取时的版本号，写入状态时同时递增版本号，避免覆盖并发修改
        LambdaUpdateWrapper<SysTenantDO> wrapper = UpdateConditions.lambda(SysTenantDO.class)
            .eq(SysTenantDO::getId, id)
            .eq(SysTenantDO::getVersion, version)
            .set(SysTenantDO::getStatus, status)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysTenantMapper.update(null, wrapper);
    }

    @Override
    public int updateStatusIfSource(Long id, Integer expectedStatus, Integer targetStatus) {
        if (id == null || expectedStatus == null || targetStatus == null) {
            return 0;
        }
        LambdaUpdateWrapper<SysTenantDO> wrapper = UpdateConditions.lambda(SysTenantDO.class)
            .eq(SysTenantDO::getId, id)
            .eq(SysTenantDO::getStatus, expectedStatus)
            .set(SysTenantDO::getStatus, targetStatus)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysTenantMapper.update(null, wrapper);
    }

    @Override
    public boolean incrementVersion(Long id, Integer expectedVersion) {
        if (id == null || expectedVersion == null) {
            return false;
        }
        LambdaUpdateWrapper<SysTenantDO> wrapper = UpdateConditions.lambda(SysTenantDO.class)
            .eq(SysTenantDO::getId, id)
            .eq(SysTenantDO::getVersion, expectedVersion)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysTenantMapper.update(null, wrapper) == 1;
    }

    @Override
    public int disableIfExpired(Long id, LocalDate today) {
        return sysTenantMapper.updateExpiredStatus(id, today);
    }

    @Override
    public boolean existsByFileStorageCode(String fileStorageCode) {
        if (StringUtils.isBlank(fileStorageCode)) {
            return false;
        }
        return sysTenantMapper.exists(QueryConditions.lambda(SysTenantDO.class)
            .eqAlways(SysTenantDO::getFileStorageCode, fileStorageCode)
            .build());
    }

    @Override
    public List<SysTenant> findExpiredActive(LocalDate today) {
        return sysTenantAssembler.toEntityList(sysTenantMapper.selectExpiredActive(today));
    }

    @Override
    public RPage<SysTenantVO> findPage(SysTenantQueryDTO queryDTO) {
        // 1. 状态条件始终独立生效，名称与编码按下面的 OR 分组匹配
        String name = queryDTO.getName();
        String code = queryDTO.getCode();
        boolean hasName = StringUtils.isNotBlank(name);
        boolean hasCode = StringUtils.isNotBlank(code);
        QueryConditions<SysTenantDO> conditions = QueryConditions.lambda(SysTenantDO.class)
            .eq(SysTenantDO::getStatus, queryDTO.getStatus());

        // 2. 同一关键字同时匹配 name 和 code，命中任一字段即可
        // 若逐条添加 LIKE 会按 AND 组合，要求名称和编码同时包含关键字，因此显式使用 OR 分组
        if (hasName || hasCode) {
            conditions.and(nested -> {
                if (hasName) {
                    nested.likeAlways(SysTenantDO::getName, name)
                        .or()
                        .likeAlways(SysTenantDO::getFullName, name);
                }
                if (hasCode) {
                    if (hasName) {
                        nested.or();
                    }
                    nested.likeAlways(SysTenantDO::getCode, code);
                }
            });
        }

        // 3. 按 created_at 倒序排列，与索引 idx_sys_tenant_created_at 的顺序一致
        var page = sysTenantMapper.selectPageWithPlan(PageSupport.toPage(queryDTO),
            conditions.orderByDesc(SysTenantDO::getCreatedAt).build());
        return PageSupport.toResult(page).map(sysTenantAssembler::toVO);
    }

    @Override
    public List<Long> findUsableIds() {
        return sysTenantMapper.selectUsableIds(LocalDate.now(SysTenant.EXPIRATION_ZONE));
    }

    @Override
    public SysTenant findById(Long id) {
        return findEntityWithPlan(QueryConditions.lambda(SysTenantDO.class).eqAlways(SysTenantDO::getId, id).build())
            .stream().findFirst().orElse(null);
    }

    @Override
    public SysTenantVO findVOById(Long id) {
        return sysTenantMapper.selectWithPlan(QueryConditions.lambda(SysTenantDO.class)
            .eqAlways(SysTenantDO::getId, id).build()).stream().findFirst().map(sysTenantAssembler::toVO).orElse(null);
    }

    @Override
    public List<SysTenant> findByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return List.of();
        }
        return findEntityWithPlan(QueryConditions.lambda(SysTenantDO.class).inAlways(SysTenantDO::getId, ids).build());
    }

    @Override
    public List<SysTenant> findExpiringOn(List<LocalDate> dates) {
        if (dates.isEmpty()) {
            return List.of();
        }
        return findEntityWithPlan(QueryConditions.lambda(SysTenantDO.class)
            .eqAlways(SysTenantDO::getStatus, TenantStatus.ACTIVE.getCode())
            .inAlways(SysTenantDO::getExpiredDate, dates).build());
    }

    @Override
    public TenantDashboardSummary findDashboardSummary(LocalDate today, LocalDate expiringUntil) {
        return Objects.requireNonNullElseGet(
            sysTenantMapper.selectDashboardSummary(today, expiringUntil),
            TenantDashboardSummary::empty);
    }

    @Override
    public List<TenantDailyGrowth> findDailyGrowth(Instant since, String zoneId) {
        List<TenantDailyGrowth> rows = sysTenantMapper.selectDailyGrowth(since, zoneId);
        return Objects.requireNonNullElse(rows, List.of());
    }

    @Override
    public List<TenantPlanDistribution> findPlanDistributions() {
        List<TenantPlanDistribution> rows = sysTenantMapper.selectPlanDistributions();
        return Objects.requireNonNullElse(rows, List.of());
    }

    /**
     * 按条件查询租户，一次带出套餐的宽限天数和配额
     *
     * @param wrapper 查询条件
     * @return {@link List} 租户实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private List<SysTenant> findEntityWithPlan(LambdaQueryWrapper<SysTenantDO> wrapper) {
        return sysTenantAssembler.toEntityList(sysTenantMapper.selectWithPlan(wrapper));
    }
}
