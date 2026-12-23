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

import cn.zclabs.panova.modules.system.api.enums.WatermarkLayout;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import org.apache.commons.lang3.StringUtils;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;
import java.util.Set;

/**
 * PDF 水印参数，水印文字为空时不添加水印
 *
 * @param text   水印文本，空白时不加水印
 * @param layout 水印版式，平铺或居中
 * @param angle  旋转角度，可选 0、30 或 45
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder(toBuilder = true)
@Schema(title = "导出水印参数", description = "设置 PDF 水印文字、平铺或居中布局以及旋转角度")
public record WatermarkDTO(
    @Schema(title = "水印文本") String text,
    @Schema(title = "水印版式") WatermarkLayout layout,
    @Schema(title = "旋转角度") Integer angle
) implements Serializable {

    /**
     * 平铺水印默认旋转角度
     *
     * @since 1.0.0 - 2026-12-13
     */
    public static final int DEFAULT_ANGLE = 30;

    /**
     * 水印允许的旋转角度集合
     *
     * @since 1.0.0 - 2026-12-13
     */
    public static final Set<Integer> ALLOWED_ANGLES = Set.of(0, 30, 45);

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 6103948571203948571L;

    /**
     * 判断当前参数是否包含非空白水印文本
     *
     * @return {@code boolean} 文本非空白时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public boolean hasText() {
        return StringUtils.isNotBlank(text);
    }

    /**
     * 计算生效的旋转角度，未指定时使用 {@link #DEFAULT_ANGLE}
     *
     * @return {@code int} 生效的旋转角度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public int effectiveAngle() {
        return Objects.requireNonNullElse(angle, DEFAULT_ANGLE);
    }

    /**
     * 水印文字不为空时才校验旋转角度
     *
     * @return {@code boolean} 合法时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public boolean hasValidAngle() {
        return !hasText() || ALLOWED_ANGLES.contains(effectiveAngle());
    }
}
