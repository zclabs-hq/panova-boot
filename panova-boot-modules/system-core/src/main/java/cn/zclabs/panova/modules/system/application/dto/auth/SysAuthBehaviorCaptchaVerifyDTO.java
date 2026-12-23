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

package cn.zclabs.panova.modules.system.application.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 行为验证码提交请求：验证码 ID、要登录的账号和操作轨迹
 * <p>
 * 字段边界只为挡住异常请求，正常操作不会触及；位置和点击顺序是否正确、轨迹是否像真人由 tianai 判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Getter
@Setter
@Schema(title = "行为验证码提交请求", description = "提交拖动轨迹或点击记录，通过后获得登录用的一次性验证码通行令牌。")
public class SysAuthBehaviorCaptchaVerifyDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 3071629584410278315L;

    /**
     * 生成验证码时返回的 ID，格式为 {@code 类型_32位十六进制}
     */
    @NotBlank(message = "{auth.validation.captcha.invalid}")
    @Size(max = 64, message = "{auth.validation.captcha.invalid}")
    @Schema(title = "验证码 ID", description = "获取行为验证码时返回的 ID。", example = "SLIDER_5f0c1d2e3a4b5c6d7e8f901234567890")
    private String id;

    /**
     * 要登录的账号；通过后签发的通行令牌只对该账号有效
     */
    @NotBlank(message = "{auth.login.account.required}")
    @Size(max = 128, message = "{auth.validation.captcha.invalid}")
    @Schema(title = "登录账号", description = "通过验证后要登录的账号。", example = "test")
    private String account;

    /**
     * 拖动轨迹或点击记录
     */
    @Valid
    @NotNull(message = "{auth.validation.captcha.invalid}")
    @Schema(title = "操作轨迹", description = "拖动类为拖动滑块时采集的轨迹，文字点选为依次点击的位置。")
    private Track track;

    /**
     * 操作轨迹，字段与 tianai 的 {@code ImageCaptchaTrack} 一致；坐标以前端渲染后的尺寸为准
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @Getter
    @Setter
    @Schema(name = "SysAuthBehaviorCaptchaVerifyDTO.Track", title = "操作轨迹", description = "坐标以前端渲染后的尺寸为准。")
    public static class Track implements Serializable {

        @Serial
        private static final long serialVersionUID = -2581946301778245069L;

        /**
         * 前端上报的背景图渲染宽高上限（像素），超过时按参数非法处理
         */
        private static final int MAX_RENDER_SIZE = 4096;

        /**
         * 参照宽度（像素）：一般是背景图的渲染宽度，旋转类型是滑轨的可拖动距离
         */
        @NotNull(message = "{auth.validation.captcha.invalid}")
        @Min(value = 1, message = "{auth.validation.captcha.invalid}")
        @Max(value = MAX_RENDER_SIZE, message = "{auth.validation.captcha.invalid}")
        @Schema(title = "参照宽度", description = "一般是前端渲染的背景图宽度，旋转类型是滑轨的可拖动距离，单位像素。", example = "300")
        private Integer bgImageWidth;

        /**
         * 前端渲染的背景图高度（像素）
         */
        @NotNull(message = "{auth.validation.captcha.invalid}")
        @Min(value = 1, message = "{auth.validation.captcha.invalid}")
        @Max(value = MAX_RENDER_SIZE, message = "{auth.validation.captcha.invalid}")
        @Schema(title = "背景图高度", description = "前端渲染的背景图高度，单位像素。", example = "180")
        private Integer bgImageHeight;

        /**
         * 开始操作的时间，毫秒时间戳：拖动类为按下滑块的时间，点选为第一次点击的时间
         */
        @NotNull(message = "{auth.validation.captcha.invalid}")
        @Schema(title = "开始时间", description = "按下滑块或第一次点击的时间，毫秒时间戳。", example = "1792396800000")
        private Long startTime;

        /**
         * 结束操作的时间，毫秒时间戳：拖动类为松开滑块的时间，点选为最后一次点击的时间
         */
        @NotNull(message = "{auth.validation.captcha.invalid}")
        @Schema(title = "结束时间", description = "松开滑块或最后一次点击的时间，毫秒时间戳。", example = "1792396801200")
        private Long stopTime;

        /**
         * 轨迹点，按采集顺序排列
         */
        @NotEmpty(message = "{auth.validation.captcha.invalid}")
        @Size(max = 2000, message = "{auth.validation.captcha.invalid}")
        @Schema(title = "轨迹点", description = "按采集顺序排列的轨迹点。")
        private List<@Valid @NotNull(message = "{auth.validation.captcha.invalid}") TrackPoint> trackList;
    }

    /**
     * 单个轨迹点
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @Getter
    @Setter
    @Schema(name = "SysAuthBehaviorCaptchaVerifyDTO.TrackPoint", title = "轨迹点", description = "拖动类为相对按下位置的位移，点选为点击处在背景图内的坐标。")
    public static class TrackPoint implements Serializable {

        @Serial
        private static final long serialVersionUID = 6194027385512096731L;

        /**
         * 拖动类为相对按下位置的横向位移，点选为点击处的横坐标（像素）
         */
        @NotNull(message = "{auth.validation.captcha.invalid}")
        @Schema(title = "横坐标", description = "拖动类为相对按下位置的横向位移，点选为点击处的横坐标，单位像素。", example = "12.5")
        private Float x;

        /**
         * 拖动类为相对按下位置的纵向位移，点选为点击处的纵坐标（像素）
         */
        @NotNull(message = "{auth.validation.captcha.invalid}")
        @Schema(title = "纵坐标", description = "拖动类为相对按下位置的纵向位移，点选为点击处的纵坐标，单位像素。", example = "1")
        private Float y;

        /**
         * 距开始操作的毫秒数
         */
        @NotNull(message = "{auth.validation.captcha.invalid}")
        @Schema(title = "时间", description = "距开始操作的毫秒数。", example = "120")
        private Float t;

        /**
         * 事件类型
         */
        @NotNull(message = "{auth.validation.captcha.invalid}")
        @Pattern(regexp = "DOWN|MOVE|UP|CLICK", message = "{auth.validation.captcha.invalid}")
        @Schema(title = "事件类型", description = "拖动类为 DOWN（按下）、MOVE（移动）或 UP（松开），点选为 CLICK（点击）。", example = "MOVE")
        private String type;
    }
}
