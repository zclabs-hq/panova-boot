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

import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreDeletedField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreTenantField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysLoginSessionVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysLoginSessionDO;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

/**
 * 登录会话对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysLoginSessionAssembler extends Assembler<SysLoginSession, SysLoginSessionVO, SysLoginSessionDO> {

    /**
     * 数据对象转会话结果，用户资料和当前会话标记由应用服务补充
     *
     * @param dataObject 登录会话数据对象
     * @return {@link SysLoginSessionVO} 登录会话返回对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Override
    @Mapping(target = "account", ignore = true)
    @Mapping(target = "realName", ignore = true)
    @Mapping(target = "nickname", ignore = true)
    @Mapping(target = "current", ignore = true)
    SysLoginSessionVO toVO(SysLoginSessionDO dataObject);

    /**
     * 回填会话所属用户的展示字段
     *
     * @param owner   用户信息
     * @param session 登录会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "account", source = "account")
    @Mapping(target = "realName", source = "realName")
    @Mapping(target = "nickname", source = "nickname")
    void fillOwner(SysUserVO owner, @MappingTarget SysLoginSessionVO session);

    /**
     * 领域实体 → 数据对象；审计/逻辑删除/租户字段由 {@code AuditFieldFillHandler} 在 INSERT 时按当前上下文填充，不在转换层覆盖
     *
     * @param entity 登录会话领域实体
     * @return {@link SysLoginSessionDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysLoginSessionDO toDO(SysLoginSession entity);

    /**
     * 领域实体 → 登录日志的事件主体；会话表不存账号，账号留空
     *
     * @param entity 登录会话领域实体
     * @return {@link LoginLogRecorder.Session} 登录日志的事件主体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Mapping(target = "sessionId", source = "id")
    @Mapping(target = "account", ignore = true)
    LoginLogRecorder.Session toLogSession(SysLoginSession entity);
}
