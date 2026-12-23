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

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.infrastructure.scaffold.AbstractController;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.dict.dto.DictItemDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysDictItemService;
import cn.zclabs.panova.modules.system.controller.vo.dict.item.SysDictItemVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 字典项管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "字典项管理")
@RequestMapping("/sys/dict/item")
public class SysDictItemController
    extends AbstractController<SysDictItemVO, SysDictItemQueryDTO, SysDictItemCreateDTO, SysDictItemUpdateDTO, SysDictItemService> {

    private final SysDictItemService sysDictItemService;

    private final SysDictApi sysDictApi;

    @Override
    protected SysDictItemService service() {
        return sysDictItemService;
    }

    /**
     * 按字典编码查询启用字典项
     *
     * @param dictCode 字典编码
     * @return {@link R} 字典项列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @GetMapping("/code")
    @SaCheckPermission("sys:dict:item:list")
    @Operation(summary = "查询字典可用选项", description = "返回指定字典编码下全部启用的字典项")
    public R<List<DictItemDTO>> listByCode(@RequestParam @NotBlank String dictCode) {
        return R.ok(sysDictApi.listByCode(dictCode));
    }

    /**
     * 查询所有启用的字典选项，按 dictCode 分组后一次返回给前端
     *
     * @return {@link R} key=dictCode，value=字典项列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @GetMapping("/options")
    @SaCheckLogin
    @ApiLog(ApiLogMode.NO_BODY)
    @Operation(summary = "查询全部字典选项", description = "按字典编码分组返回全部启用字典及其可用选项")
    public R<Map<String, List<DictItemDTO>>> listOptions() {
        return R.ok(sysDictApi.listAll());
    }
}
