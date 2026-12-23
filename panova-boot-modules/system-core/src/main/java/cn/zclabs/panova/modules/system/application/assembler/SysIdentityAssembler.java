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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreDeletedField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreTenantField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.infrastructure.security.token.OAuthBindTokenManager;
import cn.zclabs.panova.modules.system.controller.vo.identity.SysIdentityVO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysIdentityDO;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthUserProfileDTO;
import org.mapstruct.Mapper;

/**
 * 登录身份对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysIdentityAssembler extends Assembler<SysIdentity, SysIdentityVO, SysIdentityDO> {

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysIdentityDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysIdentityDO toDO(SysIdentity entity);

    /**
     * 扫码换到的平台账号 → 待绑定的平台账号，供签发待绑定令牌
     *
     * @param profile  扫码换到的平台账号
     * @param provider 插件标识
     * @return {@link OAuthBindTokenManager.PendingBinding} 待绑定的平台账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    OAuthBindTokenManager.PendingBinding toPendingBinding(OAuthUserProfileDTO profile, String provider);
}
