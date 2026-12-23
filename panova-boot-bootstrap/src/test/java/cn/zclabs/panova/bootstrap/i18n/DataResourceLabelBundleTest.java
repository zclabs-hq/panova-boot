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

package cn.zclabs.panova.bootstrap.i18n;

import cn.zclabs.panova.infrastructure.datascope.DataScopeTable;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceProvider;
import cn.zclabs.panova.infrastructure.i18n.TestMessageBundles;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.core.type.filter.AssignableTypeFilter;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 每个数据资源的展示名称键都要在中英文消息文件中提供文案，避免角色授权页显示原始键
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
class DataResourceLabelBundleTest {

    /** 扫描的业务代码包 */
    private static final String[] BASE_PACKAGES = {"cn.zclabs.panova.modules", "cn.zclabs.panova.plugins"};

    @Test
    void everyLabelKeyHasChineseAndEnglishText() throws IOException {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(DataScopeTable.class));
        Stream<String> tableKeys = Stream.of(BASE_PACKAGES)
            .flatMap(base -> scanner.findCandidateComponents(base).stream())
            .map(BeanDefinition::getBeanClassName)
            .map(DataResourceLabelBundleTest::loadClass)
            .filter(type -> !type.getProtectionDomain().getCodeSource().getLocation().getPath().contains("/test/"))
            .map(type -> type.getAnnotation(DataScopeTable.class).labelKey());

        var providerScanner = new ClassPathScanningCandidateComponentProvider(false);
        providerScanner.addIncludeFilter(new AssignableTypeFilter(DataResourceProvider.class));
        Stream<String> externalKeys = Stream.of(BASE_PACKAGES)
            .flatMap(base -> providerScanner.findCandidateComponents(base).stream())
            .map(BeanDefinition::getBeanClassName)
            .map(DataResourceLabelBundleTest::loadClass)
            .filter(type -> !type.getProtectionDomain().getCodeSource().getLocation().getPath().contains("/test/"))
            .map(DataResourceLabelBundleTest::instantiateProvider)
            .flatMap(provider -> provider.provide().stream())
            .map(DataResourceMetadata::labelKey);

        List<String> keys = Stream.concat(tableKeys, externalKeys)
            .distinct()
            .toList();

        assertThat(keys).isNotEmpty().allMatch(key -> key.startsWith("data-resource."));
        for (Locale locale : List.of(Locale.SIMPLIFIED_CHINESE, Locale.US)) {
            Set<String> availableKeys = TestMessageBundles.businessMessages(Locale.US.equals(locale)).stringPropertyNames();
            assertThat(keys).as("locale=%s", locale).allMatch(availableKeys::contains);
        }
        assertThat(ResourceBundle.getBundle("i18n.sales-core-messages", Locale.US).getString("data-resource.sales.order"))
            .isEqualTo("Sales orders");
        assertThat(ResourceBundle.getBundle("i18n.job-bridge-messages", Locale.US).getString("data-resource.job.executor"))
            .isEqualTo("Executors");
    }

    private static DataResourceProvider instantiateProvider(Class<?> type) {
        try {
            return (DataResourceProvider) type.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("无法实例化外部数据资源提供方：%s".formatted(type.getName()), ex);
        }
    }

    private static Class<?> loadClass(String name) {
        try {
            return Class.forName(name, false, DataResourceLabelBundleTest.class.getClassLoader());
        } catch (ClassNotFoundException ex) {
            throw new IllegalStateException("无法加载类：%s".formatted(name), ex);
        }
    }
}
