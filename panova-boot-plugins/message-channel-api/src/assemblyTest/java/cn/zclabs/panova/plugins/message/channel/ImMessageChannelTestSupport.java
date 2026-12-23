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

package cn.zclabs.panova.plugins.message.channel;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.plugins.message.channel.api.MessageChannelDriver;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageChannelConfigDTO;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 即时通讯消息渠道共用测试夹具，提供不安全 Webhook 测试地址和自动装配开关断言
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public final class ImMessageChannelTestSupport {

    private ImMessageChannelTestSupport() {
    }

    /**
     * 构造各即时通讯渠道共用的不安全群机器人 Webhook 测试地址集合，并可追加平台特有非法地址
     *
     * @param officialHost      允许的官方主机名
     * @param validPath         合法路径片段（以斜杠开头）
     * @param query             合法查询串（无查询串时传空串）
     * @param wrongOfficialPath 官方域名下不允许用于群机器人的路径
     * @param extraUnsafeUrls   额外需要验证拦截的平台特定非法地址
     * @return {@link List} 需要全部拦截的不安全地址列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static List<String> unsafeWebhookUrls(String officialHost, String validPath, String query,
                                                 String wrongOfficialPath, String... extraUnsafeUrls) {
        String safeQuery = StringUtils.defaultString(query);
        List<String> urls = new ArrayList<>(List.of(
            "http://" + officialHost + validPath + safeQuery,
            "https://127.0.0.1" + validPath + safeQuery,
            "https://169.254.169.254" + validPath + safeQuery,
            "https://169.254.169.254/latest/meta-data/",
            "https://" + officialHost + "@127.0.0.1" + validPath + safeQuery,
            "https://" + officialHost + ":8443" + validPath + safeQuery,
            "https://" + officialHost + ".evil.com" + validPath + safeQuery,
            "https://" + officialHost + wrongOfficialPath,
            "https://" + officialHost + "/" + validPath + safeQuery,
            "https://" + officialHost + validPath + "%2e%2e" + safeQuery,
            "https://" + officialHost + validPath + "%2f" + safeQuery,
            "https://" + officialHost + validPath + "/extra" + safeQuery,
            "https://" + officialHost + validPath + "/" + safeQuery
        ));
        if (extraUnsafeUrls != null) {
            Collections.addAll(urls, extraUnsafeUrls);
        }
        return List.copyOf(urls);
    }

    /**
     * 断言群机器人配置解析会拦截所有共用及平台特有的不安全 Webhook 地址
     *
     * @param officialHost      允许的官方主机名
     * @param validPath         合法路径片段（以斜杠开头）
     * @param query             合法查询串（无查询串时传空串）
     * @param wrongOfficialPath 官方域名下不允许用于群机器人的路径
     * @param configParser      待测渠道驱动配置解析函数
     * @param extraUnsafeUrls   额外需要验证拦截的平台特定非法地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static void assertUnsafeWebhooksBlocked(String officialHost, String validPath, String query,
                                                   String wrongOfficialPath,
                                                   Consumer<MessageChannelConfigDTO> configParser,
                                                   String... extraUnsafeUrls) {
        List<String> unsafeUrls = unsafeWebhookUrls(officialHost, validPath, query, wrongOfficialPath, extraUnsafeUrls);
        for (String unsafeUrl : unsafeUrls) {
            MessageChannelConfigDTO config = new MessageChannelConfigDTO(Map.of(
                "mode", "BOT",
                "webhookUrl", unsafeUrl
            ));
            assertThatThrownBy(() -> configParser.accept(config))
                .as("unsafe webhook url: %s", unsafeUrl)
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getMessageKey())
                .isEqualTo("message.channel.im.webhook-blocked");
        }
    }

    /**
     * 断言渠道自动装配仅在启用开关为 {@code true} 时注册对应 {@link MessageChannelDriver}
     *
     * @param autoConfigurationClass 自动装配类
     * @param enabledProperty        启用开关属性，格式如 {@code panova.plugins.xxx.enabled=true}
     * @param expectedProvider       期望注册的驱动标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static void assertAutoConfigurationRegistersDriverOnlyWhenEnabled(Class<?> autoConfigurationClass,
                                                                           String enabledProperty,
                                                                           String expectedProvider) {
        ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(autoConfigurationClass));

        runner.run(context -> assertThat(context).doesNotHaveBean(MessageChannelDriver.class));
        runner.withPropertyValues(enabledProperty)
            .run(context -> {
                assertThat(context).hasSingleBean(MessageChannelDriver.class);
                assertThat(context.getBean(MessageChannelDriver.class).provider()).isEqualTo(expectedProvider);
            });
    }
}
