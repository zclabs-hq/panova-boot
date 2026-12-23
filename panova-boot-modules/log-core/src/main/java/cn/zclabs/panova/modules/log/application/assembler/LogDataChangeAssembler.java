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
import cn.zclabs.panova.modules.log.api.dto.DataChangeHistoryItemDTO;
import cn.zclabs.panova.modules.log.controller.vo.datachange.LogDataChangeVO;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChange;
import cn.zclabs.panova.modules.log.domain.model.LogFieldChange;
import cn.zclabs.panova.modules.log.domain.policy.LogContextPolicy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * 数据变更领域对象转 VO
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@Mapper(config = MapStructConfiguration.class, imports = {List.class, LogContextPolicy.class})
public interface LogDataChangeAssembler {

    /**
     * 转 VO，changes 由 Service 按列注释补 label
     *
     * @param entity 领域对象
     * @return {@link LogDataChangeVO} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Mapping(target = "changes", ignore = true)
    @Mapping(target = "effectiveUserName",
        expression = "java(LogContextPolicy.textOf(entity.context(), LogContextPolicy.EFFECTIVE_USER_NAME))")
    LogDataChangeVO toVO(LogDataChange entity);

    /**
     * 转字段变更，补充列名说明，保留原始值与脱敏标记
     *
     * @param change 字段变更
     * @param label  列名说明
     * @return {@link LogDataChangeVO.Field} 字段变更
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    LogDataChangeVO.Field toFieldVO(LogFieldChange change, String label);

    /**
     * 转单行履历项，{@code changedFields} 为空时按空列表处理
     *
     * @param change 领域对象
     * @return {@link DataChangeHistoryItemDTO} 履历项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Mapping(target = "changedFields", source = "changedFields", defaultExpression = "java(List.of())")
    DataChangeHistoryItemDTO toHistoryItem(LogDataChange change);
}
