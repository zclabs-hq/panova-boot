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

import java.util.List;

/**
 * 用户操作验证码时采集的轨迹，字段含义与 tianai 的 {@code ImageCaptchaTrack} 一致
 * <p>
 * 坐标以前端实际渲染的尺寸为参照，服务端按 {@code bgImageWidth}、{@code bgImageHeight} 换算比例，前端缩放图片不影响校验：
 * <ul>
 *     <li>拖动类（{@code SLIDER}、{@code ROTATE}、{@code CONCAT}）：轨迹点是相对按下位置的位移，
 *     服务端用最后一个点的横坐标除以 {@code bgImageWidth} 得到滑动比例</li>
 *     <li>文字点选（{@code WORD_IMAGE_CLICK}）：每次点击记一个 {@code CLICK} 点，坐标是点击处在背景图内的位置，
 *     起止时间为第一次和最后一次点击的时间</li>
 * </ul>
 *
 * @param bgImageWidth  参照宽度（像素）：一般是背景图的渲染宽度，{@code ROTATE} 传滑轨的可拖动距离
 * @param bgImageHeight 背景图的渲染高度（像素）
 * @param startTime     开始操作的时间，毫秒时间戳
 * @param stopTime      结束操作的时间，毫秒时间戳
 * @param points        轨迹点，按采集顺序排列
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
public record BehaviorCaptchaTrack(
    int bgImageWidth,
    int bgImageHeight,
    long startTime,
    long stopTime,
    List<Point> points) {

    /**
     * 单个轨迹点
     *
     * @param x    拖动类为相对按下位置的横向位移，点选为点击处的横坐标（像素）
     * @param y    拖动类为相对按下位置的纵向位移，点选为点击处的纵坐标（像素）
     * @param t    距开始操作的毫秒数
     * @param type 事件类型：拖动类为 {@code DOWN}、{@code MOVE}、{@code UP}，点选为 {@code CLICK}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public record Point(float x, float y, float t, String type) {
    }
}
