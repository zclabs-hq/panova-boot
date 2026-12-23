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

package cn.zclabs.panova.modules.system.application.dto.message;

import cn.zclabs.panova.common.enums.MessageChannel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 手动发送一条通知
 *
 * @param title         标题，同时作为邮件主题
 * @param content       富文本正文，保存前按白名单清洗
 * @param channels      本次发送的渠道，只能在手动发送场景开启的渠道内选择
 * @param receiverRules 本次的接收范围，到达发送时间后按规则计算接收人
 * @param sendAt        计划发送时间，为空或早于当前时间时立即发送
 * @param sms           短信配置，选择短信渠道时必填
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Schema(title = "手动发送请求", description = "范围、渠道和正文只保存在这条消息上，不修改公共场景配置。")
public record SysMessageManualSendDTO(
    @NotBlank(message = "{message.validation.manual-title.required}")
    @Size(max = 100, message = "{message.validation.manual-title.size}")
    @Schema(title = "标题", example = "系统维护通知") String title,
    @NotBlank(message = "{message.validation.manual-content.required}")
    @Schema(title = "正文", description = "富文本 HTML，保存前清洗。") String content,
    @NotEmpty(message = "{message.validation.channel.required}")
    @Schema(title = "渠道") List<@NotNull(message = "{message.validation.channel.required}") MessageChannel> channels,
    @NotEmpty(message = "{message.validation.manual-rules.required}")
    @Schema(title = "接收范围") List<@Valid @NotNull(message = "{message.validation.rule.required}") SysMessageReceiverRuleDTO> receiverRules,
    @Schema(title = "计划发送时间", description = "为空时立即发送。") Instant sendAt,
    @Valid @Schema(title = "短信配置", description = "选择短信渠道时必填。") Sms sms)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 7349185203365112840L;

    /**
     * 手动发送短信的配置：只能使用服务商已审核的模板，富文本正文不会转成短信
     *
     * @param channelCode  短信账号编码
     * @param templateCode 该账号下已审核的服务商模板编号
     * @param signName     短信签名
     * @param params       模板参数，按服务商模板中的参数名填写
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @Schema(name = "SysMessageManualSendDTO.Sms", title = "手动发送短信配置")
    public record Sms(
        @NotBlank(message = "{message.validation.manual-sms.channel.required}")
        @Schema(title = "短信账号编码") String channelCode,
        @NotBlank(message = "{message.validation.manual-sms.template.required}")
        @Size(max = 200, message = "{message.validation.manual-sms.template.size}")
        @Schema(title = "服务商模板编号", example = "SMS_123456789") String templateCode,
        @NotBlank(message = "{message.validation.manual-sms.sign.required}")
        @Size(max = 200, message = "{message.validation.sign-name.size}")
        @Schema(title = "短信签名") String signName,
        @Size(max = 20, message = "{message.validation.manual-sms.params.size}")
        @Schema(title = "模板参数") Map<String, String> params) implements Serializable {

        @Serial
        private static final long serialVersionUID = 2958146720318546019L;

        /**
         * 参数为空时使用空映射，保持填写顺序
         *
         * @param channelCode  短信账号编码
         * @param templateCode 服务商模板编号
         * @param signName     短信签名
         * @param params       模板参数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-18
         */
        public Sms {
            params = params == null ? Map.of() : new LinkedHashMap<>(params);
        }
    }
}
