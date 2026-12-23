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
import cn.zclabs.panova.common.enums.ReceiverRange;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageAddress;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 一条接收人规则；不同类型使用不同参数，与类型无关的参数保存时会被清空
 *
 * @param mode         包含或排除
 * @param type         规则类型
 * @param ids          用户、角色、岗位、部门或组织 ID
 * @param base         人员基准、联系人编码或扩展接收人编码
 * @param range        范围限定
 * @param rangeBase    范围参照
 * @param includeChild 是否包含下级
 * @param level        向上级数
 * @param channel      固定外部地址的渠道
 * @param channels     外部联系人使用的渠道
 * @param addresses    固定外部地址
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "接收人规则", description = "参数随规则类型变化，见消息中心设计文档 4.3 节。")
public record SysMessageReceiverRuleDTO(
    @NotNull(message = "{message.validation.rule-mode.required}")
    @Schema(title = "包含或排除", example = "INCLUDE") ReceiverRuleMode mode,
    @NotNull(message = "{message.validation.rule-type.required}")
    @Schema(title = "规则类型", example = "RELATED") ReceiverRuleType type,
    @Schema(title = "ID 列表", description = "用户、角色、岗位、部门或组织 ID。") List<Long> ids,
    @Size(max = 64, message = "{message.validation.rule-base.size}")
    @Schema(title = "基准编码", description = "人员基准、联系人编码或扩展接收人编码；操作人固定为 operator。", example = "creator") String base,
    @Schema(title = "范围限定", description = "只用于角色和岗位。", example = "SAME_DEPT") ReceiverRange range,
    @Size(max = 64, message = "{message.validation.rule-base.size}")
    @Schema(title = "范围参照", description = "DOCUMENT 表示单据所属组织或部门，其他值为人员基准编码。", example = "DOCUMENT") String rangeBase,
    @Schema(title = "是否包含下级", description = "只用于部门和组织。") Boolean includeChild,
    @Schema(title = "向上级数", description = "只用于部门负责人和直属上级，1 到 5。", example = "1") Integer level,
    @Schema(title = "固定外部地址的渠道", example = "EMAIL") MessageChannel channel,
    @Schema(title = "外部联系人使用的渠道") List<MessageChannel> channels,
    @Schema(title = "固定外部地址") List<@Valid @NotNull(message = "{message.validation.address.required}") ExternalAddress> addresses)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 1453308240715526812L;

    /**
     * 固定外部地址；已保存的地址只回传标识，新地址填写明文
     *
     * @param id      已保存地址的标识，新地址为空
     * @param address 新地址明文，已保存的地址为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Schema(name = "SysMessageReceiverRuleDTO.ExternalAddress", title = "固定外部地址", description = "保留已保存的地址时只传 id；新增地址时只传 address。")
    public record ExternalAddress(
        @Size(max = 64, message = "{message.validation.address-id.size}")
        @Schema(title = "地址标识", example = "6f1c2c1e-0f49-4c4e-9b0d-6c1f2f0d8a11") String id,
        @Size(max = MessageAddress.MAX_LENGTH, message = "{message.validation.address.size}")
        @Schema(title = "地址明文", example = "finance@example.com") String address)
        implements Serializable {

        @Serial
        private static final long serialVersionUID = -4116094338120615327L;

    }
}
