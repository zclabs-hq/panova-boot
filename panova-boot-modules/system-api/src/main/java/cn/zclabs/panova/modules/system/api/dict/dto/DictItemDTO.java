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

package cn.zclabs.panova.modules.system.api.dict.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 供其他模块使用的字典项数据，只保留查询字典所需字段，不含数据库内部字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@Schema(title = "字典项")
public class DictItemDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -7979671019797332060L;

    /**
     * 所属字典编码
     */
    @Schema(title = "字典编码")
    private String dictCode;

    /**
     * 展示文本
     */
    @Schema(title = "展示文本")
    private String label;

    /**
     * 字典值（统一字符串存储）
     */
    @Schema(title = "字典值")
    private String value;

    /**
     * 字典项说明，例如页面上解释每个取值的含义
     */
    @Schema(title = "字典项说明")
    private String description;

    /**
     * 前端展示用的扩展 JSON，可包含 {@code en-US}（英文名称）、{@code description-en-US}（英文说明）、
     * {@code color}（颜色）、{@code icon}（图标）
     */
    @Schema(title = "扩展 JSON")
    private String extra;

    /**
     * 排序值
     */
    @Schema(title = "排序值")
    private Integer sort;
}
