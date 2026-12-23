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

package cn.zclabs.panova.modules.system.controller.vo.oauth;

import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 扫码授权参数：前端用授权页地址嵌入二维码，嵌入失败时直接跳转
 *
 * @param loginDevice      登录端类型
 * @param appId            移动应用标识
 * @param scope            移动应用授权范围
 * @param identityType     扫码平台身份类型
 * @param state            一次性 state，回调时须原样带回
 * @param authorizeUrl     平台授权页地址，已包含 state 和回调地址
 * @param expiresInSeconds state 的剩余有效秒数，前端据此在到期前刷新二维码
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
@Builder
@Schema(title = "扫码授权参数", description = "嵌入二维码或跳转平台授权页所需的参数，state 只能使用一次，到期后需要重新获取。")
public record SysOAuthAuthorizeVO(
    @Schema(title = "登录身份类型", example = "FEISHU") IdentityType identityType,
    @Schema(title = "state", description = "前端发起授权前保存，回调时与平台带回的值核对。") String state,
    @Schema(title = "授权页地址", description = "已包含 state 和回调地址；各平台的二维码组件从中读取参数。")
    String authorizeUrl,
    @Schema(title = "剩余有效秒数", description = "state 的剩余有效秒数，前端据此在到期前刷新二维码。", example = "300")
    long expiresInSeconds,
    @Schema(title = "登录端类型") LoginDevice loginDevice,
    @Schema(title = "移动应用 AppID") String appId,
    @Schema(title = "移动应用授权范围") String scope) implements Serializable {

    @Serial
    private static final long serialVersionUID = -4470129853308118276L;
}
