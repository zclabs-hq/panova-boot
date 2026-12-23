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

package cn.zclabs.panova.modules.log.application.assembler;

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.log.controller.vo.login.LogLoginVO;
import cn.zclabs.panova.modules.log.domain.policy.LogContextPolicy;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogLoginDTO;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.Map;

/**
 * 登录日志存储记录转 VO
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Mapper(config = MapStructConfiguration.class, imports = LogContextPolicy.class)
public interface LogLoginAssembler {

    /**
     * 转 VO
     *
     * @param record 存储记录
     * @return {@link LogLoginVO} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    default LogLoginVO toVO(LogLoginDTO record) {
        return record == null ? null : toVO(record, JsonUtils.toStringMap(record.context()));
    }

    /**
     * 共用同一份上下文提取登录展示字段
     *
     * @param record 存储记录
     * @param fields 已解析的上下文键值
     * @return {@link LogLoginVO} 登录日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @Mapping(target = "effectiveUserName",
        expression = "java(LogContextPolicy.textOf(fields, LogContextPolicy.EFFECTIVE_USER_NAME))")
    @Mapping(target = "sessionExpiredAt", expression = "java(LogContextPolicy.sessionExpiredAtOf(fields))")
    @Mapping(target = "revokeReason",
        expression = "java(LogContextPolicy.textOf(fields, LogContextPolicy.REVOKE_REASON))")
    @Mapping(target = "replacedBySessionId",
        expression = "java(LogContextPolicy.textOf(fields, LogContextPolicy.REPLACED_BY_SESSION_ID))")
    @Mapping(target = "replacedSessionClientIp",
        expression = "java(LogContextPolicy.textOf(fields, LogContextPolicy.REPLACED_SESSION_CLIENT_IP))")
    @Mapping(target = "replacedSessionCreatedAt",
        expression = "java(LogContextPolicy.instantOf(fields, LogContextPolicy.REPLACED_SESSION_CREATED_AT))")
    @Mapping(target = "revokedSessionCount",
        expression = "java(LogContextPolicy.integerOf(fields, LogContextPolicy.REVOKED_SESSION_COUNT))")
    @Mapping(target = "impersonationExpiredAt",
        expression = "java(LogContextPolicy.instantOf(fields, LogContextPolicy.IMPERSONATION_EXPIRED_AT))")
    @Mapping(target = "impersonationEndStatus",
        expression = "java(LogContextPolicy.integerOf(fields, LogContextPolicy.END_STATUS))")
    LogLoginVO toVO(LogLoginDTO record, @Context Map<String, String> fields);
}
