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

import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationVO;
import cn.zclabs.panova.modules.log.domain.entity.LogOperation;
import cn.zclabs.panova.modules.log.domain.policy.LogContextPolicy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 操作日志领域对象转 VO
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Mapper(config = MapStructConfiguration.class, imports = {LogOperationHistoryAssembler.class, LogContextPolicy.class})
public interface LogOperationAssembler {

    /**
     * 转列表项，保留操作类型，不含上下文和附加摘要
     *
     * @param entity 领域对象
     * @return {@link LogOperationVO} 列表项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    LogOperationVO toVO(LogOperation entity);

    /**
     * 转详情
     *
     * @param entity 领域对象
     * @return {@link LogOperationDetailVO} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "extra", expression = "java(LogOperationHistoryAssembler.extraMap(entity.extra()))")
    @Mapping(target = "effectiveUserName",
        expression = "java(LogContextPolicy.textOf(entity.context(), LogContextPolicy.EFFECTIVE_USER_NAME))")
    LogOperationDetailVO toDetailVO(LogOperation entity);
}
