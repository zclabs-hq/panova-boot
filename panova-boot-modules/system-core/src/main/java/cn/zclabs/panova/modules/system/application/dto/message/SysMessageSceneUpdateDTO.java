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
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 保存当前工作区的场景配置
 *
 * @param sceneCode           场景编码
 * @param name                显示名称
 * @param status              状态，0 停用，1 启用
 * @param channels            开启的渠道
 * @param receiverRules       接收人规则
 * @param templateCodes       关联的模板编码；租户为空表示沿用平台，平台为空表示只用预置模板
 * @param defaultTemplateCode 默认模板编码，必须在关联的模板中；为空表示使用预置模板
 * @param remark              备注
 * @param id                  配置行主键，首次保存为空，编辑已有配置必传
 * @param version             读取时的版本号，首次保存为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "保存场景配置请求", description = "整体替换当前工作区的配置；首次保存时新建。")
public record SysMessageSceneUpdateDTO(
    @NotBlank(message = "{message.validation.scene-code.required}")
    @Size(max = 64, message = "{message.validation.scene-code.size}")
    @Schema(title = "场景编码", example = "sales.order.approved") String sceneCode,
    @NotBlank(message = "{message.validation.scene-name.required}")
    @Size(max = 100, message = "{message.validation.scene-name.size}")
    @Schema(title = "显示名称", example = "销售订单审核通过") String name,
    @NotNull(message = "{common.validation.status.required}")
    @Schema(title = "状态", description = "0 停用，1 启用。", example = "1") Integer status,
    @NotNull(message = "{message.validation.channel.required}")
    @Schema(title = "开启的渠道") List<@Valid @NotNull(message = "{message.validation.channel.required}") Channel> channels,
    @Schema(title = "接收人规则", description = "手动发送和公告提醒场景必须为空。") List<@Valid @NotNull(message = "{message.validation.rule.required}") SysMessageReceiverRuleDTO> receiverRules,
    @Size(max = 50, message = "{message.validation.template-codes.size}")
    @Schema(title = "关联的模板编码", description = "租户不传表示沿用平台的关联；平台不传或为空表示只用预置模板。") List<String> templateCodes,
    @Schema(title = "默认模板编码", description = "必须在关联的模板中；不传表示使用预置模板。") String defaultTemplateCode,
    @Size(max = 500, message = "{common.validation.remark.size}")
    @Schema(title = "备注") String remark,
    @Schema(title = "配置行主键", description = "编辑已有配置必传，首次保存不传。") Long id,
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "读取时的版本号，首次保存不传。") Integer version)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = -8361502298713360415L;

    /**
     * 场景开启的渠道
     *
     * @param channel     渠道
     * @param channelCode 渠道账号编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Schema(name = "SysMessageSceneUpdateDTO.Channel", title = "场景渠道", description = "开启的渠道及绑定的账号。")
    public record Channel(
        @NotNull(message = "{message.validation.channel.required}")
        @Schema(title = "渠道", example = "EMAIL") MessageChannel channel,
        @Size(max = 64, message = "{message.validation.channel-code.size}")
        @Schema(title = "渠道账号编码", description = "站内信不填；邮件不填时使用默认邮件账号；短信必填。", example = "smtp-main") String channelCode)
        implements Serializable {

        @Serial
        private static final long serialVersionUID = 5208853917643318227L;

    }
}
