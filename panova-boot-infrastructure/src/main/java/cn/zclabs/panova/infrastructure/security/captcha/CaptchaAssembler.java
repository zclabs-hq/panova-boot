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

import cloud.tianai.captcha.application.vo.ImageCaptchaVO;
import cloud.tianai.captcha.validator.common.model.dto.ImageCaptchaTrack;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import org.altcha.altcha.v2.Altcha;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.factory.Mappers;

/**
 * 在第三方验证库与本系统之间转换安全校验参数、验证码图片和操作轨迹
 * <p>
 * 只在本包内使用普通转换器实例，不注册为 Spring Bean；显式覆盖共享的 Spring 组件设置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@SuppressWarnings("DefaultAnnotationParam")
@Mapper(config = MapStructConfiguration.class, componentModel = MappingConstants.ComponentModel.DEFAULT)
public interface CaptchaAssembler {

    /**
     * 本包使用的普通转换器实例
     */
    CaptchaAssembler INSTANCE = Mappers.getMapper(CaptchaAssembler.class);

    /**
     * 将 ALTCHA 生成的校验参数和签名转换为本系统使用的数据结构
     *
     * @param challenge ALTCHA 库生成的校验参数和签名
     * @return {@link PowChallenge} 登录前安全校验参数和签名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    PowChallenge toPowChallenge(Altcha.Challenge challenge);

    /**
     * 转换浏览器计算时需要的参数，字段名称与 ALTCHA 协议一致
     * <p>
     * 将 ALTCHA 的过期时间转成 Unix 秒；本项目使用 SHA-256，只映射当前计算方式需要的字段
     *
     * @param parameters ALTCHA 计算参数
     * @return {@link PowChallenge.Parameters} 浏览器需要的计算参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @Mapping(target = "expiresAt", expression = "java(parameters.expiresAt().longValue())")
    PowChallenge.Parameters toPowChallengeParameters(Altcha.ChallengeParameters parameters);

    /**
     * 将 tianai 生成的验证码转换为前端显示所需的数据；图片标签和 tianai 的原始附加数据不对外返回，
     * 前端渲染要用的拼接高度和点选字数由调用方从生成结果中取出后单独传入
     *
     * @param captcha         tianai 生成的验证码
     * @param concatTopHeight {@code CONCAT} 被错开的上半部分高度；其他类型传 {@code null}
     * @param clickCount      {@code WORD_IMAGE_CLICK} 需要依次点击的字数；其他类型传 {@code null}
     * @return {@link BehaviorCaptcha} 验证码图片、尺寸和渲染参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    BehaviorCaptcha toBehaviorCaptcha(ImageCaptchaVO captcha, Integer concatTopHeight, Integer clickCount);

    /**
     * 将前端采集的拖动或点击记录转换为 tianai 校验使用的轨迹
     * <p>
     * 模板尺寸、left/top 和附加数据是 tianai 给其他前端组件预留的字段，校验只用背景尺寸、起止时间和轨迹点，这里不填写
     *
     * @param track 前端采集的轨迹
     * @return {@link ImageCaptchaTrack} tianai 轨迹
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @Mapping(target = "trackList", source = "points")
    @Mapping(target = "templateImageWidth", ignore = true)
    @Mapping(target = "templateImageHeight", ignore = true)
    @Mapping(target = "left", ignore = true)
    @Mapping(target = "top", ignore = true)
    @Mapping(target = "data", ignore = true)
    ImageCaptchaTrack toImageCaptchaTrack(BehaviorCaptchaTrack track);

    /**
     * 将单个操作点转换为 tianai 的轨迹点
     *
     * @param point 轨迹点
     * @return {@link ImageCaptchaTrack.Track} tianai 轨迹点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    ImageCaptchaTrack.Track toImageCaptchaTrackPoint(BehaviorCaptchaTrack.Point point);
}
