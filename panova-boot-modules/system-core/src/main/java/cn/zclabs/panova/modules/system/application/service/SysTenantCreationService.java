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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantCreateDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * 在同一事务中创建租户、所有者成员和内置角色，绑定所有者并按套餐开通菜单
 * 系统设置继承默认值，不预先写入租户自定义设置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Service
@RequiredArgsConstructor
public class SysTenantCreationService {

    private final SysRoleMenuService sysRoleMenuService;
    private final SysRoleService sysRoleService;
    private final SysTenantMenuService sysTenantMenuService;
    private final SysTenantPlanService sysTenantPlanService;
    private final SysTenantService sysTenantService;
    private final SysTenantUserService sysTenantUserService;
    private final SysUserRoleService sysUserRoleService;
    private final SysUserService sysUserService;

    private final OperationLogRecorder operationLog;

    /**
     * 创建租户并完成初始化
     *
     * @param createDTO 创建请求
     * @return {@link Long} 新建租户ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long createWithInitialization(SysTenantCreateDTO createDTO) {
        // 1. 校验所有者用户存在且已启用，避免创建出无法登录或没有管理员的租户
        //    所有者可同时持有平台角色或已属其他租户，此处不施加平台/租户互斥限制
        SysUserVO ownerUser = Optional.ofNullable(sysUserService.getById(createDTO.getOwnerUserId()))
            .filter(user -> CommonStatus.ENABLED.matches(user.getStatus()))
            .orElseThrow(() -> BizException.i18n("system.tenant.owner.invalid"));

        // 2. 创建租户，未传编码时自动生成
        Long tenantId = sysTenantService.create(createDTO);

        // 3. 创建所有者成员关系，重复成员会报错并回滚整个事务
        sysTenantUserService.join(tenantId, ownerUser.getId());

        // 4. 创建租户独有 TENANT_ADMIN 角色
        Long tenantAdminRoleId = sysRoleService.createTenantScopedRole(
            tenantId,
            RoleCode.TENANT_ADMIN.getCode(),
            "租户管理员",
            "租户内置管理员，可维护当前租户的成员、角色和组织数据");

        // 5. 把所有者绑定到 TENANT_ADMIN
        sysUserRoleService.bindUserToTenantScopedRole(tenantId, ownerUser.getId(), tenantAdminRoleId);

        // 6. 创建租户独有 COMMON_USER 基础角色，作为普通成员加入后的默认角色
        Long tenantCommonUserRoleId = sysRoleService.createTenantScopedRole(
            tenantId,
            RoleCode.COMMON_USER.getCode(),
            "普通用户",
            "租户内置基础角色，普通成员加入后默认绑定，仅含登录与个人资料等基础能力");

        // 7. 将平台 COMMON_USER 中适用于租户的基础菜单授予租户基础角色，使新成员登录后即可使用工作区
        sysRoleMenuService.grantTenantBaseMenus(tenantId, tenantCommonUserRoleId);

        // 8. 角色准备完毕后应用套餐菜单，整个建租流程共用 SERIALIZABLE 事务
        sysTenantMenuService.initializeForNewTenant(tenantId, sysTenantPlanService.listActivationMenus(createDTO.getPlanId()));

        operationLog.create(tenantId, sysTenantService.getTenantOrThrow(tenantId).getCode())
            .record("system.operation.tenant.create");
        return tenantId;
    }
}
