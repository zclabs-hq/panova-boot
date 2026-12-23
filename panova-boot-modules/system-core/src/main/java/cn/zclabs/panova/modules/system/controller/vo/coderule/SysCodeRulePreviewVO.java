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

package cn.zclabs.panova.modules.system.controller.vo.coderule;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 预览结果，规则不合法时不报错，返回第一个问题供页面展示
 *
 * @param valid        规则是否通过校验
 * @param errorMessage 不合法原因（已翻译），段级问题带位置，合法时为空
 * @param code         预览编号，流水取起始值，缺值变量显示 {变量编码}，不合法或生成失败时为空
 * @param message      生成失败的原因，例如映射找不到，无失败时为空
 * @param capacity     周期容量，没有合法流水号段时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Builder
@Schema(title = "编码规则预览结果", description = "预览编号、校验结果和周期容量。")
public record SysCodeRulePreviewVO(
    @Schema(title = "是否通过校验") boolean valid,
    @Schema(title = "不合法原因", description = "通过校验时为空。") String errorMessage,
    @Schema(title = "预览编号") String code,
    @Schema(title = "预览失败原因") String message,
    @Schema(title = "周期容量") SysCodeCapacityVO capacity) implements Serializable {

    @Serial
    private static final long serialVersionUID = 6672018359411620095L;

}
