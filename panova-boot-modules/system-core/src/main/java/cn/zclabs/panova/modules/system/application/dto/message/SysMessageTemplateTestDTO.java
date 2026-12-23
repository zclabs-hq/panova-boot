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
import java.util.List;
import java.util.Map;

/**
 * 模板测试发送：用已保存的模板按一个场景渲染，只发给这里选定的用户和地址，不按场景的接收人规则展开
 *
 * @param sceneCode 场景编码，模板须是该场景的可用模板
 * @param channels  渠道，须是场景当前可用的渠道
 * @param userIds   内部用户
 * @param addresses 外部邮箱或手机号
 * @param variables 变量取值，未填写的变量使用场景示例值
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "模板测试发送请求", description = "只发给选定的接收人，不按场景接收人规则展开。")
public record SysMessageTemplateTestDTO(
    @NotBlank(message = "{message.validation.template-scene.required}")
    @Schema(title = "场景编码", example = "sales.order.approved") String sceneCode,
    @NotEmpty(message = "{message.validation.channel.required}")
    @Schema(title = "渠道") List<@NotNull(message = "{message.validation.channel.required}") MessageChannel> channels,
    @Size(max = 5, message = "{message.validation.test-users.size}")
    @Schema(title = "内部用户") List<@NotNull Long> userIds,
    @Size(max = 5, message = "{message.validation.test-addresses.size}")
    @Schema(title = "外部地址") List<@Valid @NotNull Address> addresses,
    @Schema(title = "变量取值", description = "未填写的变量使用场景示例值；表格变量只使用示例值。") Map<String, String> variables)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 2873015529840271365L;

    /**
     * 外部地址
     *
     * @param channel 渠道，只能是邮件或短信
     * @param address 邮箱或手机号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Schema(name = "SysMessageTemplateTestDTO.Address")
    public record Address(
        @NotNull(message = "{message.validation.channel.required}") @Schema(title = "渠道") MessageChannel channel,
        @NotBlank(message = "{message.validation.test-address.required}") @Size(max = 128) @Schema(title = "邮箱或手机号") String address)
        implements Serializable {

        @Serial
        private static final long serialVersionUID = 6129087301254729163L;
    }
}
