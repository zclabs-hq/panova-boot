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

package cn.zclabs.panova.modules.system.application.dto.exports;

import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import lombok.Builder;

import java.time.Instant;
import java.util.List;

/**
 * 提交数据导出任务时保存模板列、筛选条件和 XLSX 原件，重试时沿用同一份快照
 *
 * @param templateId      数据模板 ID
 * @param templateCode    模板编码，未指定名称时用作文件名
 * @param templateName    模板名称，用作成品文件名及任务名称
 * @param businessModule  业务模块编码
 * @param businessType    业务类型编码
 * @param fileFormat      模板声明格式（XLSX 或 CSV）
 * @param formats         任务列表中显示的文件格式
 * @param locale          目标文档语言编码
 * @param timeZone        发起人时区
 * @param timeField       时间过滤字段键，可为空
 * @param timeRange       换算后的半开时间区间 {@code [开始, 结束)}，可为空
 * @param filter          应用的高级筛选条件组，可为空
 * @param templateColumns 提交任务时保存的全部模板列定义
 * @param columns         通过校验的列键，按用户指定的顺序排列
 * @param xlsxTemplate    XLSX 数据模板的原始字节，CSV 模板为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder(toBuilder = true)
public record ExportDataTaskPayloadDTO(
    Long templateId,
    String templateCode,
    String templateName,
    String businessModule,
    String businessType,
    FileFormat fileFormat,
    List<FileFormat> formats,
    String locale,
    String timeZone,
    String timeField,
    List<Instant> timeRange,
    FilterExpression.Group filter,
    List<ExportDatasetColumnDTO> templateColumns,
    List<String> columns,
    byte[] xlsxTemplate
) {
}
