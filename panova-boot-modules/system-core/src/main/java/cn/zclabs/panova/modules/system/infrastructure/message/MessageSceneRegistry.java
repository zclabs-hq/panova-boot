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

package cn.zclabs.panova.modules.system.infrastructure.message;

import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.spi.MessageReceiverProvider;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneProvider;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

/**
 * 启动时收集消息场景和扩展接收人，声明无效时中止启动
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Slf4j
@Component
public final class MessageSceneRegistry {

    /**
     * 消息中心自动填充的变量，场景不能声明同名变量
     */
    public static final Set<String> BUILT_IN_VARIABLES = Set.of(
        "receiverName",
        "companyName",
        "systemName",
        "sentAt",
        "actionUrl");

    /**
     * 场景编码格式：小写字母开头，至少两段，以点分隔，例如 {@code sales.order.approved}
     */
    private static final Pattern SCENE_CODE = Pattern.compile("^[a-z][a-z0-9]*(\\.[a-z][a-z0-9-]*)+$");

    /**
     * 场景编码最大长度，与 {@code sys_message_scene.scene_code} 一致
     */
    private static final int SCENE_CODE_MAX_LENGTH = 64;

    /**
     * 变量、人员基准和联系人编码格式，模板中直接引用，因此只允许字母和数字
     */
    private static final Pattern IDENTIFIER = Pattern.compile("^[a-zA-Z][a-zA-Z0-9]{0,63}$");

    /**
     * 扩展提供者编码格式
     */
    private static final Pattern PROVIDER_CODE = Pattern.compile("^[a-z][a-z0-9.-]{0,63}$");

    /**
     * 场景定义，按编码排序
     */
    private final Map<String, MessageSceneDefinition> scenes = new TreeMap<>();

    /**
     * 扩展接收人提供者，按编码排序
     */
    private final Map<String, MessageReceiverProvider> receiverProviders = new TreeMap<>();

    /**
     * 收集并校验场景和扩展提供者
     *
     * @param sceneProviders    各模块的场景声明
     * @param receiverProviders 各模块的扩展接收人提供者
     * @throws IllegalStateException 声明有误时
     */
    public MessageSceneRegistry(List<MessageSceneProvider> sceneProviders, List<MessageReceiverProvider> receiverProviders) {
        receiverProviders.forEach(this::registerProvider);
        sceneProviders.stream().map(MessageSceneProvider::scenes)
            .flatMap(Collection::stream)
            .forEach(this::registerScene);
        log.info("[消息场景] 已注册 {} 个场景，{} 个扩展接收人", scenes.size(), this.receiverProviders.size());
    }

    /**
     * 全部场景定义
     *
     * @return {@link List} 场景定义，按编码排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<MessageSceneDefinition> listScenes() {
        return List.copyOf(scenes.values());
    }

    /**
     * 列出使用模板的场景；手动发送每次填写正文，不使用模板
     *
     * @return {@link List} 场景定义，按编码排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<MessageSceneDefinition> listTemplateScenes() {
        return scenes.values().stream()
            .filter(definition -> definition != SysNoticeMessageSceneProvider.MANUAL)
            .toList();
    }

    /**
     * 列出以该编码为预置模板的场景，含额外的预置模板；按代码批量生成的同类场景可以共用一份预置模板
     *
     * @param templateCode 模板编码
     * @return {@link List} 场景定义，按编码排序；没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<MessageSceneDefinition> listPresetScenes(String templateCode) {
        return listTemplateScenes().stream()
            .filter(definition -> definition.isPresetTemplate(templateCode))
            .toList();
    }

    /**
     * 按编码查找场景定义
     *
     * @param sceneCode 场景编码
     * @return {@link Optional} 场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public Optional<MessageSceneDefinition> findScene(String sceneCode) {
        return Optional.ofNullable(sceneCode).map(scenes::get);
    }

    /**
     * 按编码取场景定义
     *
     * @param sceneCode 场景编码
     * @return {@link MessageSceneDefinition} 场景定义
     * @throws BizException 场景不存在时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public MessageSceneDefinition requireScene(String sceneCode) {
        return findScene(sceneCode).orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "message.scene.not-found", sceneCode));
    }

    /**
     * 适用于某场景的扩展接收人提供者
     *
     * @param sceneCode 场景编码
     * @return {@link List} 提供者，按编码排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<MessageReceiverProvider> listReceiverProviders(String sceneCode) {
        return receiverProviders.values().stream().filter(provider -> provider.supports(sceneCode)).toList();
    }

    /**
     * 按编码查找适用于某场景的扩展接收人提供者
     *
     * @param sceneCode    场景编码
     * @param providerCode 提供者编码
     * @return {@link Optional} 提供者；不存在或不适用于该场景时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public Optional<MessageReceiverProvider> findReceiverProvider(String sceneCode, String providerCode) {
        return Optional.ofNullable(providerCode).map(receiverProviders::get)
            .filter(provider -> provider.supports(sceneCode));
    }

    /**
     * 登记一个扩展接收人提供者
     *
     * @param provider 提供者
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private void registerProvider(MessageReceiverProvider provider) {
        String code = provider.code();
        if (code == null || !PROVIDER_CODE.matcher(code).matches()) {
            throw new IllegalStateException("扩展接收人编码格式不正确: %s".formatted(code));
        }
        if (StringUtils.isBlank(provider.nameKey())) {
            throw new IllegalStateException("扩展接收人缺少名称: %s".formatted(code));
        }
        if (receiverProviders.putIfAbsent(code, provider) != null) {
            throw new IllegalStateException("扩展接收人编码重复: %s".formatted(code));
        }
    }

    /**
     * 校验并登记一个场景
     *
     * @param definition 场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private void registerScene(MessageSceneDefinition definition) {
        // 1. 校验场景编码、分类和默认渠道，先拒绝不完整的基础声明
        String code = definition.code();
        if (!SCENE_CODE.matcher(code).matches() || code.length() > SCENE_CODE_MAX_LENGTH) {
            throw new IllegalStateException("消息场景编码格式不正确: %s".formatted(code));
        }
        if (definition.category() == MessageCategory.MARKETING) {
            throw new IllegalStateException("接收偏好和退订落地前不能注册营销场景: %s".formatted(code));
        }
        if (definition.defaultChannels().isEmpty()) {
            throw new IllegalStateException("消息场景没有默认渠道: %s".formatted(code));
        }

        // 2. 校验变量、人员和默认规则后再登记，重复编码时拒绝启动
        validateVariables(definition);
        validatePeople(definition);
        validateDefaultRules(definition);
        if (scenes.putIfAbsent(code, definition) != null) {
            throw new IllegalStateException("消息场景编码重复: %s".formatted(code));
        }
    }

    /**
     * 变量名格式正确、不重复、不与内置变量同名
     *
     * @param definition 场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static void validateVariables(MessageSceneDefinition definition) {
        Set<String> names = new HashSet<>();
        for (MessageSceneDefinition.Variable variable : definition.variables()) {
            String name = variable.name();
            if (name == null || !IDENTIFIER.matcher(name).matches() || variable.type() == null) {
                throw new IllegalStateException("场景 %s 的变量声明不正确: %s".formatted(definition.code(), name));
            }
            if (BUILT_IN_VARIABLES.contains(name)) {
                throw new IllegalStateException("场景 %s 的变量与内置变量同名: %s".formatted(definition.code(), name));
            }
            if (!names.add(name)) {
                throw new IllegalStateException("场景 %s 的变量重复: %s".formatted(definition.code(), name));
            }
        }
    }

    /**
     * 人员基准和联系人编码格式正确、互不重复，且不占用系统提供的操作人
     *
     * @param definition 场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static void validatePeople(MessageSceneDefinition definition) {
        Set<String> codes = new HashSet<>();
        definition.relatedUsers().forEach(related -> checkPersonCode(definition, codes, related.code(),
            related.nameKey()));
        definition.contacts().forEach(contact -> checkPersonCode(definition, codes, contact.code(),
            contact.nameKey()));
    }

    /**
     * 校验一个人员基准或联系人编码
     *
     * @param definition 场景定义
     * @param codes      已出现的编码
     * @param code       当前编码
     * @param nameKey    名称 i18n 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static void checkPersonCode(MessageSceneDefinition definition, Set<String> codes, String code, String nameKey) {
        if (code == null || !IDENTIFIER.matcher(code).matches() || StringUtils.isBlank(nameKey)) {
            throw new IllegalStateException("场景 %s 的人员基准声明不正确: %s".formatted(definition.code(), code));
        }
        if (ReceiverRuleDTO.OPERATOR.equals(code) || !codes.add(code)) {
            throw new IllegalStateException("场景 %s 的人员基准重复或占用了 operator: %s"
                .formatted(definition.code(), code));
        }
    }

    /**
     * 默认规则只能使用不带 ID 的类型，也不能是全员或固定外部地址，并引用本场景声明过的基准；由发送方指定接收人的场景不能有默认规则
     *
     * @param definition 场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private void validateDefaultRules(MessageSceneDefinition definition) {
        // 1. 由发送方逐次指定接收人的场景不能声明默认规则
        if (definition.explicitReceivers() && !definition.defaultRules().isEmpty()) {
            throw new IllegalStateException("由发送方指定接收人的场景不能声明默认规则: %s".formatted(definition.code()));
        }

        // 2. 校验每条默认规则的类型和引用，默认规则不能依赖工作区内的具体 ID
        Set<String> providerCodes = new HashSet<>();
        listReceiverProviders(definition.code()).forEach(provider -> providerCodes.add(provider.code()));
        for (int index = 0; index < definition.defaultRules().size(); index++) {
            ReceiverRuleDTO rule = definition.defaultRules().get(index);
            if (rule == null || rule.type() == null || rule.type().referencesIds()
                || rule.type() == ReceiverRuleType.ALL || rule.type() == ReceiverRuleType.EXTERNAL) {
                throw new IllegalStateException("场景 %s 的第 %s 条默认规则类型不能用于默认值"
                    .formatted(definition.code(), index + 1));
            }

            try {
                MessageReceiverRule.from(rule)
                    .validate(index + 1, definition, providerCodes);
            } catch (BizException ex) {
                throw new IllegalStateException("场景 %s 的第 %s 条默认规则不正确: %s"
                    .formatted(definition.code(), index + 1, ex.getMessage()), ex);
            }
        }
    }
}
