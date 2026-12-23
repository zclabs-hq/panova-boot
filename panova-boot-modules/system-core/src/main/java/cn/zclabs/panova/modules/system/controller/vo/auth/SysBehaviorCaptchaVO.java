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

package cn.zclabs.panova.modules.system.controller.vo.auth;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 行为验证码结果；图片以 Data URL 返回，正确位置只保存在服务端
 * <p>
 * 各类型用到的字段见 {@code BehaviorCaptcha}：滑块和旋转的模板图与背景图等高，拼接没有模板图，文字点选的模板图是提示小图
 *
 * @param id                    验证码 ID，提交轨迹时原样带回
 * @param type                  验证码类型
 * @param backgroundImage       背景图
 * @param templateImage         模板图；拼接类型为 {@code null}
 * @param backgroundImageWidth  背景图原始宽度（像素）
 * @param backgroundImageHeight 背景图原始高度（像素）
 * @param templateImageWidth    模板图原始宽度（像素）
 * @param templateImageHeight   模板图原始高度（像素）
 * @param concatTopHeight       拼接类型被错开的上半部分高度（原图像素）
 * @param clickCount            文字点选需要依次点击的字数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Schema(title = "行为验证码", description = "登录失败次数达到阈值后需要完成的行为验证码。")
public record SysBehaviorCaptchaVO(
    @Schema(title = "验证码 ID", description = "提交轨迹时原样带回。", example = "SLIDER_5f0c1d2e3a4b5c6d7e8f901234567890") String id,
    @Schema(title = "验证码类型", description = "SLIDER（滑块拼图）、ROTATE（旋转还原）、CONCAT（滑动拼接）或 WORD_IMAGE_CLICK（文字点选）。", example = "SLIDER") String type,
    @Schema(title = "背景图", description = "JPEG Data URL。") String backgroundImage,
    @Schema(title = "模板图", description = "PNG Data URL：滑块的拼图块、旋转的圆形图片或文字点选的提示图；拼接类型没有模板图。") String templateImage,
    @Schema(title = "背景图宽度", description = "背景图原始宽度，单位像素。", example = "600") int backgroundImageWidth,
    @Schema(title = "背景图高度", description = "背景图原始高度，单位像素。", example = "360") int backgroundImageHeight,
    @Schema(title = "模板图宽度", description = "模板图原始宽度，单位像素；拼接类型为 0。", example = "110") int templateImageWidth,
    @Schema(title = "模板图高度", description = "模板图原始高度，单位像素；拼接类型为 0。", example = "360") int templateImageHeight,
    @Schema(title = "拼接上半部分高度", description = "仅拼接类型返回：被横向错开、需要拖动对齐的上半部分高度，单位为原图像素。", example = "150") Integer concatTopHeight,
    @Schema(title = "点选字数", description = "仅文字点选返回：需要按提示顺序点击的字数。", example = "4") Integer clickCount)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = -7360214958833016472L;
}
