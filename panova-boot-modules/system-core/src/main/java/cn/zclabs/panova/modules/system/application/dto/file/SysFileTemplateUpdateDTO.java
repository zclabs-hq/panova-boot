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

import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.TemplatePageDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Builder;

import java.util.List;
import java.util.Map;

/**
 * 修改模板时保留原业务、类型、编码、语言和格式，替换文件时绑定新文件并逻辑删除旧文件
 *
 * @param name           模板名称，原文或 i18n 键
 * @param description    模板用途，原文或 i18n 键，可为空
 * @param locale         模板语言，保存后不可修改
 * @param fileId         模板文件 ID，替换时为模板上传接口返回的新文件 ID
 * @param archiveFile    存档文件，0 关闭，1 开启
 * @param sort           排序
 * @param status         状态，0 停用，1 启用
 * @param source         PDF 的源格式
 * @param html           HTML 正文
 * @param page           HTML 的打印设置
 * @param customFields   自定义字段的默认值
 * @param purpose        导入用途编码
 * @param allowedFormats 导入模板允许上传的格式列表
 * @param maxFiles       导入模板最多文件数，为空表示不限
 * @param maxFileMb      导入模板单文件大小上限，单位 MiB
 * @param maxRows        导入模板单次最多行数
 * @param headerRow      导入模板的表头行号，从 1 开始
 * @param columns        数据模板列清单
 * @param timeField      数据模板默认时间字段键
 * @param maxSpanDays    数据模板允许的最长时间跨度（天），为空表示不限
 * @param version        模板版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Builder(toBuilder = true)
@Schema(title = "修改文件模板请求", description = "名称、用途、文件或在线内容、存档、排序、状态、类型配置及版本号。")
public record SysFileTemplateUpdateDTO(
    @NotBlank(message = "{file.template.validation.name.required}")
    @Size(max = 128, message = "{file.template.validation.name.size}")
    @Schema(title = "模板名称", description = "原文或 i18n 键。") String name,
    @Size(max = 255, message = "{file.template.validation.description.size}")
    @Schema(title = "模板用途", description = "原文或 i18n 键。") String description,
    @Size(max = 16) @Schema(title = "语言版本") String locale,
    @Positive @Schema(title = "模板文件 ID") Long fileId,
    @NotNull @Min(0) @Max(1) @Schema(title = "存档文件", description = "0 关闭，1 开启。") Integer archiveFile,
    @NotNull @Min(0) @Max(9999) @Schema(title = "排序") Integer sort,
    @NotNull @Min(0) @Max(1) @Schema(title = "状态", description = "0 停用，1 启用。") Integer status,
    @Schema(title = "PDF 源格式") FileFormat source,
    @Schema(title = "HTML 正文") String html,
    @Valid @Schema(title = "打印设置") TemplatePageDTO page,
    @Schema(title = "自定义字段默认值") Map<String, Object> customFields,
    @Size(max = 64) @Schema(title = "导入用途编码", example = "order.create") String purpose,
    @Schema(title = "允许上传格式") List<FileFormat> allowedFormats,
    @Min(1) @Schema(title = "最多文件数") Integer maxFiles,
    @Min(1) @Max(50) @Schema(title = "单文件大小上限") Integer maxFileMb,
    @Min(1) @Schema(title = "单次最多行数") Integer maxRows,
    @Min(1) @Max(20) @Schema(title = "表头行号", example = "1") Integer headerRow,
    @Valid @Schema(title = "数据模板列配置") List<ExportDatasetColumnDTO> columns,
    @Size(max = 64) @Schema(title = "默认时间字段") String timeField,
    @Min(1) @Schema(title = "最大日期跨度天数") Integer maxSpanDays,
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号") Integer version
) {
}
