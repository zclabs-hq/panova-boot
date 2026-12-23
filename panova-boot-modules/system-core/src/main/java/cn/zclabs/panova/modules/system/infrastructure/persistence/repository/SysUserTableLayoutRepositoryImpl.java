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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.modules.system.domain.repository.SysUserTableLayoutRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserTableLayoutDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserTableLayoutMapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * 用户表格列布局仓储实现
 * <p>
 * 首次建行与按版本更新、重置均走自定义 SQL，在此显式补齐作用域与操作人审计字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-28
 */
@Repository
@RequiredArgsConstructor
public class SysUserTableLayoutRepositoryImpl implements SysUserTableLayoutRepository {

    private final SysUserTableLayoutMapper sysUserTableLayoutMapper;

    @Override
    public StoredTableLayout findByScope(Long userId, Long tenantId, String tableKey) {
        SysUserTableLayoutDO record = sysUserTableLayoutMapper.selectByScope(userId, tenantId, tableKey);
        return record == null ? null : new StoredTableLayout(record.getLayout(), record.getVersion());
    }

    @Override
    public void insertLayout(Long userId, Long tenantId, String tableKey, String layoutJson) {
        SysUserTableLayoutDO layout = scope(userId, tenantId, tableKey);
        layout.setId(IdWorker.getId());
        layout.setLayout(layoutJson);
        layout.setCreatedBy(layout.getUpdatedBy());
        layout.setCreatedByName(layout.getUpdatedByName());
        sysUserTableLayoutMapper.insertLayout(layout);
    }

    @Override
    public boolean updateLayout(Long userId, Long tenantId, String tableKey, String layoutJson, Integer expectedVersion) {
        SysUserTableLayoutDO layout = scope(userId, tenantId, tableKey);
        layout.setLayout(layoutJson);
        return sysUserTableLayoutMapper.updateLayoutByVersion(layout, expectedVersion) == 1;
    }

    @Override
    public boolean resetLayout(Long userId, Long tenantId, String tableKey, Integer expectedVersion) {
        return sysUserTableLayoutMapper.updateLayoutToNullByVersion(
            scope(userId, tenantId, tableKey), expectedVersion) == 1;
    }

    /**
     * 组装布局所属用户、工作区作用域、表格标识与当前操作人
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @param tableKey 表格标识
     * @return {@link SysUserTableLayoutDO} 只含作用域与修改人的数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static SysUserTableLayoutDO scope(Long userId, Long tenantId, String tableKey) {
        UserContext operator = UserContextHolder.get();
        SysUserTableLayoutDO layout = new SysUserTableLayoutDO();
        layout.setUserId(userId);
        layout.setTenantId(tenantId);
        layout.setTableKey(tableKey);
        layout.setUpdatedBy(operator.userId());
        layout.setUpdatedByName(operator.realName());
        return layout;
    }
}
