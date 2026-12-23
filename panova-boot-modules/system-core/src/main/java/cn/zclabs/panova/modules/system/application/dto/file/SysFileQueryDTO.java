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

package cn.zclabs.panova.modules.system.application.dto.file;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 文件管理的分页查询条件，列表和缩略图视图共用；不支持高级筛选
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Getter
@Setter
public class SysFileQueryDTO extends PageQuery {
    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = -2864305831355636724L;

    /**
     * 文件名或业务单号，忽略大小写进行包含匹配
     */
    @Schema(title = "关键词", description = "匹配文件名或业务单号")
    private String keyword;

    /**
     * 文件分类
     */
    @Schema(title = "文件分类")
    private String fileType;

    /**
     * 文件所在存储的标识
     */
    @Schema(title = "稳定存储标识")
    private String storageCode;

    /**
     * 文件来源编码，格式为 模块:类型 或 模块
     */
    @Schema(title = "文件来源", description = "使用来源选项返回的编码，例如 sales:order")
    @Pattern(regexp = "(?:[^:\\p{javaWhitespace}]+(?::[^:\\p{javaWhitespace}]+)?)?",
        message = "{file.validation.source.invalid}")
    private String businessSource;
}
