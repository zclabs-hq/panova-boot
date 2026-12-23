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

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.MessageReceiverContextDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.spi.MessageReceiverProvider;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneProvider;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 场景注册表启动校验：编码唯一、变量不与内置变量冲突、营销分类、默认规则和扩展接收人
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
class MessageSceneRegistryTest {

    @Test
    void registersScenesSortedByCode() {
        MessageSceneRegistry registry = registry(List.of(scene("b.scene").build(), scene("a.scene").build()));

        assertEquals(List.of("a.scene", "b.scene"),
            registry.listScenes().stream().map(MessageSceneDefinition::code).toList());
        assertTrue(registry.findScene("a.scene").isPresent());
    }

    @Test
    void duplicateSceneCodeFailsStartup() {
        List<MessageSceneDefinition> scenes = List.of(scene("a.scene").build(), scene("a.scene").build());

        assertThrows(IllegalStateException.class, () -> registry(scenes));
    }

    @Test
    void malformedSceneCodeFailsStartup() {
        List<MessageSceneDefinition> scenes = List.of(scene("Order_Approved").build());

        assertThrows(IllegalStateException.class, () -> registry(scenes));
    }

    @Test
    void variableNamedLikeABuiltInFailsStartup() {
        List<MessageSceneDefinition> scenes = List.of(scene("a.scene")
            .variable("receiverName", MessageVariableType.STRING, 20, "张三").build());

        assertThrows(IllegalStateException.class, () -> registry(scenes));
    }

    @Test
    void duplicateVariableFailsStartup() {
        List<MessageSceneDefinition> scenes = List.of(scene("a.scene")
            .variable("orderNo", MessageVariableType.STRING, 20, "SO1")
            .variable("orderNo", MessageVariableType.STRING, 20, "SO1").build());

        assertThrows(IllegalStateException.class, () -> registry(scenes));
    }

    @Test
    void marketingSceneIsRejectedUntilPreferencesExist() {
        List<MessageSceneDefinition> scenes = List.of(MessageSceneDefinition.builder("a.promo").nameKey("a")
            .category(MessageCategory.MARKETING).defaultChannels(MessageChannel.IN_APP).build());

        assertThrows(IllegalStateException.class, () -> registry(scenes));
    }

    @Test
    void relatedCannotUseTheReservedOperatorCode() {
        List<MessageSceneDefinition> scenes = List.of(scene("a.scene").relatedUser(ReceiverRuleDTO.OPERATOR, "x").build());

        assertThrows(IllegalStateException.class, () -> registry(scenes));
    }

    @Test
    void defaultRuleMustNotUseIdType() {
        ReceiverRuleDTO byUser = new ReceiverRuleDTO(ReceiverRuleMode.INCLUDE, ReceiverRuleType.USER, null, null, null);
        List<MessageSceneDefinition> scenes = List.of(scene("a.scene").defaultRule(byUser).build());

        assertThrows(IllegalStateException.class, () -> registry(scenes));
    }

    @Test
    void defaultRuleMustReferenceADeclaredPerson() {
        List<MessageSceneDefinition> scenes = List.of(scene("a.scene").defaultRule(ReceiverRuleDTO.related("creator"))
            .build());

        assertThrows(IllegalStateException.class, () -> registry(scenes));
    }

    @Test
    void explicitReceiverSceneCannotDeclareDefaultRules() {
        List<MessageSceneDefinition> scenes = List.of(scene("a.scene").relatedUser("creator", "x")
            .defaultRule(ReceiverRuleDTO.related("creator")).explicitReceivers().build());

        assertThrows(IllegalStateException.class, () -> registry(scenes));
    }

    @Test
    void customProviderIsListedOnlyForSupportedScenes() {
        MessageReceiverProvider provider = provider("project-members");
        MessageSceneRegistry registry = new MessageSceneRegistry(
            List.of(sceneProvider(List.of(scene("a.scene").build(), scene("b.scene").build()))), List.of(provider));

        assertEquals(1, registry.listReceiverProviders("a.scene").size());
        assertTrue(registry.listReceiverProviders("b.scene").isEmpty());
        assertTrue(registry.findReceiverProvider("b.scene", "project-members").isEmpty());
    }

    @Test
    void duplicateProviderCodeFailsStartup() {
        List<MessageReceiverProvider> providers = List.of(provider("same"), provider("same"));

        assertThrows(IllegalStateException.class, () -> new MessageSceneRegistry(List.of(), providers));
    }

    private static MessageSceneDefinition.Builder scene(String code) {
        return MessageSceneDefinition.builder(code).nameKey("test.scene").category(MessageCategory.BUSINESS)
            .defaultChannels(MessageChannel.IN_APP);
    }

    private static MessageSceneRegistry registry(List<MessageSceneDefinition> scenes) {
        return new MessageSceneRegistry(List.of(sceneProvider(scenes)), List.of());
    }

    private static MessageSceneProvider sceneProvider(List<MessageSceneDefinition> scenes) {
        return () -> scenes;
    }

    private static MessageReceiverProvider provider(String code) {
        return new MessageReceiverProvider() {
            @Override
            public String code() {
                return code;
            }

            @Override
            public String nameKey() {
                return "test.provider";
            }

            @Override
            public boolean supports(String scene) {
                return "a.scene".equals(scene);
            }

            @Override
            public Collection<Long> listUserIds(MessageReceiverContextDTO context) {
                return List.of();
            }
        };
    }
}
