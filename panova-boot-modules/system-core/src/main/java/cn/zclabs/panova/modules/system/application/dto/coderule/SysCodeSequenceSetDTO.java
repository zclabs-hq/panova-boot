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

package cn.zclabs.panova.modules.system.application.dto.coderule;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.apache.commons.lang3.StringUtils;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 批量设置当前流水值请求，只能调大
 *
 * @param ruleCode 规则编码
 * @param items    计数键及要设置的值
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "设置当前流水值请求", description = "批量设置若干计数键的当前流水值。")
public record SysCodeSequenceSetDTO(
    @NotBlank(message = "{code.rule.validation.rule-code.required}")
    @Size(max = 64, message = "{code.rule.validation.rule-code.size}")
    @Schema(title = "规则编码", example = "sales.order") String ruleCode,
    @NotEmpty(message = "{code.rule.validation.sequence.items.required}")
    @Size(max = SysCodeSequenceSetDTO.MAX_ITEMS, message = "{code.rule.validation.sequence.items.size}")
    @Schema(title = "计数键列表", description = "每项为周期值加各维度值。") List<@Valid @NotNull(message = "{code.rule.validation.sequence.items.required}") Item> items)
    implements Serializable {

    /**
     * 单次最多设置或预览的计数键数
     */
    public static final int MAX_ITEMS = 500;

    /**
     * 周期值最大长度，对应 {@code period_value} 列
     */
    public static final int MAX_PERIOD_LENGTH = 16;

    @Serial
    private static final long serialVersionUID = -6801577921340671920L;

    /**
     * 计数键及要设置的值
     *
     * @param periodValue  周期值，不重置为空，例如 2026、202610、2026W41、20261011
     * @param dimensions   各计数维度的输出值，键为变量编码，必须与规则的计数维度一致
     * @param currentValue 当前流水值（已用掉的最大号），小于已有值时保持已有值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    @Schema(name = "SysCodeSequenceSetDTO.Item", title = "计数键及流水值", description = "周期值加各维度值，以及要设置的当前流水值。")
    public record Item(
        @Size(max = MAX_PERIOD_LENGTH, message = "{code.rule.validation.sequence.period.size}")
        @Schema(title = "周期值", description = "不重置时传空字符串。", example = "20261011") String periodValue,
        @Schema(title = "维度值", description = "键为变量编码，值为编号上实际输出的值。") Map<String, String> dimensions,
        @NotNull(message = "{code.rule.validation.sequence.value.required}")
        @Schema(title = "当前流水值", description = "已经用掉的最大号。", example = "5000") Long currentValue)
        implements Serializable {

        @Serial
        private static final long serialVersionUID = 8325119664308452217L;

        /**
         * 未传周期值按不重置处理，未传维度按无维度处理
         */
        public Item {
            periodValue = StringUtils.defaultString(periodValue);
            dimensions = Objects.requireNonNullElse(dimensions, Map.of());
        }

    }
}
