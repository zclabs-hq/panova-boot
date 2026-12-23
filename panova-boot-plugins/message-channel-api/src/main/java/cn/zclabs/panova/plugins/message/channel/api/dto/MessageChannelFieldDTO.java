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

package cn.zclabs.panova.plugins.message.channel.api.dto;

import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageChannelFieldType;
import lombok.Builder;

import java.util.List;

/**
 * 渠道驱动的一个配置项；显示名称由前端按 provider 和 key 翻译
 *
 * @param key              配置键
 * @param type             取值类型
 * @param required         是否必填
 * @param secret           是否密钥；密钥加密保存，接口只写不读
 * @param defaultValue     新建时的默认值，可为空
 * @param options          {@link MessageChannelFieldType#SELECT} 的可选值，其他类型为空列表
 * @param visibleWhenKey   条件展示依赖的配置键，为空表示始终展示
 * @param visibleWhenValue 条件展示依赖的配置取值，与 {@code visibleWhenKey} 配套使用
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Builder
public record MessageChannelFieldDTO(String key, MessageChannelFieldType type, boolean required, boolean secret,
                                     String defaultValue, List<String> options,
                                     String visibleWhenKey, String visibleWhenValue) {

    /**
     * 选项为空时使用空列表
     *
     * @param key              配置键
     * @param type             取值类型
     * @param required         是否必填
     * @param secret           是否密钥
     * @param defaultValue     默认值
     * @param options          可选值
     * @param visibleWhenKey   条件展示依赖的配置键
     * @param visibleWhenValue 条件展示依赖的配置取值
     */
    public MessageChannelFieldDTO {
        options = CollectionUtils.copyList(options);
    }

    /**
     * 声明该配置项仅在另一个配置键取指定值时展示并参与必填校验
     *
     * @param conditionKey   依赖的配置键
     * @param conditionValue 依赖的配置取值
     * @return {@link MessageChannelFieldDTO} 带展示条件的配置项副本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public MessageChannelFieldDTO visibleWhen(String conditionKey, String conditionValue) {
        return new MessageChannelFieldDTO(key, type, required, secret, defaultValue, options,
            conditionKey, conditionValue);
    }

    /**
     * 普通配置项
     *
     * @param key          配置键
     * @param type         取值类型
     * @param required     是否必填
     * @param defaultValue 默认值，可为空
     * @return {@link MessageChannelFieldDTO} 非密钥配置项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public static MessageChannelFieldDTO of(String key, MessageChannelFieldType type, boolean required,
                                            String defaultValue) {
        return MessageChannelFieldDTO.builder()
            .key(key)
            .type(type)
            .required(required)
            .defaultValue(defaultValue)
            .build();
    }

    /**
     * 单选配置项
     *
     * @param key          配置键
     * @param defaultValue 默认值，必须是选项之一
     * @param options      可选值
     * @return {@link MessageChannelFieldDTO} 单选配置项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public static MessageChannelFieldDTO select(String key, String defaultValue, List<String> options) {
        return MessageChannelFieldDTO.builder()
            .key(key)
            .type(MessageChannelFieldType.SELECT)
            .required(true)
            .defaultValue(defaultValue)
            .options(options)
            .build();
    }

    /**
     * 密钥配置项
     *
     * @param key      配置键
     * @param required 是否必填
     * @return {@link MessageChannelFieldDTO} 密钥配置项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public static MessageChannelFieldDTO secret(String key, boolean required) {
        return MessageChannelFieldDTO.builder()
            .key(key)
            .type(MessageChannelFieldType.TEXT)
            .required(required)
            .secret(true)
            .build();
    }
}
