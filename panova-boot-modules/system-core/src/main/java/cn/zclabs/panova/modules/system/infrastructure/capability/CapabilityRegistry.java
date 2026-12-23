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

package cn.zclabs.panova.modules.system.infrastructure.capability;

import cn.zclabs.panova.common.core.PluginCapability;
import cn.zclabs.panova.common.core.PluginDriver;
import cn.zclabs.panova.common.enums.EnumCapability;
import cn.zclabs.panova.infrastructure.contract.ContractEnumRegistry;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 运行时能力注册表，从当前 Spring 容器收集已装配的可选业务模块与已启用的技术插件标识
 * <p>
 * 仅暴露模块编码和插件标识，不读取、不缓存任何密钥、地址或配置参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@Component
@RequiredArgsConstructor
public class CapabilityRegistry {

    /**
     * 核心系统模块编码，作为基础能力不列入可选业务模块清单
     */
    private static final String SYSTEM_MODULE = "system";

    /**
     * 插件开关配置前缀
     */
    private static final String PLUGINS_PROPERTY_PREFIX = "panova.plugins.";

    /**
     * 识别业务模块实现类的包名，排除仅作契约的 {@code api} 包
     */
    private static final Pattern BUSINESS_MODULE_PACKAGE =
        Pattern.compile("^cn\\.zclabs\\.panova\\.modules\\.([^.]+)\\.(?!api(?:\\.|$)).*");

    private final ApplicationContext applicationContext;

    /**
     * 首次查询时采集并缓存容器能力快照
     */
    private volatile Snapshot cachedSnapshot;

    /**
     * 当前已装配的可选业务模块列表，按字典序排列
     *
     * @return {@link List} 可选业务模块编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public List<String> modules() {
        return snapshot().modules();
    }

    /**
     * 当前已启用的技术插件标识列表，按字典序排列
     *
     * @return {@link List} 技术插件标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public List<String> plugins() {
        return snapshot().plugins();
    }

    /**
     * 判断指定可选业务模块是否已装配
     *
     * @param module 业务模块编码，如 {@code workflow}
     * @return {@code boolean} 已装配时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public boolean hasModule(String module) {
        return StringUtils.isNotBlank(module) && snapshot().moduleSet().contains(module);
    }

    /**
     * 判断指定技术插件是否已启用
     *
     * @param plugin 插件标识，如 {@code workflow-engine-builtin}
     * @return {@code boolean} 已启用时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public boolean hasPlugin(String plugin) {
        return StringUtils.isNotBlank(plugin) && snapshot().pluginSet().contains(plugin);
    }

    /**
     * 共享枚举始终可用，业务专用的枚举只随所属模块或插件导出和初始化
     *
     * @param definition 枚举契约
     * @return {@code boolean} 当前部署是否提供这份契约
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public boolean providesEnum(ContractEnumRegistry.Definition definition) {
        EnumCapability owner = definition.enumType().getPackage().getAnnotation(EnumCapability.class);
        return owner == null || hasModule(owner.value()) || hasPlugin(owner.value());
    }

    /**
     * 读取或延迟构建容器能力快照
     *
     * @return {@link Snapshot} 能力快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private Snapshot snapshot() {
        Snapshot current = cachedSnapshot;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (cachedSnapshot == null) {
                cachedSnapshot = collectSnapshot();
            }
            return cachedSnapshot;
        }
    }

    /**
     * 从容器收集业务模块与插件标识
     *
     * @return {@link Snapshot} 不可变能力快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private Snapshot collectSnapshot() {
        Set<String> modules = collectModules();
        Set<String> plugins = collectPlugins();
        return new Snapshot(
            List.copyOf(modules),
            List.copyOf(plugins),
            Set.copyOf(modules),
            Set.copyOf(plugins));
    }

    /**
     * 扫描容器中的业务模块 Bean 定义，提取可选业务模块编码
     *
     * @return {@link Set} 按字典序排列的模块编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private Set<String> collectModules() {
        Set<String> modules = new TreeSet<>();
        for (String beanName : applicationContext.getBeanDefinitionNames()) {
            Class<?> beanType = applicationContext.getType(beanName, false);
            if (beanType == null) {
                continue;
            }
            String packageName = ClassUtils.getUserClass(beanType).getPackageName();
            Matcher matcher = BUSINESS_MODULE_PACKAGE.matcher(packageName);
            if (matcher.matches()) {
                String module = matcher.group(1);
                if (!SYSTEM_MODULE.equals(module)) {
                    modules.add(module);
                }
            }
        }
        return modules;
    }

    /**
     * 收集已启用插件的自动配置标识以及已注册的驱动标识
     *
     * @return {@link Set} 按字典序排列的插件标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private Set<String> collectPlugins() {
        Set<String> plugins = new TreeSet<>();

        // 1. 读取已装配插件自动配置类对应的开关前缀，统计按开关启用的技术插件
        for (String beanName : applicationContext.getBeanNamesForAnnotation(AutoConfiguration.class)) {
            ConditionalOnProperty condition = applicationContext.findAnnotationOnBean(
                beanName, ConditionalOnProperty.class);
            if (condition != null && condition.prefix().startsWith(PLUGINS_PROPERTY_PREFIX)) {
                String pluginId = condition.prefix().substring(PLUGINS_PROPERTY_PREFIX.length());
                if (StringUtils.isNotBlank(pluginId)) {
                    plugins.add(pluginId);
                }
            }
        }

        // 2. 补充容器中直接注册的驱动 Bean，兼容未走自动装配的测试场景
        applicationContext.getBeansOfType(PluginDriver.class).values().stream()
            .map(PluginDriver::pluginId)
            .filter(StringUtils::isNotBlank)
            .forEach(plugins::add);
        // 接口上的能力标识可由任一实现提供，前端无需认识具体引擎
        for (String name : applicationContext.getBeanNamesForAnnotation(PluginCapability.class)) {
            PluginCapability capability = applicationContext.findAnnotationOnBean(name, PluginCapability.class);
            if (capability != null) {
                plugins.add(capability.value());
            }
        }
        return plugins;
    }

    /**
     * 不可变能力快照
     *
     * @param modules   已装配的可选业务模块有序列表
     * @param plugins   已启用的技术插件有序列表
     * @param moduleSet 业务模块查找集合
     * @param pluginSet 技术插件查找集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private record Snapshot(List<String> modules, List<String> plugins,
                            Set<String> moduleSet, Set<String> pluginSet) {
    }
}
