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

package cn.zclabs.panova.modules.system.controller;

import cn.zclabs.panova.infrastructure.scaffold.AbstractController;
import cn.zclabs.panova.modules.system.application.dto.dict.SysDictCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.SysDictQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.SysDictUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysDictService;
import cn.zclabs.panova.modules.system.controller.vo.dict.SysDictVO;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 字典管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "字典管理")
@RequestMapping("/sys/dict")
public class SysDictController
    extends AbstractController<SysDictVO, SysDictQueryDTO, SysDictCreateDTO, SysDictUpdateDTO, SysDictService> {

    private final SysDictService sysDictService;

    @Override
    protected SysDictService service() {
        return sysDictService;
    }
}
