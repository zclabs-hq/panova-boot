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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageSceneChannel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.List;

/**
 * 工作区修改过的场景配置，租户渠道选择不得超出平台上限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysMessageScene extends BaseEntity {

    @Serial
    private static final long serialVersionUID = -6237512094418873051L;

    /**
     * 所属租户 ID，平台配置为空
     */
    private Long tenantId;

    /**
     * 场景编码
     */
    private String sceneCode;

    /**
     * 显示名称
     */
    private String name;

    /**
     * 状态，0 停用，1 启用
     */
    private Integer status;

    /**
     * 开启的渠道及账号
     */
    @Builder.Default
    private List<MessageSceneChannel> channels = List.of();

    /**
     * 接收人规则；手动发送、公告提醒等由发送方指定接收人的场景此处为空
     */
    @Builder.Default
    private List<MessageReceiverRule> receiverRules = List.of();

    /**
     * 关联的模板编码；为空表示未设置，租户沿用平台的关联，平台只有预置模板可用
     */
    private List<String> templateCodes;

    /**
     * 默认模板编码，必须在关联的模板中；为空表示使用场景的预置模板
     */
    private String defaultTemplateCode;

    /**
     * 重试设置 JSON，当前仅保留已有值，发送仍使用系统默认重试策略
     */
    private String retryPolicy;

    /**
     * 备注
     */
    private String remark;

    /**
     * 是否已启用
     *
     * @return {@code boolean} 启用为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean enabled() {
        return CommonStatus.ENABLED.matches(status);
    }

    /**
     * 校验开关、渠道数量和规则数量；SECURITY 分类不能停用，也不能通过清空渠道使其失效
     *
     * @param definition 场景定义
     * @throws BizException 配置不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public void validateBasics(MessageSceneDefinition definition) {
        if (CommonStatus.isInvalid(status)) {
            throw BizException.i18n("common.status.invalid");
        }
        if (!definition.category().canDisable()) {
            if (!enabled()) {
                throw BizException.i18n("message.scene.security.disable");
            }
            if (channels.isEmpty()) {
                throw BizException.i18n("message.scene.security.channels-empty");
            }
        }
        if (definition.explicitReceivers() && !receiverRules.isEmpty()) {
            throw BizException.i18n("message.scene.rules.explicit");
        }
        if (receiverRules.size() > MessageReceiverRule.MAX_RULES) {
            throw BizException.i18n("message.scene.rules.too-many", MessageReceiverRule.MAX_RULES);
        }
    }
}
