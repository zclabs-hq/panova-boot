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

package cn.zclabs.panova.modules.system.infrastructure.persistence.mapper;

import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUserProfileQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUserProfileVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantUserDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 租户成员 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper
public interface SysTenantUserMapper extends BaseMapper<SysTenantUserDO> {

    /**
     * 分页查询租户成员，并从 {@code sys_user} 读取展示资料；两张表都不自动追加租户条件，
     * 因此 {@code tenantId} 必须由应用服务校验后传入，本查询再用它明确限制租户范围
     *
     * @param page     分页参数
     * @param query    过滤条件（账号 / 昵称 / 真实姓名 / 手机号 / 成员状态）
     * @param tenantId 已校验的目标租户 ID
     * @return {@link IPage} 租户用户分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    IPage<SysTenantUserProfileVO> selectUserProfilePage(IPage<SysTenantUserProfileVO> page,
                                                        @Param("query") SysTenantUserProfileQueryDTO query, @Param("tenantId") Long tenantId);

    /**
     * 所有者与租户管理员的有效成员名单
     *
     * @param tenantId 租户 ID
     * @param roleCode 管理员角色编码
     * @return {@link List} 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> selectActiveAdminUserIds(@Param("tenantId") Long tenantId, @Param("roleCode") String roleCode);
}
