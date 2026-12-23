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

package cn.zclabs.panova.modules.system.controller.vo.message;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ReceiverRange;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 已保存的接收人规则
 *
 * @param mode         包含或排除
 * @param type         规则类型
 * @param ids          ID 列表
 * @param base         基准编码
 * @param range        范围限定
 * @param rangeBase    范围参照
 * @param includeChild 是否包含下级
 * @param level        向上级数
 * @param channel      固定外部地址的渠道
 * @param channels     外部联系人使用的渠道
 * @param addresses    固定外部地址
 * @param invalidIds   已失效的引用 ID；不为空时该规则在发送时会被跳过
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "已保存的接收人规则")
public record SysMessageReceiverRuleVO(
    @Schema(title = "包含或排除") ReceiverRuleMode mode,
    @Schema(title = "规则类型") ReceiverRuleType type,
    @Schema(title = "ID 列表") List<Long> ids,
    @Schema(title = "基准编码") String base,
    @Schema(title = "范围限定") ReceiverRange range,
    @Schema(title = "范围参照") String rangeBase,
    @Schema(title = "是否包含下级") Boolean includeChild,
    @Schema(title = "向上级数") Integer level,
    @Schema(title = "固定外部地址的渠道") MessageChannel channel,
    @Schema(title = "外部联系人使用的渠道") List<MessageChannel> channels,
    @Schema(title = "固定外部地址") List<ExternalAddress> addresses,
    @Schema(title = "已失效的引用", description = "角色、岗位、部门或组织已删除、停用，或用户已离开工作区。") List<Long> invalidIds) implements Serializable {

    @Serial
    private static final long serialVersionUID = -1762430918254673390L;

    /**
     * 已保存的固定外部地址，只返回脱敏值
     *
     * @param id   地址标识，修改规则时回传以保留原地址
     * @param mask 脱敏展示值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Schema(name = "SysMessageReceiverRuleVO.ExternalAddress", title = "已保存的固定外部地址，只返回脱敏值")
    public record ExternalAddress(
        @Schema(title = "地址标识") String id,
        @Schema(title = "脱敏地址", example = "f****@example.com") String mask) implements Serializable {

        @Serial
        private static final long serialVersionUID = 9013776256001934417L;

    }
}
