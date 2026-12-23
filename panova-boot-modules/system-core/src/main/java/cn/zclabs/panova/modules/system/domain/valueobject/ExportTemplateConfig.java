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
import cn.zclabs.panova.modules.system.api.exports.dto.TemplatePageDTO;
import lombok.Builder;

import java.util.Map;
import java.util.Objects;

/**
 * 单据模板记录的配置，保存在 sys_file_template.config
 * <p>
 * HTML 存正文和版式设置，PDF 存源格式
 *
 * @param source       PDF 的源格式，其他格式为空
 * @param html         HTML 的 Handlebars 正文，其他格式为空
 * @param page         HTML 的打印设置，可为空
 * @param customFields 自定义字段的默认值，可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Builder(toBuilder = true)
public record ExportTemplateConfig(
    FileFormat source,
    String html,
    TemplatePageDTO page,
    Map<String, Object> customFields
) {

    /**
     * 从配置列读取
     *
     * @param json 配置列的 JSON 文本
     * @return {@link ExportTemplateConfig} 配置，列为空时各项为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    public static ExportTemplateConfig parse(String json) {
        ExportTemplateConfig config = json == null ? null : JsonUtils.fromJson(json, ExportTemplateConfig.class);
        return Objects.requireNonNullElseGet(config, () -> builder().build());
    }

    /**
     * 转为配置列保存的 JSON 文本
     *
     * @return {@link String} JSON 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    public String toJson() {
        return JsonUtils.toJson(this);
    }
}
