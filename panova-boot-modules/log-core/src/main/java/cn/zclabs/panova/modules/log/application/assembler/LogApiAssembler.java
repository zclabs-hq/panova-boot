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
import cn.zclabs.panova.modules.log.controller.vo.api.LogApiDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.api.LogApiVO;
import cn.zclabs.panova.modules.log.domain.entity.LogApi;
import cn.zclabs.panova.modules.log.domain.policy.LogContextPolicy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 接口日志领域对象转 VO
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Mapper(config = MapStructConfiguration.class, imports = LogContextPolicy.class)
public interface LogApiAssembler {

    /**
     * 转列表项，不含正文和头
     *
     * @param entity 领域对象
     * @return {@link LogApiVO} 列表项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    LogApiVO toVO(LogApi entity);

    /**
     * 转详情
     *
     * @param entity 领域对象
     * @return {@link LogApiDetailVO} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Mapping(target = "effectiveUserName",
        expression = "java(LogContextPolicy.textOf(entity.context(), LogContextPolicy.EFFECTIVE_USER_NAME))")
    LogApiDetailVO toDetailVO(LogApi entity);
}
