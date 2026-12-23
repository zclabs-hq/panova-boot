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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 登录页配置结果，供登录页在无登录态时一次取得版权与登录方式
 * <p>
 * 只返回开启了哪些登录身份类型，图标和名称由前端按身份类型映射
 *
 * @param copyright         平台版权展示信息
 * @param identityTypes     已开启的登录身份类型，账号始终返回，扫码平台排在填写表单的方式之后
 * @param rememberMeEnabled 是否显示“记住我”
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Builder
@Schema(title = "登录页配置结果", description = "登录页展示所需的版权与登录方式。")
public record SysSettingLoginPageVO(
    SysSettingCopyrightVO copyright,
    List<IdentityType> identityTypes,
    boolean rememberMeEnabled) implements Serializable {

    @Serial
    private static final long serialVersionUID = -3395408516260403303L;

}
