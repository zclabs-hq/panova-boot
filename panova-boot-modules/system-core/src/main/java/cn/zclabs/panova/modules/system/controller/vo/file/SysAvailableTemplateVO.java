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
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeFieldDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;

/**
 * 业务页面可选的模板，每个导入模板对应一种用途和一套规则，单据和数据模板按编码列出各语言版本
 *
 * @param id             导入模板 ID，导出类模板为空
 * @param templateType   模板类型
 * @param code           模板编码
 * @param name           按当前语言优先匹配或翻译后的名称
 * @param description    按当前语言优先匹配或翻译后的说明
 * @param purpose        导入用途编码，导出类模板为空
 * @param purposeName    导入用途显示名称
 * @param scope          导入范围，导出类模板为空
 * @param allowedFormats 导入模板允许上传的格式列表
 * @param maxFiles       导入模板单次最多上传文件数，为空表示不限
 * @param maxFileMb      导入模板单文件大小上限，单位 MiB
 * @param maxRows        导入模板单次最多行数
 * @param headerRow      导入模板的表头行号，从 1 开始
 * @param hasSampleFile  导入模板是否上传了样例文件
 * @param archiveFile    是否启用文件存档
 * @param sort           排序
 * @param customFields   单据模板声明的自定义字段键列表
 * @param timeFields     数据模板所属业务支持的时间筛选字段
 * @param fileName       导入模板样例文件名
 * @param fileSize       导入模板样例文件字节数
 * @param variants       单据与数据模板按语言聚合的版本列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Builder
@Schema(title = "可用模板")
public record SysAvailableTemplateVO(
    @Schema(title = "导入模板 ID") Long id,
    @Schema(title = "模板类型") FileTemplateType templateType,
    @Schema(title = "模板编码") String code,
    @Schema(title = "名称") String name,
    @Schema(title = "说明") String description,
    @Schema(title = "导入用途编码") String purpose,
    @Schema(title = "导入用途名称") String purposeName,
    @Schema(title = "导入范围") ImportScope scope,
    @Schema(title = "允许上传格式") List<FileFormat> allowedFormats,
    @Schema(title = "最多文件数") Integer maxFiles,
    @Schema(title = "单文件大小上限") Integer maxFileMb,
    @Schema(title = "单次最多行数") Integer maxRows,
    @Schema(title = "表头行号") Integer headerRow,
    @Schema(title = "是否有样例文件") Boolean hasSampleFile,
    @Schema(title = "存档文件") Boolean archiveFile,
    @Schema(title = "排序") Integer sort,
    @Schema(title = "自定义字段") List<String> customFields,
    @Schema(title = "可选时间字段") List<ExportTimeFieldDTO> timeFields,
    @Schema(title = "文件名") String fileName,
    @Schema(title = "文件大小") Long fileSize,
    @Schema(title = "多语言版本") List<SysAvailableVariantVO> variants
) {
}
