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
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionGroupVO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionVO;
import cn.zclabs.panova.modules.log.domain.policy.LogContextPolicy;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogExceptionDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogExceptionGroupDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 异常日志存储记录转 VO
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@Mapper(config = MapStructConfiguration.class, imports = LogContextPolicy.class)
public interface LogExceptionAssembler {

    /**
     * 转列表项，不含堆栈和 context
     *
     * @param record 存储记录
     * @return {@link LogExceptionVO} 列表项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    LogExceptionVO toVO(LogExceptionDTO record);

    /**
     * 转详情
     *
     * @param record 存储记录
     * @return {@link LogExceptionDetailVO} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Mapping(target = "effectiveUserName",
        expression = "java(LogContextPolicy.textOf(record.context(), LogContextPolicy.EFFECTIVE_USER_NAME))")
    LogExceptionDetailVO toDetailVO(LogExceptionDTO record);

    /**
     * 转聚合项
     *
     * @param record 聚合存储记录
     * @return {@link LogExceptionGroupVO} 聚合项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    LogExceptionGroupVO toGroupVO(LogExceptionGroupDTO record);
}
