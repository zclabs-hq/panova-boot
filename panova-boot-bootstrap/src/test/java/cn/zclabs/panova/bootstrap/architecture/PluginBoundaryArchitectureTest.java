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

package cn.zclabs.panova.bootstrap.architecture;

import cn.zclabs.panova.common.constants.Chars;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 校验插件与业务模块的依赖边界，按插件包名识别 API 和实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@ArchTag("archunit")
@AnalyzeClasses(packages = "cn.zclabs.panova", importOptions = ImportOption.DoNotIncludeTests.class)
class PluginBoundaryArchitectureTest {

    /**
     * 插件包名，第一组为能力（如 {@code file.storage}），第二组为 {@code api} 或实现名（如 {@code s3}）
     */
    private static final Pattern PLUGIN_PACKAGE = Pattern.compile("^cn\\.zclabs\\.panova\\.plugins\\.([^.]+\\.[^.]+)\\.([^.]+)(?:\\..*)?$");

    /**
     * 插件 API 包的名称段
     */
    private static final String API_SEGMENT = "api";

    /**
     * 任务调度桥接插件包匹配模式（唯一允许引用 system-api 的代理插件）
     */
    private static final String JOB_BRIDGE_PACKAGE = "cn.zclabs.panova.plugins.job.scheduler.bridge..";

    /**
     * 实现插件只能通过自动配置入口装配组件
     */
    @ArchTest
    static final ArchRule PLUGIN_COMPONENTS_ARE_REGISTERED_ONLY_BY_AUTO_CONFIGURATION = classes()
        .that(pluginImplementation())
        .and().areNotAnnotatedWith(AutoConfiguration.class)
        .should().notBeAnnotatedWith(Component.class)
        .andShould().notBeMetaAnnotatedWith(Component.class);

    /**
     * 插件 API 不依赖基础设施、业务模块或任何插件实现
     */
    @ArchTest
    static final ArchRule API_DOES_NOT_DEPEND_ON_INFRA_OR_IMPL = noClasses()
        .that(pluginApi())
        .should().dependOnClassesThat().resideInAnyPackage("cn.zclabs.panova.infrastructure..", "cn.zclabs.panova.modules..")
        .orShould().dependOnClassesThat(pluginImplementation());

    /**
     * 除 job-bridge 外，插件实现不依赖任何业务模块
     */
    @ArchTest
    static final ArchRule IMPL_DOES_NOT_DEPEND_ON_BUSINESS = noClasses()
        .that(pluginImplementation())
        .and().resideOutsideOfPackage(JOB_BRIDGE_PACKAGE)
        .should().dependOnClassesThat().resideInAPackage("cn.zclabs.panova.modules..");

    /**
     * job-bridge 仅允许通过 system-api 发送告警消息，严禁依赖任何业务核心包或其他模块
     */
    @ArchTest
    static final ArchRule JOB_BRIDGE_ONLY_DEPENDS_ON_SYSTEM_API = noClasses()
        .that().resideInAPackage(JOB_BRIDGE_PACKAGE)
        .should().dependOnClassesThat(new DescribedPredicate<>("business module classes outside system-api") {
            @Override
            public boolean test(JavaClass target) {
                String pkg = target.getPackageName();
                return pkg.startsWith("cn.zclabs.panova.modules.")
                    && !"cn.zclabs.panova.modules.system.api".equals(pkg)
                    && !pkg.startsWith("cn.zclabs.panova.modules.system.api.");
            }
        });

    /**
     * 插件实现之间不互相依赖，同一实现包内的引用不受限
     */
    @ArchTest
    static final ArchRule IMPLS_DO_NOT_DEPEND_ON_EACH_OTHER = classes()
        .that(pluginImplementation())
        .should(notDependOnOtherPluginImplementations());

    /**
     * 公共模块和业务模块通过插件 API 使用插件能力，不直接依赖实现插件
     */
    @ArchTest
    static final ArchRule CORE_DOES_NOT_DEPEND_ON_IMPL = noClasses()
        .that().resideInAnyPackage("cn.zclabs.panova.infrastructure..", "cn.zclabs.panova.common..", "cn.zclabs.panova.modules..")
        .should().dependOnClassesThat(pluginImplementation());

    /**
     * IP 归属地插件的 API 和实现都不依赖日志插件
     */
    @ArchTest
    static final ArchRule IP_DOES_NOT_DEPEND_ON_LOG = noClasses()
        .that().resideInAPackage("cn.zclabs.panova.plugins.ip.region..")
        .should().dependOnClassesThat().resideInAPackage("cn.zclabs.panova.plugins.log..");

    /**
     * 消息渠道实现不依赖基础设施
     */
    @ArchTest
    static final ArchRule MESSAGE_CHANNEL_IMPL_DOES_NOT_DEPEND_ON_INFRA = noClasses()
        .that(pluginImplementation())
        .and().resideInAPackage("cn.zclabs.panova.plugins.message.channel..")
        .should().dependOnClassesThat().resideInAPackage("cn.zclabs.panova.infrastructure..");

    /**
     * 匹配插件 API 包内的类
     *
     * @return {@link DescribedPredicate} 类位于 {@code cn.zclabs.panova.plugins.{能力}.api} 下时成立
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static DescribedPredicate<JavaClass> pluginApi() {
        return DescribedPredicate.describe("reside in a plugin API package",
            javaClass -> API_SEGMENT.equals(pluginSegment(javaClass)));
    }

    /**
     * 匹配插件实现包内的类
     *
     * @return {@link DescribedPredicate} 类位于插件包且不在 {@code api} 下时成立
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static DescribedPredicate<JavaClass> pluginImplementation() {
        return DescribedPredicate.describe("reside in a plugin implementation package",
            javaClass -> implementationKey(javaClass) != null);
    }

    /**
     * 检查插件实现只依赖自身实现包内的其他实现类
     *
     * @return {@link ArchCondition} 依赖其他插件实现时违规
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static ArchCondition<JavaClass> notDependOnOtherPluginImplementations() {
        return new ArchCondition<>("not depend on other plugin implementations") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                String ownKey = implementationKey(javaClass);
                for (Dependency dependency : javaClass.getDirectDependenciesFromSelf()) {
                    String targetKey = implementationKey(dependency.getTargetClass());
                    if (targetKey != null && !Objects.equals(ownKey, targetKey)) {
                        events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription()));
                    }
                }
            }
        };
    }

    /**
     * 取插件实现的标识，由能力和实现名组成，如 {@code file.storage.s3}
     *
     * @param javaClass 待识别的类
     * @return {@link String} 实现标识；不在插件实现包内时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static String implementationKey(JavaClass javaClass) {
        Matcher matcher = PLUGIN_PACKAGE.matcher(javaClass.getPackageName());
        if (!matcher.matches() || API_SEGMENT.equals(matcher.group(2))) {
            return null;
        }
        return String.join(Chars.DOT, matcher.group(1), matcher.group(2));
    }

    /**
     * 取插件包名中能力之后的一段
     *
     * @param javaClass 待识别的类
     * @return {@link String} {@code api} 或实现名；不在插件包内时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static String pluginSegment(JavaClass javaClass) {
        Matcher matcher = PLUGIN_PACKAGE.matcher(javaClass.getPackageName());
        return matcher.matches() ? matcher.group(2) : null;
    }
}
