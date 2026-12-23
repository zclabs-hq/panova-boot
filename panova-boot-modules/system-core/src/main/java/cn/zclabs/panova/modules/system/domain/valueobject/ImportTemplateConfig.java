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

package cn.zclabs.panova.modules.system.domain.valueobject;

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import lombok.Builder;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Objects;

/**
 * 导入模板记录的配置，保存用途编码、允许格式、文件限制和表头行号
 *
 * @param purpose        导入用途编码，来自导入器声明的用途清单
 * @param allowedFormats 允许上传的格式，至少选择一种，且均须由该导入用途支持
 * @param maxFiles       单次允许上传的最多文件数，为空表示不限
 * @param maxFileMb      单个文件大小上限，单位 MiB，范围 1 至 50
 * @param maxRows        单次导入最多行数，表格类用途必填
 * @param headerRow      表头行号，从 1 开始，默认为 1
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Builder(toBuilder = true)
public record ImportTemplateConfig(
    String purpose,
    List<FileFormat> allowedFormats,
    Integer maxFiles,
    Integer maxFileMb,
    Integer maxRows,
    Integer headerRow
) {

    /**
     * 未填写时的表头行号
     */
    public static final int DEFAULT_HEADER_ROW = 1;

    /**
     * 最小表头行号
     */
    public static final int MIN_HEADER_ROW = 1;

    /**
     * 最大表头行号
     */
    public static final int MAX_HEADER_ROW = 20;

    /**
     * 默认单个文件大小上限，单位 MiB
     */
    public static final int DEFAULT_MAX_FILE_MB = 10;

    /**
     * 单文件大小上限的最小可选值，单位 MiB
     */
    public static final int MIN_MAX_FILE_MB = 1;

    /**
     * 单文件大小上限的最大可选值，单位 MiB
     */
    public static final int MAX_MAX_FILE_MB = 50;

    /**
     * 整批导入行数上限的最小可选值
     */
    public static final int MIN_MAX_ROWS = 1;

    /**
     * 将允许上传的格式保存为不可变列表
     */
    public ImportTemplateConfig {
        allowedFormats = allowedFormats == null ? List.of() : List.copyOf(allowedFormats);
    }

    /**
     * 从配置列读取
     *
     * @param json 配置列的 JSON 文本
     * @return {@link ImportTemplateConfig} 配置，列为空时各项为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    public static ImportTemplateConfig parse(String json) {
        ImportTemplateConfig config = StringUtils.isBlank(json) ? null
            : JsonUtils.fromJson(json, ImportTemplateConfig.class);
        return Objects.requireNonNullElseGet(config, () -> builder().build());
    }

    /**
     * 实际允许上传的文件格式
     *
     * @return {@link List} 允许上传的文件格式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public List<FileFormat> effectiveAllowedFormats() {
        return Objects.requireNonNullElseGet(allowedFormats, List::of);
    }

    /**
     * 生效的单个文件大小上限，未填写时默认 10 MiB
     *
     * @return {@code int} 单个文件大小上限，单位 MiB
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public int effectiveMaxFileMb() {
        return maxFileMb == null || maxFileMb < MIN_MAX_FILE_MB ? DEFAULT_MAX_FILE_MB : maxFileMb;
    }

    /**
     * 生效的表头行号，未填写时为 1
     *
     * @return {@code int} 表头行号，从 1 开始
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public int effectiveHeaderRow() {
        return headerRow == null || headerRow < MIN_HEADER_ROW ? DEFAULT_HEADER_ROW : headerRow;
    }

    /**
     * 将导入模板配置序列化为 JSON
     *
     * @return {@link String} JSON 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    public String toJson() {
        ImportTemplateConfig normalized = toBuilder()
            .allowedFormats(effectiveAllowedFormats())
            .maxFileMb(effectiveMaxFileMb())
            .headerRow(effectiveHeaderRow())
            .build();
        return JsonUtils.toJson(normalized);
    }
}
