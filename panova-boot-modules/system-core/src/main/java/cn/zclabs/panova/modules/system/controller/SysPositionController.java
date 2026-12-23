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
import cn.zclabs.panova.modules.system.application.dto.position.SysPositionCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.position.SysPositionQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.position.SysPositionUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysPositionService;
import cn.zclabs.panova.modules.system.controller.vo.position.SysPositionVO;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 岗位管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@RestController
@Tag(name = "岗位管理")
@RequestMapping("/sys/position")
@RequiredArgsConstructor
public class SysPositionController
    extends AbstractController<SysPositionVO, SysPositionQueryDTO, SysPositionCreateDTO, SysPositionUpdateDTO, SysPositionService> {

    private final SysPositionService sysPositionService;

    @Override
    protected SysPositionService service() {
        return sysPositionService;
    }
}
