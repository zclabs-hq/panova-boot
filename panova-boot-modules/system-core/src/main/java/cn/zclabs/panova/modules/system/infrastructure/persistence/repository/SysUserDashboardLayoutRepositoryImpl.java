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
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDashboardLayoutRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDashboardLayoutDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserDashboardLayoutMapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * 用户个人工作台布局仓储实现
 * <p>
 * 首次保存写入新行，已有布局按版本号条件更新，重置时按版本号清空布局内容，重置时置空 {@code layout_config} 保留行
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Repository
@RequiredArgsConstructor
public class SysUserDashboardLayoutRepositoryImpl implements SysUserDashboardLayoutRepository {

    private final SysUserDashboardLayoutMapper sysUserDashboardLayoutMapper;

    @Override
    public StoredLayout findLayout(Long userId, WorkspaceType workspaceType, Long tenantId) {
        SysUserDashboardLayoutDO dataObject = sysUserDashboardLayoutMapper.selectByScope(
            userId, workspaceType.getCode(), tenantId);
        return dataObject == null ? null : new StoredLayout(dataObject.getLayoutConfig(), dataObject.getVersion());
    }

    @Override
    public void insertLayout(Long userId, WorkspaceType workspaceType, Long tenantId, String layoutJson) {
        SysUserDashboardLayoutDO dataObject = scope(userId, workspaceType.getCode(), tenantId);
        dataObject.setId(IdWorker.getId());
        dataObject.setLayoutConfig(layoutJson);
        dataObject.setCreatedBy(dataObject.getUpdatedBy());
        dataObject.setCreatedByName(dataObject.getUpdatedByName());
        sysUserDashboardLayoutMapper.insertLayout(dataObject);
    }

    @Override
    public boolean updateLayout(Long userId, WorkspaceType workspaceType, Long tenantId, String layoutJson,
                                Integer expectedVersion) {
        SysUserDashboardLayoutDO dataObject = scope(userId, workspaceType.getCode(), tenantId);
        dataObject.setLayoutConfig(layoutJson);
        return sysUserDashboardLayoutMapper.updateLayoutByVersion(dataObject, expectedVersion) > 0;
    }

    @Override
    public boolean resetLayout(Long userId, WorkspaceType workspaceType, Long tenantId, Integer expectedVersion) {
        return sysUserDashboardLayoutMapper.updateLayoutToNull(
            scope(userId, workspaceType.getCode(), tenantId), expectedVersion) > 0;
    }

    /**
     * 组装布局的归属范围与当前操作人；自定义 SQL 不经过审计字段自动填充，操作人在这里按同一规则补上
     *
     * @param userId        用户 ID
     * @param workspaceType 工作区类型编码
     * @param tenantId      租户 ID，平台后台为空
     * @return {@link SysUserDashboardLayoutDO} 只含归属范围与修改人的数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static SysUserDashboardLayoutDO scope(Long userId, Integer workspaceType, Long tenantId) {
        UserContext operator = UserContextHolder.get();
        SysUserDashboardLayoutDO dataObject = new SysUserDashboardLayoutDO();
        dataObject.setUserId(userId);
        dataObject.setWorkspaceType(workspaceType);
        dataObject.setTenantId(tenantId);
        dataObject.setUpdatedBy(operator.userId());
        dataObject.setUpdatedByName(operator.realName());
        return dataObject;
    }
}
