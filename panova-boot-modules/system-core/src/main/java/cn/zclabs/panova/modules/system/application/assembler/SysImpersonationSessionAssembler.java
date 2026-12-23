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
import cn.zclabs.panova.modules.system.controller.vo.auth.SysImpersonationCurrentVO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysImpersonationSessionVO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysImpersonationTokenVO;
import cn.zclabs.panova.modules.system.domain.entity.SysImpersonationSession;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysImpersonationSessionDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.time.Instant;

/**
 * 平台代入审计对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysImpersonationSessionAssembler
    extends Assembler<SysImpersonationSession, SysImpersonationSessionVO, SysImpersonationSessionDO> {

    /**
     * 领域实体 → 数据对象；审计/逻辑删除/租户字段由 {@code AuditFieldFillHandler} 在 INSERT 时按当前上下文填充，不在转换层覆盖
     *
     * @param entity 平台代入审计领域实体
     * @return {@link SysImpersonationSessionDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysImpersonationSessionDO toDO(SysImpersonationSession entity);

    /**
     * 代入记录和新签发的令牌转发起结果
     *
     * @param session     代入记录
     * @param accessToken 代入令牌明文
     * @param tokenName   令牌请求头名称
     * @param expiredAt   令牌到期时间
     * @return {@link SysImpersonationTokenVO} 发起结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Mapping(target = "sessionId", source = "session.id")
    SysImpersonationTokenVO toTokenVO(SysImpersonationSession session, String accessToken, String tokenName,
                                      Instant expiredAt);

    /**
     * 进行中的代入转提示条信息
     *
     * @param session   代入记录
     * @param expiredAt 令牌到期时间，供倒计时使用
     * @return {@link SysImpersonationCurrentVO} 当前代入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Mapping(target = "sessionId", source = "session.id")
    SysImpersonationCurrentVO toCurrentVO(SysImpersonationSession session, Instant expiredAt);
}
