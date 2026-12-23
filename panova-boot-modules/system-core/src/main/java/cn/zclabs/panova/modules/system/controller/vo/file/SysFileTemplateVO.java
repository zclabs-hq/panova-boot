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

package cn.zclabs.panova.modules.system.controller.vo.file;

import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.FileTemplateType;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.TemplatePageDTO;
import cn.zclabs.panova.modules.system.domain.enums.FileTemplateOrigin;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 文件模板记录，包含当前语言的名称、用途和对应类型的配置
 *
 * @param id                 模板 ID
 * @param businessModule     适用的业务模块
 * @param businessType       适用的业务类型
 * @param templateType       模板类型
 * @param code               模板编码
 * @param locale             语言版本
 * @param name               模板名称，原文或 i18n 键
 * @param displayName        按当前语言翻译的名称，不是词条时同 name
 * @param description        模板用途，原文或 i18n 键
 * @param displayDescription 按当前语言翻译的用途，不是词条时同 description
 * @param fileFormat         导出格式，导入模板为空
 * @param fileId             模板文件 ID，导入模板未提供样例或单据模板采用 HTML、PDF 格式时为空
 * @param fileName           模板文件名，没有文件或文件已不可读取时为空
 * @param fileSize           模板文件字节数
 * @param source             PDF 的源格式
 * @param html               HTML 正文
 * @param page               HTML 的打印设置
 * @param customFields       自定义字段的默认值
 * @param purpose            导入用途编码
 * @param purposeName        按当前语言翻译后的导入用途名称
 * @param importScope        导入用途适用范围
 * @param allowedFormats     导入模板允许上传的格式列表
 * @param maxFiles           导入模板最多文件数，为空表示不限
 * @param maxFileMb          导入模板单文件大小上限，单位 MiB
 * @param maxRows            导入模板单次最多行数
 * @param headerRow          导入模板表头行号
 * @param columns            数据模板识别并配置的列清单
 * @param timeField          数据模板默认时间字段键
 * @param maxSpanDays        数据模板最大日期跨度天数
 * @param archiveFile        是否存档文件
 * @param sort               排序
 * @param status             状态，0 停用，1 启用
 * @param origin             记录来源
 * @param updatedByName      最后更新人
 * @param updatedAt          最后更新时间
 * @param version            版本号，修改时回传
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Schema(title = "文件模板", description = "模板记录、翻译后的名称和用途、文件或在线内容，以及三类模板的结构化配置。")
public record SysFileTemplateVO(
    Long id,
    String businessModule,
    String businessType,
    FileTemplateType templateType,
    String code,
    String locale,
    String name,
    String displayName,
    String description,
    String displayDescription,
    FileFormat fileFormat,
    Long fileId,
    String fileName,
    Long fileSize,
    FileFormat source,
    String html,
    TemplatePageDTO page,
    Map<String, Object> customFields,
    String purpose,
    String purposeName,
    ImportScope importScope,
    List<FileFormat> allowedFormats,
    Integer maxFiles,
    Integer maxFileMb,
    Integer maxRows,
    Integer headerRow,
    List<ExportDatasetColumnDTO> columns,
    String timeField,
    Integer maxSpanDays,
    boolean archiveFile,
    Integer sort,
    Integer status,
    FileTemplateOrigin origin,
    String updatedByName,
    Instant updatedAt,
    Integer version
) {
}
