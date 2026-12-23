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

package cn.zclabs.panova.modules.system.application.dto.template;

import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.exports.dto.TemplatePageDTO;
import lombok.Builder;

import java.util.Map;

/**
 * 任务提交时保存模板原件、品牌信息、语言标签和自定义字段，重试时沿用这份快照
 *
 * @param businessModule 业务模块
 * @param businessType   业务类型
 * @param code           模板编码
 * @param name           模板名称，按所选文档语言取值，用作成品文件名和任务名称
 * @param locale         文档语言编码，例如 zh-CN 或 en-US
 * @param page           HTML 的打印设置，可为空
 * @param pdfSource      PDF 的源格式，没选 PDF 时为空
 * @param versions       各格式记录的版本号，正式导出固定模板后用于核对记录，批量导出结果也会保存
 * @param sources        各格式的模板原件，PDF 使用其源格式的原件
 * @param brand          本次采用的公司名称、Logo 和页脚
 * @param custom         本次自定义字段
 * @param labels         按文档语言提前翻译好的字段标签映射
 * @param businessName   按文档语言翻译好的业务显示名称，供共享页脚使用
 * @param archiveFile    所选格式中有开启存档的记录，批量导出时为涉及的每条记录写带任务 ID 的日志
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Builder(toBuilder = true)
public record TemplateSnapshotDTO(
    String businessModule,
    String businessType,
    String code,
    String name,
    String locale,
    TemplatePageDTO page,
    FileFormat pdfSource,
    Map<FileFormat, Integer> versions,
    Map<FileFormat, byte[]> sources,
    Map<String, Object> brand,
    Map<String, Object> custom,
    Map<String, String> labels,
    String businessName,
    boolean archiveFile
) {
}
