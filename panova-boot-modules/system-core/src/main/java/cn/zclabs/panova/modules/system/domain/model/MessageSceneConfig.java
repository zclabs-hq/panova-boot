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

package cn.zclabs.panova.modules.system.domain.model;

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageScene;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageSceneChannel;
import lombok.Builder;
import org.apache.commons.lang3.ObjectUtils;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 一个场景在当前工作区的配置，以及平台的配置；集中处理“租户没有保存时继承平台”的规则
 *
 * @param definition 场景定义
 * @param tenantId   当前工作区租户 ID，平台为空
 * @param saved      当前工作区保存的配置，可为空
 * @param platform   平台保存的配置，可为空；平台工作区与 saved 相同
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Builder
public record MessageSceneConfig(MessageSceneDefinition definition, Long tenantId, SysMessageScene saved,
                                 SysMessageScene platform) {

    /**
     * @return {@code boolean} 当前是租户工作区时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean tenant() {
        return tenantId != null;
    }

    /**
     * @return {@link List} 当前工作区保存的规则，没有保存时为空，用于沿用已保存的外部地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<MessageReceiverRule> savedRules() {
        return saved == null ? List.of() : saved.getReceiverRules();
    }

    /**
     * 平台为此场景保存的渠道，尚未保存配置时取场景定义中的默认渠道
     *
     * @return {@link List} 渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<MessageSceneChannel> platformChannels() {
        return platform != null ? platform.getChannels() : codeDefaultChannels();
    }

    /**
     * 当前工作区没有自己的配置时使用的渠道：租户继承平台；平台取代码默认值
     *
     * @return {@link List} 渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<MessageSceneChannel> inheritedChannels() {
        return tenant() ? platformChannels() : codeDefaultChannels();
    }

    /**
     * 场景定义中的默认渠道
     * 邮件和短信在这里仅指定渠道类型，投递时使用该类型的默认账号
     *
     * @return {@link List} 渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<MessageSceneChannel> codeDefaultChannels() {
        return definition.defaultChannels().stream().map(channel -> new MessageSceneChannel(channel, null)).toList();
    }

    /**
     * 实际开启的渠道：保存过的取保存值，租户只保留平台仍开放的部分
     *
     * @return {@link List} 渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<MessageSceneChannel> effectiveChannels() {
        if (saved == null) {
            return inheritedChannels();
        }
        if (!tenant()) {
            return saved.getChannels();
        }
        Set<MessageChannel> open = availableChannels();
        return saved.getChannels().stream().filter(channel -> open.contains(channel.channel())).toList();
    }

    /**
     * 租户可选平台已开放的渠道，平台可选全部渠道
     *
     * @return {@link Set} 渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public Set<MessageChannel> availableChannels() {
        if (!tenant()) {
            return EnumSet.allOf(MessageChannel.class);
        }
        return platformChannels().stream().map(MessageSceneChannel::channel)
            .collect(Collectors.toCollection(() -> EnumSet.noneOf(MessageChannel.class)));
    }

    /**
     * 当前工作区的开关：保存过的取保存值，租户没有保存时继承平台，都没有时启用
     *
     * @return {@link Integer} 开关
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public Integer status() {
        if (saved != null) {
            return saved.getStatus();
        }
        return platform != null ? platform.getStatus() : CommonStatus.ENABLED.getCode();
    }

    /**
     * 平台是否允许启用：平台工作区始终允许；SECURITY 分类不能停用，始终视为启用
     *
     * @return {@code boolean} 允许时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean platformEnabled() {
        return !tenant() || platform == null || platform.enabled() || !definition.category().canDisable();
    }

    /**
     * 配置中开启的渠道：保存过的取保存值，没有保存时取继承的渠道；不按平台开放范围过滤，可用性另行判断
     *
     * @return {@link List} 渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<MessageSceneChannel> configuredChannels() {
        return saved != null ? saved.getChannels() : inheritedChannels();
    }

    /**
     * 场景是否实际启用：当前工作区的开关启用，且平台允许启用
     *
     * @return {@code boolean} 实际启用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean effectiveEnabled() {
        return CommonStatus.ENABLED.matches(status()) && platformEnabled();
    }

    /**
     * 当前工作区是否沿用平台的模板关联：租户没有保存配置，或保存时没有设置关联
     *
     * @return {@code boolean} 沿用平台时为 true；平台工作区始终为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean inheritsTemplates() {
        return tenant() && (saved == null || saved.getTemplateCodes() == null);
    }

    /**
     * 实际生效的关联模板：租户沿用平台时取平台的关联，平台没有设置时没有关联
     *
     * @return {@link List} 模板编码，按关联顺序；不含预置模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<String> templateCodes() {
        return Optional.ofNullable(templateSource()).map(SysMessageScene::getTemplateCodes).orElse(List.of());
    }

    /**
     * 配置中指定的默认模板，与 {@link #templateCodes()} 取自同一份配置
     *
     * @return {@link String} 模板编码；为空表示使用预置模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public String defaultTemplateCode() {
        SysMessageScene source = templateSource();
        return source == null ? null : source.getDefaultTemplateCode();
    }

    /**
     * 场景定义引用的预置模板编码，始终可用；对应平台上的模板
     *
     * @return {@link String} 模板编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public String presetTemplateCode() {
        return definition.defaultTemplate();
    }

    /**
     * 优先使用配置的默认模板，未指定时使用预置模板
     *
     * @return {@link String} 模板编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public String effectiveDefaultCode() {
        String code = defaultTemplateCode();
        return ObjectUtils.getIfNull(code, this::presetTemplateCode);
    }

    /**
     * 模板是否为场景的可用模板：预置模板和额外的预置模板始终可用，其余须在生效的关联中
     *
     * @param code 模板编码
     * @return {@code boolean} 可用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean availableTemplate(String code) {
        return definition.isPresetTemplate(code) || templateCodes().contains(code);
    }

    /**
     * 模板关联取自哪份配置：沿用平台时取平台行，否则取当前工作区保存的行
     *
     * @return {@link SysMessageScene} 配置；都没有保存时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private SysMessageScene templateSource() {
        return inheritsTemplates() ? platform : saved;
    }
}
