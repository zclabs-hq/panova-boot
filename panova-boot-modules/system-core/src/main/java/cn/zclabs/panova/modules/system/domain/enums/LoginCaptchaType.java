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

package cn.zclabs.panova.modules.system.domain.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 登录行为验证码类型，名称与 tianai-captcha 的验证码类型常量一致，生成时直接按名称传给 tianai
 * <p>
 * 只包含 tianai 开源版提供的四种；官网演示中的曲线、图标点选、语序点选等类型属于付费版本，没有开源实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@ContractEnum
public enum LoginCaptchaType {

    /**
     * 滑块拼图：把拼图块拖到背景图缺口处
     */
    SLIDER,

    /**
     * 旋转还原：拖动滑块旋转中间的圆形图片，转到与周围画面衔接
     */
    ROTATE,

    /**
     * 滑动拼接：背景图上半部分被横向错开，拖动滑块让上下两部分对齐
     */
    CONCAT,

    /**
     * 文字点选：按提示顺序点击背景图中的汉字；只需点击，移动端不会和侧滑返回手势冲突
     */
    WORD_IMAGE_CLICK
}
