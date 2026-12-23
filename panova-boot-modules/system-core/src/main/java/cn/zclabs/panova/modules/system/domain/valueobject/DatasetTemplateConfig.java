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
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import lombok.Builder;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Objects;

/**
 * 数据模板记录的配置，保存在 sys_file_template.config
 *
 * @param columns     模板列清单及可取消、默认选中与锁定配置
 * @param timeField   默认时间过滤字段键，来自导出器声明的可选时间字段
 * @param maxSpanDays 单次导出允许的最大日期跨度天数，为空表示不限
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder(toBuilder = true)
public record DatasetTemplateConfig(
    List<ExportDatasetColumnDTO> columns,
    String timeField,
    Integer maxSpanDays
) {

    /**
     * 将列配置保存为不可变列表
     */
    public DatasetTemplateConfig {
        columns = columns == null ? List.of() : List.copyOf(columns);
    }

    /**
     * 从配置字段中读取数据模板设置
     *
     * @param json 配置列的 JSON 文本
     * @return {@link DatasetTemplateConfig} 数据模板配置，未配置时列清单为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static DatasetTemplateConfig parse(String json) {
        DatasetTemplateConfig config = StringUtils.isBlank(json) ? null
            : JsonUtils.fromJson(json, DatasetTemplateConfig.class);
        return Objects.requireNonNullElseGet(config, () -> builder().columns(List.of()).build());
    }

    /**
     * 将数据模板配置序列化为 JSON
     *
     * @return {@link String} JSON 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public String toJson() {
        return JsonUtils.toJson(this);
    }
}
