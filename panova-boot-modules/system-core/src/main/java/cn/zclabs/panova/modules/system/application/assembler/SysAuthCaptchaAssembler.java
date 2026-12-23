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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.infrastructure.security.captcha.BehaviorCaptcha;
import cn.zclabs.panova.infrastructure.security.captcha.BehaviorCaptchaTrack;
import cn.zclabs.panova.infrastructure.security.captcha.PowChallenge;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthBehaviorCaptchaVerifyDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysBehaviorCaptchaVO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysPowChallengeVO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 登录人机验证对象转换器（MapStruct）
 * <p>
 * 在验证码组件的结果与接口的 DTO/VO 之间转换，计算参数和轨迹点由 MapStruct 按同名字段生成映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysAuthCaptchaAssembler {

    /**
     * 将安全校验参数和签名转换为接口返回对象
     *
     * @param challenge 服务端生成的校验参数和签名
     * @return {@link SysPowChallengeVO} 登录前安全校验参数和签名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    SysPowChallengeVO toVO(PowChallenge challenge);

    /**
     * 将验证码图片、尺寸和显示参数转换为接口返回对象
     *
     * @param captcha 生成的验证码图片和尺寸
     * @return {@link SysBehaviorCaptchaVO} 验证码结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    SysBehaviorCaptchaVO toVO(BehaviorCaptcha captcha);

    /**
     * 将请求中的拖动轨迹转换为验证码组件使用的轨迹；字段已通过 Bean Validation 校验非空
     *
     * @param track 请求中的拖动轨迹
     * @return {@link BehaviorCaptchaTrack} 验证码组件使用的轨迹
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @Mapping(target = "points", source = "trackList")
    BehaviorCaptchaTrack toTrack(SysAuthBehaviorCaptchaVerifyDTO.Track track);
}
