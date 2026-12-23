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
import cn.zclabs.panova.modules.system.api.enums.FileTemplateType;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.TemplatePageDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.WatermarkDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Builder;

import java.util.List;
import java.util.Map;

/**
 * 新建文件模板或预览模板内容，单据模板和数据模板按编码、语言和格式分别保存
 *
 * @param businessModule 适用的业务模块
 * @param businessType   适用的业务类型
 * @param templateType   模板类型
 * @param code           模板编码，创建后不可修改
 * @param locale         语言版本，单据模板与数据模板必填，导入模板固定 zh-CN
 * @param name           模板名称，原文或 i18n 键
 * @param description    模板用途，原文或 i18n 键，可为空
 * @param fileFormat     导出格式，导入模板为空
 * @param fileId         模板上传接口返回的文件 ID
 * @param archiveFile    存档文件，0 关闭，1 开启，缺省 0
 * @param sort           排序，缺省 0
 * @param status         状态，0 停用，1 启用，缺省 1
 * @param source         PDF 的源格式
 * @param html           HTML 正文源码
 * @param page           HTML 的打印设置
 * @param customFields   自定义字段的默认值
 * @param purpose        导入用途编码，导入模板必填
 * @param allowedFormats 导入模板允许上传的格式列表
 * @param maxFiles       导入模板最多文件数，为空表示不限
 * @param maxFileMb      导入模板单文件大小上限，单位 MiB
 * @param maxRows        导入模板单次最多行数
 * @param headerRow      导入模板的表头行号，从 1 开始
 * @param columns        数据模板识别并配置的列清单
 * @param timeField      数据模板默认时间字段键
 * @param maxSpanDays    数据模板允许的最长时间跨度（天），为空表示不限
 * @param watermark      预览单据 PDF 时可选的水印参数
 * @param id             模板 ID，编辑中预览时传入，新建时不传
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Builder(toBuilder = true)
@Schema(title = "新建文件模板请求", description = "业务、模板类型、编码、语言、名称、格式、文件或在线内容及类型配置。")
public record SysFileTemplateCreateDTO(
    @NotBlank(message = "{file.template.validation.business.required}") @Size(max = 32)
    @Schema(title = "业务模块", example = "sales") String businessModule,
    @NotBlank(message = "{file.template.validation.business.required}") @Size(max = 64)
    @Schema(title = "业务类型", example = "order") String businessType,
    @NotNull(message = "{file.template.validation.type.required}")
    @Schema(title = "模板类型") FileTemplateType templateType,
    @NotBlank(message = "{file.template.validation.code.required}")
    @Pattern(regexp = CODE_PATTERN, message = "{file.template.validation.code.pattern}")
    @Schema(title = "模板编码", description = "同一业务、同一模板类型内标识一个模板，创建后不能修改。", example = "invoice") String code,
    @Size(max = 16) @Schema(title = "语言版本", example = "zh-CN") String locale,
    @NotBlank(message = "{file.template.validation.name.required}")
    @Size(max = 128, message = "{file.template.validation.name.size}")
    @Schema(title = "模板名称", description = "原文或 i18n 键。", example = "发票") String name,
    @Size(max = 255, message = "{file.template.validation.description.size}")
    @Schema(title = "模板用途", description = "原文或 i18n 键。") String description,
    @Schema(title = "格式", description = "单据与数据模板必填，导入模板不传。") FileFormat fileFormat,
    @Positive @Schema(title = "模板文件 ID", description = "模板上传接口返回的文件 ID。") Long fileId,
    @Min(0) @Max(1) @Schema(title = "存档文件", description = "0 关闭，1 开启。", example = "0") Integer archiveFile,
    @Min(0) @Max(9999) @Schema(title = "排序", example = "0") Integer sort,
    @Min(0) @Max(1) @Schema(title = "状态", description = "0 停用，1 启用。", example = "1") Integer status,
    @Schema(title = "PDF 源格式", description = "用于生成 PDF 的 HTML、XLSX 或 DOCX 模板，编码和语言须与 PDF 模板一致。") FileFormat source,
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
    @Valid @Schema(title = "预览水印参数") WatermarkDTO watermark,
    @Positive @Schema(title = "模板 ID", description = "编辑中预览时传入，新建时不传。") Long id
) {

    /**
     * 模板编码格式：小写字母或数字开头，可含点、下划线和连字符
     */
    public static final String CODE_PATTERN = "[a-z0-9][a-z0-9_.-]{0,63}";
}
