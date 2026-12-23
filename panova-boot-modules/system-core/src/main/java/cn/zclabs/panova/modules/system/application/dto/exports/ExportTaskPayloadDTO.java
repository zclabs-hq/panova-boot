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

import cn.zclabs.panova.modules.system.api.enums.ExportOutputMode;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.exports.dto.WatermarkDTO;
import cn.zclabs.panova.modules.system.application.dto.template.TemplateSnapshotDTO;
import lombok.Builder;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 提交单据导出任务时保存模板原件、语言、分包限制和 PDF 合并页数上限，重试时沿用
 *
 * @param template           提交时固定的模板快照
 * @param recordIds          要导出的记录 ID，勾选导出时随请求提交，按条件导出时在任务首次执行时保存
 * @param query              按条件导出时，首次执行任务所用的筛选条件和排序方式
 * @param formats            要生成的格式
 * @param outputMode         输出方式：逐张打包或合并为一份 PDF
 * @param watermark          PDF 水印配置，可为空
 * @param passwordCipher     加密保存的 PDF 打开密码，可为空
 * @param locale             文档语言编码，决定字典翻译与版式语言
 * @param timeZone           发起人时区
 * @param maxExportDocuments 单次可导出的单据份数上限
 * @param zipPartMaxFiles    每个 ZIP 分包的文件数上限
 * @param zipPartMaxMb       每个 ZIP 分包的大小上限（MiB）
 * @param mergedPdfMaxPages  合并 PDF 的页数上限，超出时改为逐张打包
 * @param maxBytes           旧版任务的字节上限，保留此字段以支持历史任务重试和已有测试
 * @param maxFiles           旧版任务的份数上限，保留此字段以支持历史任务重试和已有测试
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-27
 */
@Builder(toBuilder = true)
public record ExportTaskPayloadDTO(
    TemplateSnapshotDTO template,
    List<Long> recordIds,
    Map<String, Object> query,
    List<FileFormat> formats,
    ExportOutputMode outputMode,
    WatermarkDTO watermark,
    String passwordCipher,
    String locale,
    String timeZone,
    int maxExportDocuments,
    int zipPartMaxFiles,
    int zipPartMaxMb,
    int mergedPdfMaxPages,
    long maxBytes,
    int maxFiles
) {

    /**
     * 单次导出的默认单据数上限
     */
    private static final int DEFAULT_MAX_EXPORT_DOCUMENTS = 10_000;

    /**
     * 每个压缩包的默认文件数上限
     */
    private static final int DEFAULT_ZIP_PART_MAX_FILES = 1_000;

    /**
     * 单个压缩包的默认大小上限（MiB）
     */
    private static final int DEFAULT_ZIP_PART_MAX_MB = 500;

    /**
     * 合并 PDF 的默认页数上限
     */
    private static final int DEFAULT_MERGED_PDF_MAX_PAGES = 2_000;

    /**
     * 读取生效的输出方式，未指定时默认逐张打包
     *
     * @return {@link ExportOutputMode} 输出方式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public ExportOutputMode effectiveOutputMode() {
        return Objects.requireNonNullElse(outputMode, ExportOutputMode.EACH);
    }

    /**
     * 优先使用 {@code maxExportDocuments}，旧任务未设置时依次尝试 {@code maxFiles} 和默认值
     *
     * @return {@code int} 最大份数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public int effectiveMaxExportDocuments() {
        if (maxExportDocuments > 0) {
            return maxExportDocuments;
        }
        return maxFiles > 0 ? maxFiles : DEFAULT_MAX_EXPORT_DOCUMENTS;
    }

    /**
     * 读取单个压缩包的文件数上限
     *
     * @return {@code int} 单包最大条目数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public int effectiveZipPartMaxFiles() {
        return zipPartMaxFiles > 0 ? zipPartMaxFiles : DEFAULT_ZIP_PART_MAX_FILES;
    }

    /**
     * 将单个压缩包的大小上限从 MiB 换算为字节
     *
     * @return {@code long} 单包最大字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public long effectiveZipPartMaxBytes() {
        int mb = zipPartMaxMb > 0 ? zipPartMaxMb : DEFAULT_ZIP_PART_MAX_MB;
        return mb * 1024L * 1024L;
    }

    /**
     * 读取合并 PDF 的页数上限
     *
     * @return {@code int} 合并 PDF 页数上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public int effectiveMergedPdfMaxPages() {
        return mergedPdfMaxPages > 0 ? mergedPdfMaxPages : DEFAULT_MERGED_PDF_MAX_PAGES;
    }
}
