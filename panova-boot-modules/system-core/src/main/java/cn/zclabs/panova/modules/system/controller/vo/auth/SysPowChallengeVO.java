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
 * 登录页自动计算所需的参数和签名，JSON 结构遵循 ALTCHA v2 协议；浏览器完成计算后将原参数和结果一起提交
 *
 * @param parameters 计算参数
 * @param signature  计算参数的签名
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Schema(title = "登录前安全校验参数", description = "浏览器自动计算所需的参数和签名，格式遵循 ALTCHA v2 协议")
public record SysPowChallengeVO(
    @Schema(title = "计算参数", description = "签名覆盖的全部计算参数，登录时随计算结果原样提交") Parameters parameters,
    @Schema(title = "参数签名", description = "计算参数的 HMAC 签名，用于检查参数是否被修改") String signature) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4718203956142873510L;

    /**
     * 计算参数；字段均为必填，避免空值改写后签名不一致
     *
     * @param algorithm    计算密钥使用的算法
     * @param nonce        随机串
     * @param salt         随机盐
     * @param cost         密钥计算的迭代次数
     * @param keyLength    计算出的密钥字节数
     * @param keyPrefix    计算出的密钥需要匹配的前缀
     * @param keySignature 正确计算出的密钥的签名
     * @param expiresAt    过期时间，Unix 秒
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @Schema(name = "SysPowChallengeVO.Parameters", title = "安全校验计算参数", description = "浏览器按这些参数计算验证结果")
    public record Parameters(
        @Schema(title = "计算算法", description = "浏览器每次尝试时使用的密钥计算算法", example = "SHA-256") String algorithm,
        @Schema(title = "随机串", description = "与计数器拼接后参与计算的随机串") String nonce,
        @Schema(title = "随机盐", description = "参与密钥计算的随机盐，同时用于识别重复提交") String salt,
        @Schema(title = "迭代次数", description = "每次尝试计算密钥时的迭代次数", example = "1") int cost,
        @Schema(title = "密钥字节数", description = "计算结果需要保留的密钥字节数", example = "32") int keyLength,
        @Schema(title = "密钥前缀", description = "计算出的密钥需要匹配的十六进制前缀") String keyPrefix,
        @Schema(title = "密钥签名", description = "正确密钥的签名，服务端据此检查浏览器的计算结果") String keySignature,
        @Schema(title = "过期时间", description = "Unix 秒，以数字输出。", example = "1792396800") long expiresAt) implements Serializable {

        @Serial
        private static final long serialVersionUID = -2639015847721306185L;

    }
}
