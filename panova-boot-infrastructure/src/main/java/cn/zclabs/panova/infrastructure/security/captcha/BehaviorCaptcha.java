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

package cn.zclabs.panova.infrastructure.security.captcha;

/**
 * 生成好的行为验证码，图片以 Data URL 返回，正确位置只保存在服务端
 * <p>
 * 四种类型共用这一结构，各类型用到的字段不同：
 * <ul>
 *     <li>{@code SLIDER}：{@code templateImage} 是拼图块，与背景图等高，横向拖到缺口处</li>
 *     <li>{@code ROTATE}：{@code templateImage} 是需要转正的圆形图片，与背景图等高，水平居中叠放</li>
 *     <li>{@code CONCAT}：没有模板图；背景图上方 {@code concatTopHeight} 像素高的部分被横向错开，拖动它与下半部分对齐</li>
 *     <li>{@code WORD_IMAGE_CLICK}：{@code templateImage} 是提示要点击哪些字的小图，按顺序点击背景图中的 {@code clickCount} 个字</li>
 * </ul>
 *
 * @param id                    验证码 ID，提交轨迹时原样带回；格式为 {@code 类型_32位十六进制}
 * @param type                  验证码类型，取值同 tianai 的验证码类型常量
 * @param backgroundImage       背景图（JPEG Data URL）
 * @param templateImage         模板图（PNG Data URL）；{@code CONCAT} 没有模板图，为 {@code null}
 * @param backgroundImageWidth  背景图原始宽度（像素）
 * @param backgroundImageHeight 背景图原始高度（像素）
 * @param templateImageWidth    模板图原始宽度（像素）；{@code CONCAT} 为 0
 * @param templateImageHeight   模板图原始高度（像素）；{@code CONCAT} 为 0
 * @param concatTopHeight       {@code CONCAT} 被错开的上半部分高度（原图像素）；其他类型为 {@code null}
 * @param clickCount            {@code WORD_IMAGE_CLICK} 需要依次点击的字数；其他类型为 {@code null}
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
public record BehaviorCaptcha(
    String id,
    String type,
    String backgroundImage,
    String templateImage,
    int backgroundImageWidth,
    int backgroundImageHeight,
    int templateImageWidth,
    int templateImageHeight,
    Integer concatTopHeight,
    Integer clickCount) {
}
