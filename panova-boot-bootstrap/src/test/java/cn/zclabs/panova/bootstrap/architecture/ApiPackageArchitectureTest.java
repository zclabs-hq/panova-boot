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

import com.google.common.base.Splitter;
import cn.zclabs.panova.common.constants.Chars;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

/**
 * 校验业务 api 与插件 api 的分包和命名：功能包根目录放调用入口，{@code spi} 放接入契约，{@code dto} 放出入参，枚举集中在 {@code api.enums}
 * <p>
 * 规则说明见 docs/conventions/architecture.md 的业务包结构一节
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@ArchTag("archunit")
@AnalyzeClasses(packages = "cn.zclabs.panova", importOptions = ImportOption.DoNotIncludeTests.class)
class ApiPackageArchitectureTest {

    /**
     * api 包名，第一组为模块前缀（业务为 {@code cn.zclabs.panova.modules.{name}}，插件为 {@code cn.zclabs.panova.plugins.{能力}}），第二组为 {@code api} 之后的包段
     */
    private static final Pattern API_PACKAGE =
        Pattern.compile("^(cn\\.zclabs\\.panova\\.modules\\.[^.]+|cn\\.zclabs\\.panova\\.plugins\\.[^.]+\\.[^.]+)\\.api((?:\\.[^.]+)*)$");

    /**
     * 业务 api 的包名前缀，用于区分只有插件 api 才能使用的 {@code support} 包
     */
    private static final String BUSINESS_PREFIX = "cn.zclabs.panova.modules.";

    /**
     * 出入参所在的包段
     */
    private static final String DTO = "dto";

    /**
     * 接入契约所在的包段
     */
    private static final String SPI = "spi";

    /**
     * 枚举所在的包段，只能紧跟在 {@code api} 之后
     */
    private static final String ENUMS = "enums";

    /**
     * 插件实现共用工具所在的包段，业务 api 不使用
     */
    private static final String SUPPORT = "support";

    /**
     * 按类型命名、已经统一并入 dto、spi、enums 或功能包根目录的包段，不再出现
     */
    private static final Set<String> TYPE_SEGMENTS = Set.of("model", "event", "query", "annotation", "constants",
        "issue", "vo", "entity", "exception", "command", "record", "listener");

    /**
     * 拆分包名的分隔器
     */
    private static final Splitter PACKAGE_SPLITTER = Splitter.on(Chars.DOT).omitEmptyStrings();

    /**
     * dto 包里的类型以 DTO 结尾
     */
    @ArchTest
    static final ArchRule DTO_PACKAGE_TYPES_END_WITH_DTO = classes()
        .that(apiTypes())
        .and().resideInAPackage("..dto")
        .should().haveSimpleNameEndingWith("DTO");

    /**
     * 以 DTO 结尾的类型只放在 dto 包
     */
    @ArchTest
    static final ArchRule DTO_SUFFIX_ONLY_IN_DTO_PACKAGE = classes()
        .that(apiTypes())
        .and().haveSimpleNameEndingWith("DTO")
        .should().resideInAPackage("..dto");

    /**
     * 枚举都放在 api 根下的 enums 包，不分是否导出给前端
     */
    @ArchTest
    static final ArchRule ENUMS_ONLY_IN_API_ENUMS = classes()
        .that(apiTypes())
        .and().areEnums()
        .should().resideInAPackage("..api.enums");

    /**
     * record 只能是出入参或登记类型，放在 dto 或 spi 包，不放功能包根目录
     */
    @ArchTest
    static final ArchRule RECORDS_ONLY_IN_DTO_OR_SPI = classes()
        .that(apiTypes())
        .and(records())
        .should().resideInAnyPackage("..dto", "..spi");

    /**
     * 回调注解属于接入契约，放在 spi 包
     */
    @ArchTest
    static final ArchRule ANNOTATIONS_ONLY_IN_SPI = classes()
        .that(apiTypes())
        .and().areAnnotations()
        .should().resideInAPackage("..spi");

    /**
     * api 包下只按功能分包，类型包只有 dto、spi、enums 和插件的 support
     */
    @ArchTest
    static final ArchRule PACKAGES_SPLIT_BY_FEATURE = classes()
        .that(apiTypes())
        .should(resideInFeatureOrKindPackage());

    /**
     * 匹配业务 api 与插件 api 中的顶层类型，嵌套类型随外层类型检查
     *
     * @return {@link DescribedPredicate} 类型是 api 包下的顶层类型时成立
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static DescribedPredicate<JavaClass> apiTypes() {
        return DescribedPredicate.describe("are top-level types in an api package",
            javaClass -> javaClass.isTopLevelClass()
                && !"package-info".equals(javaClass.getSimpleName())
                && API_PACKAGE.matcher(javaClass.getPackageName()).matches());
    }

    /**
     * 匹配 record 类型
     *
     * @return {@link DescribedPredicate} 类型是 record 时成立
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static DescribedPredicate<JavaClass> records() {
        return DescribedPredicate.describe("are records", JavaClass::isRecord);
    }

    /**
     * 检查 api 之后的包段：dto、spi 只能是最后一段，enums 只能紧跟 api，support 只用于插件，其余按类型命名的包段一律不用
     *
     * @return {@link ArchCondition} 包段不符合上述规则时违规
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static ArchCondition<JavaClass> resideInFeatureOrKindPackage() {
        return new ArchCondition<>("reside in a feature package or its dto/spi package, api.enums or a plugin support package") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                Matcher matcher = API_PACKAGE.matcher(javaClass.getPackageName());
                if (!matcher.matches()) {
                    return;
                }
                List<String> segments = PACKAGE_SPLITTER.splitToList(matcher.group(2));
                String reason = violation(segments, javaClass.getPackageName().startsWith(BUSINESS_PREFIX));
                if (reason != null) {
                    events.add(SimpleConditionEvent.violated(javaClass,
                        "%s 位于 %s：%s".formatted(javaClass.getName(), javaClass.getPackageName(), reason)));
                }
            }
        };
    }

    /**
     * 找出包段中第一处不符合规则的地方
     *
     * @param segments api 之后的包段
     * @param business 是否为业务 api
     * @return {@link String} 违规原因；没有违规时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static String violation(List<String> segments, boolean business) {
        for (int i = 0; i < segments.size(); i++) {
            String segment = segments.get(i);
            boolean last = i == segments.size() - 1;
            if (TYPE_SEGMENTS.contains(segment)) {
                return "不按类型建 %s 包，按用途放进 dto、spi、enums 或功能包根目录".formatted(segment);
            }
            if ((DTO.equals(segment) || SPI.equals(segment)) && !last) {
                return "%s 包下不再分子包".formatted(segment);
            }
            if (ENUMS.equals(segment) && segments.size() != 1) {
                return "枚举只放在 api 根下的 enums 包";
            }
            if (SUPPORT.equals(segment) && (business || !last || i != 0)) {
                return "support 包只用于插件 api，且紧跟 api";
            }
        }
        return null;
    }
}
