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

import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.infrastructure.contract.ContractEnumRegistry;
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.modules.system.controller.vo.contract.SysContractEnumVO;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 提供后端枚举定义，前端开发服务器启动或刷新页面时读取，生成取值与后端一致的 TS 枚举
 * <p>
 * 只在 panova.contract-enum.enabled 为 true 时注册，默认关闭，本地环境打开；
 * 内容只来自代码中的枚举，不读数据表，免登录访问
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@RequiredArgsConstructor
@RestController
@Tag(name = "枚举契约")
@RequestMapping("/sys/contract-enum")
@ConditionalOnProperty(prefix = "panova.contract-enum", name = "enabled", havingValue = "true")
public class SysContractEnumController {

    private final CapabilityRegistry capabilityRegistry;

    /**
     * 返回全部前后端共享枚举的定义，按枚举键排序，内容不含时间戳，代码不变时结果不变
     *
     * @return {@link R} 枚举定义列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @GetMapping
    @ApiLog(ApiLogMode.FAILURE_ONLY)
    @Operation(summary = "查询枚举契约", description = "返回标注 @ContractEnum 的后端枚举，供前端生成枚举代码，仅开发环境开启")
    public R<List<SysContractEnumVO>> list() {
        return R.ok(ContractEnumRegistry.all().stream()
            .filter(capabilityRegistry::providesEnum)
            .map(definition -> SysContractEnumVO.builder()
                .module(definition.module())
                .key(definition.key())
                .dict(definition.dict())
                .javaName(definition.enumType().getSimpleName())
                .items(definition.items())
                .build())
            .toList());
    }
}
