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

package cn.zclabs.panova.modules.system.api.exports.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

/**
 * HTML 模板的正文样式和打印设置，页边距单位为毫米
 *
 * @param header       页眉覆盖，缺省时使用公共页眉
 * @param footer       页脚覆盖，缺省时使用公共页脚
 * @param customCss    当前模板的正文样式，可为空
 * @param paper        纸张，A4、A5 或 Letter，为空时按 A4
 * @param landscape    是否横向
 * @param marginTop    上边距，毫米
 * @param marginBottom 下边距，毫米
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Builder
@Schema(title = "打印设置", description = "HTML 正文样式，以及转 PDF 时的纸张、方向和上下边距。")
public record TemplatePageDTO(
    @Schema(title = "纸张", example = "A4") String paper,
    @Schema(title = "是否横向") boolean landscape,
    @Schema(title = "上边距（毫米）") Integer marginTop,
    @Schema(title = "下边距（毫米）") Integer marginBottom,
    @Schema(title = "正文自定义 CSS") String customCss,
    @Schema(title = "模板页眉") Band header,
    @Schema(title = "模板页脚") Band footer
) {

    /**
     * 当前模板对一个公共片段的覆盖
     *
     * @param html 自定义 HTML 片段，空白表示关闭
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    public record Band(@Schema(title = "片段源码", description = "空白表示不显示") String html) {
    }
}
