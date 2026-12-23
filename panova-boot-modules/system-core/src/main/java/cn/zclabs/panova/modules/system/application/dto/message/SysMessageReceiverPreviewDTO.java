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

import cn.zclabs.panova.modules.system.domain.valueobject.MessageAddress;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 预览接收人请求：用模拟的相关人和组织基准计算一次，不发送
 *
 * @param sceneCode     场景编码
 * @param receiverRules 待预览的规则；为空时使用当前生效的规则
 * @param related       人员基准编码到用户 ID
 * @param operatorId    操作人
 * @param anchorOrgId   单据所属组织
 * @param anchorDeptId  单据所属部门
 * @param contacts      外部联系人编码到联系人
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "预览接收人请求", description = "规则不传时预览当前生效的规则；传入时先按保存规则校验。")
public record SysMessageReceiverPreviewDTO(
    @NotBlank(message = "{message.validation.scene-code.required}")
    @Size(max = 64, message = "{message.validation.scene-code.size}")
    @Schema(title = "场景编码", example = "sales.order.approved") String sceneCode,
    @Schema(title = "待预览的规则") List<@Valid @NotNull(message = "{message.validation.rule.required}") SysMessageReceiverRuleDTO> receiverRules,
    @Schema(title = "模拟相关人", description = "键为人员基准编码，值为用户 ID。") Map<String, List<Long>> related,
    @Schema(title = "操作人") Long operatorId,
    @Schema(title = "单据所属组织") Long anchorOrgId,
    @Schema(title = "单据所属部门") Long anchorDeptId,
    @Schema(title = "模拟外部联系人", description = "键为联系人编码。") Map<String, @Valid Contact> contacts)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 7781230046512399640L;

    /**
     * 预览时模拟传入的外部联系人
     *
     * @param name  姓名
     * @param email 邮箱
     * @param phone 手机号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Schema(name = "SysMessageReceiverPreviewDTO.Contact", title = "模拟外部联系人")
    public record Contact(
        @Size(max = 64, message = "{message.validation.contact-name.size}")
        @Schema(title = "姓名", example = "王五") String name,
        @Size(max = MessageAddress.MAX_LENGTH, message = "{message.validation.address.size}")
        @Schema(title = "邮箱", example = "wangwu@example.com") String email,
        @Size(max = 32, message = "{message.validation.address.size}")
        @Schema(title = "手机号", example = "13800138000") String phone)
        implements Serializable {

        @Serial
        private static final long serialVersionUID = 2290341076528815503L;

    }
}
