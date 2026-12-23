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

import cn.zclabs.panova.modules.system.api.dict.dto.DictItemDTO;
import cn.zclabs.panova.modules.system.controller.vo.dict.item.SysDictItemVO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 字典项转换测试，覆盖前端字典选项需要的字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
class SysDictItemAssemblerTest {

    /**
     * 字典项转换器
     */
    private final SysDictItemAssembler assembler = new SysDictItemAssemblerImpl();

    @Test
    void apiDtoCarriesDescriptionForDictOptions() {
        SysDictItemVO vo = SysDictItemVO.builder()
            .dictCode("code_segment_type")
            .value("TEXT")
            .label("固定文本")
            .description("固定不变的前缀、后缀或分隔符")
            .extra("{\"en-US\":\"Fixed text\"}")
            .sort(10)
            .build();

        DictItemDTO dto = assembler.toApiDto(vo);

        assertEquals("固定不变的前缀、后缀或分隔符", dto.getDescription());
        assertEquals("TEXT", dto.getValue());
        assertEquals("{\"en-US\":\"Fixed text\"}", dto.getExtra());
    }
}
