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

package cn.zclabs.panova.modules.system.controller.vo.contract;

import cn.zclabs.panova.infrastructure.contract.ContractEnumRegistry;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 单个后端枚举的定义，供前端开发时生成 TS 枚举；字段名是前后端约定，不能改名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Builder
@Schema(description = "契约枚举")
public class SysContractEnumVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 4352167533528792836L;

    /**
     * 所属模块，前端按模块拆分生成文件
     */
    @Schema(description = "所属模块", example = "system")
    private final String module;

    /**
     * 枚举键，前端枚举名由它推导，打开字典时也是字典编码
     */
    @Schema(description = "枚举键", example = "menu_type")
    private final String key;

    /**
     * 是否同步到数据字典，前端只把打开的枚举收进字典编码
     */
    @Schema(description = "是否同步到数据字典", example = "true")
    private final boolean dict;

    /**
     * 后端枚举的类名，用于生成注释和反查代码
     */
    @Schema(description = "后端枚举类名", example = "MenuType")
    private final String javaName;

    /**
     * 枚举常量，按声明顺序排列
     */
    @Schema(description = "枚举常量，按声明顺序排列")
    private final List<ContractEnumRegistry.Item> items;
}
