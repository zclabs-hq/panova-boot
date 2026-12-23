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

import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeSequenceSetDTO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeSequenceVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeSequence;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 编码计数转换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysCodeSequenceAssembler {

    /**
     * 计数行转视图
     *
     * @param sequence 计数行
     * @param nextCode 下一个编号，规则不可用或还原失败时为空
     * @return {@link SysCodeSequenceVO} 计数视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    SysCodeSequenceVO toVO(SysCodeSequence sequence, String nextCode);

    /**
     * 手工设置的一条流水值转计数实体，更新时间由写库时填写
     *
     * @param item 计数键及流水值
     * @return {@link SysCodeSequence} 计数实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Mapping(target = "updatedAt", ignore = true)
    SysCodeSequence toEntity(SysCodeSequenceSetDTO.Item item);
}
