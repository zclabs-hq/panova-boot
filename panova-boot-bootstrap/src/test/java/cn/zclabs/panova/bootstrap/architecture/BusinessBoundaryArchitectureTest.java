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

import cn.zclabs.panova.common.enums.ContractEnum;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.approval.SysApprovalApi;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaParameter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import io.swagger.v3.oas.annotations.media.Schema;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

/**
 * 校验所有业务模块的分层命名、Domain 依赖方向、common 纯基础层边界与 MapStruct 共享配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@ArchTag("archunit")
@AnalyzeClasses(packages = "cn.zclabs.panova", importOptions = ImportOption.DoNotIncludeTests.class)
class BusinessBoundaryArchitectureTest {

    /**
     * 应用服务方法不得使用仓储层查询前缀
     */
    @ArchTest
    static final ArchRule SERVICE_METHOD_NAMES = methods()
        .that().areDeclaredInClassesThat().resideInAPackage("..application.service..")
        .and().arePublic()
        .should(notStartWith("find|select|query", "Service"));

    /**
     * 仓储方法遵循领域查询和写入命名
     */
    @ArchTest
    static final ArchRule REPOSITORY_METHOD_NAMES = methods()
        .that().areDeclaredInClassesThat().resideInAPackage("..domain.repository..")
        .and().arePublic()
        .should(notStartWith("get|list|page|query|select", "Repository"));

    /**
     * Mapper 方法必须以 select、insert、update 或 delete 开头，继承自 BaseMapper 的方法不在此列
     */
    @ArchTest
    static final ArchRule MAPPER_METHOD_NAMES = methods()
        .that().areDeclaredInClassesThat().resideInAPackage("..persistence.mapper..")
        .and().areDeclaredInClassesThat().areInterfaces()
        .and().arePublic()
        .should(startWithSqlVerb());

    /**
     * 校验 Domain 仅引用仓储查询所需的 {@code application.dto} 下的 QueryDTO 和 {@code controller.vo} 下的 VO
     */
    @ArchTest
    static final ArchRule DOMAIN_APPLICATION_BOUNDARY = noClasses()
        .that().resideInAPackage("..domain..")
        .should().dependOnClassesThat(new DescribedPredicate<>("non read-model application or controller classes") {
            @Override
            public boolean test(JavaClass target) {
                String name = target.getPackageName() + ".";
                String outerName = target.getName().split("\\$")[0];
                boolean queryDto = name.contains(".application.dto.") && outerName.endsWith("QueryDTO");
                boolean view = name.contains(".controller.vo.") && outerName.endsWith("VO");
                boolean projectClass = name.startsWith("cn.zclabs.panova.");
                return projectClass && (name.contains(".application.") || name.contains(".controller.")) && !queryDto && !view;
            }
        });

    /** common 不引用 Spring 类型，因而也不能注册 Spring Bean */
    @ArchTest
    static final ArchRule COMMON_HAS_NO_SPRING = noClasses()
        .that().resideInAPackage("cn.zclabs.panova.common..")
        .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "cn.zclabs.panova.infrastructure..", "cn.zclabs.panova.modules..");

    /** 系统模块不依赖任何可选业务模块，跨模块读取数据经由 system-api 中的 SPI */
    @ArchTest
    static final ArchRule SYSTEM_DOES_NOT_DEPEND_ON_OTHER_MODULES = noClasses()
        .that().resideInAPackage("cn.zclabs.panova.modules.system..")
        .should().dependOnClassesThat(outsideCoreModules());

    /** 跨业务模块只能依赖对方的 api 包，严禁直接依赖对方的 core 实现 */
    @ArchTest
    static final ArchRule MODULES_ONLY_DEPEND_ON_OTHER_MODULE_API = classes()
        .that().resideInAPackage("cn.zclabs.panova.modules..")
        .should(notDependOnOtherModuleImplementation());

    /** 控制器只调用应用服务，不直接依赖仓储、Mapper、DO 或开启事务 */
    @ArchTest
    static final ArchRule CONTROLLERS_DO_NOT_DEPEND_ON_REPOSITORY_OR_MAPPER = noClasses()
        .that().resideInAPackage("..controller..")
        .and().resideOutsideOfPackage("..controller.vo..")
        .should().dependOnClassesThat().resideInAnyPackage("..domain.repository..", "..persistence.mapper..", "..persistence.dataobject..")
        .orShould().beAnnotatedWith(Transactional.class)
        .orShould().beAnnotatedWith(BizTransactional.class);

    /** 控制器方法不得标注事务注解 */
    @ArchTest
    static final ArchRule CONTROLLER_METHODS_ARE_NOT_TRANSACTIONAL = noMethods()
        .that().areDeclaredInClassesThat().resideInAPackage("..controller..")
        .should().beAnnotatedWith(Transactional.class)
        .orShould().beAnnotatedWith(BizTransactional.class);

    /** 应用层不直接注入 Mapper 或拼装条件构造器 */
    @ArchTest
    static final ArchRule APPLICATION_DOES_NOT_DEPEND_ON_MAPPER_OR_WRAPPERS = noClasses()
        .that().resideInAPackage("..application..")
        .should().dependOnClassesThat().resideInAPackage("..persistence.mapper..")
        .orShould().dependOnClassesThat().areAssignableTo(AbstractWrapper.class)
        .orShould().dependOnClassesThat().haveFullyQualifiedName(QueryConditions.class.getName())
        .orShould().dependOnClassesThat().haveFullyQualifiedName(UpdateConditions.class.getName())
        .orShould().dependOnClassesThat().haveFullyQualifiedName(Wrappers.class.getName());

    /** 领域实体不携带持久化注解与接口文档注解 */
    @ArchTest
    static final ArchRule DOMAIN_ENTITY_HAS_NO_PERSISTENCE_OR_WEB_ANNOTATIONS = noClasses()
        .that().resideInAPackage("..domain.entity..")
        .should().beAnnotatedWith(TableName.class)
        .orShould().beAnnotatedWith(Schema.class);

    /** 领域实体字段不携带持久化注解与接口文档注解 */
    @ArchTest
    static final ArchRule DOMAIN_ENTITY_FIELDS_HAVE_NO_PERSISTENCE_OR_WEB_ANNOTATIONS = noFields()
        .that().areDeclaredInClassesThat().resideInAPackage("..domain.entity..")
        .should().beAnnotatedWith(TableField.class)
        .orShould().beAnnotatedWith(TableId.class)
        .orShould().beAnnotatedWith(Version.class)
        .orShould().beAnnotatedWith(TableLogic.class)
        .orShould().beAnnotatedWith(Schema.class);

    /** Guard 只读不写库、不开事务 */
    @ArchTest
    static final ArchRule GUARDS_ARE_READ_ONLY_AND_NON_TRANSACTIONAL = noClasses()
        .that().resideInAPackage("..application.guard..")
        .should().beAnnotatedWith(Transactional.class)
        .orShould().beAnnotatedWith(BizTransactional.class)
        .orShould().dependOnClassesThat().resideInAPackage("..persistence.mapper..");

    /** Guard 方法不得标注事务注解 */
    @ArchTest
    static final ArchRule GUARD_METHODS_ARE_NON_TRANSACTIONAL = noMethods()
        .that().areDeclaredInClassesThat().resideInAPackage("..application.guard..")
        .should().beAnnotatedWith(Transactional.class)
        .orShould().beAnnotatedWith(BizTransactional.class);

    /** 仓储接口不暴露 DO、Mapper、条件构造器或 MyBatis-Plus 分页对象 */
    @ArchTest
    static final ArchRule REPOSITORY_INTERFACE_DOES_NOT_EXPOSE_PERSISTENCE_TYPES = methods()
        .that().areDeclaredInClassesThat().resideInAPackage("..domain.repository..")
        .and().areDeclaredInClassesThat().areInterfaces()
        .should(notExposePersistenceTypes());

    /** 业务模块禁止用 @Lazy 隐藏循环依赖 */
    @ArchTest
    static final ArchRule NO_LAZY_IN_BUSINESS_MODULES = fields()
        .that().areDeclaredInClassesThat().resideInAPackage("cn.zclabs.panova.modules..")
        .should().notBeAnnotatedWith(Lazy.class);

    /** 业务模块构造器参数禁止使用 @Lazy */
    @ArchTest
    static final ArchRule NO_LAZY_ON_MODULE_CONSTRUCTORS = classes()
        .that().resideInAPackage("cn.zclabs.panova.modules..")
        .should(haveNoLazyParameters());

    /** 禁止字段注入与方法 setter 注入，统一构造器注入 */
    @ArchTest
    static final ArchRule NO_FIELD_AUTOWIRED = noFields()
        .should().beAnnotatedWith(Autowired.class);

    /** 禁止方法上标注 @Autowired */
    @ArchTest
    static final ArchRule NO_METHOD_AUTOWIRED = noMethods()
        .should().beAnnotatedWith(Autowired.class);

    /** 业务模块与插件禁止使用 Spring @Scheduled，定时任务走 @PanovaJob */
    @ArchTest
    static final ArchRule NO_SCHEDULED_IN_MODULES_OR_PLUGINS = noMethods()
        .that().areDeclaredInClassesThat().resideInAnyPackage("cn.zclabs.panova.modules..", "cn.zclabs.panova.plugins..")
        .should().beAnnotatedWith(Scheduled.class);

    /** 直接标注 @Transactional 时必须显式声明 rollbackFor 包含 Exception 或 Throwable */
    @ArchTest
    static final ArchRule TRANSACTIONAL_MUST_ROLLBACK_ON_EXCEPTION = methods()
        .that().areAnnotatedWith(Transactional.class)
        .should(declareExceptionRollbackFor());

    /** 非工作流模块注入 SysApprovalApi 必须通过 ObjectProvider，保证移除工作流后仍可独立装配 */
    @ArchTest
    static final ArchRule FLOW_APPROVAL_API_INJECTED_VIA_OBJECT_PROVIDER = classes()
        .that().resideOutsideOfPackage("cn.zclabs.panova.modules.workflow..")
        .should(notHardInjectSysApprovalApi());

    /** 业务模块不再使用泛化后缀 Helper、Query（QueryDTO 允许）和单数 Util */
    @ArchTest
    static final ArchRule NO_FORBIDDEN_CLASS_SUFFIXES_IN_MODULES = noClasses()
        .that().resideInAPackage("cn.zclabs.panova.modules..")
        .should().haveSimpleNameEndingWith("Helper")
        .orShould().haveSimpleNameEndingWith("Query")
        .orShould().haveSimpleNameEndingWith("Util")
        .orShould().haveSimpleName("CommonUtils");

    /** 跨模块 API 实现统一命名为 XxxApiService */
    @ArchTest
    static final ArchRule API_SERVICE_NAMING = classes()
        .that().resideInAPackage("..application.service..")
        .and().areNotInterfaces()
        .should(followApiServiceNaming());

    /** 契约枚举不使用 Enum 后缀（job-bridge 调度枚举除外） */
    @ArchTest
    static final ArchRule CONTRACT_ENUM_NO_ENUM_SUFFIX = noClasses()
        .that().areAnnotatedWith(ContractEnum.class)
        .and().resideOutsideOfPackage("cn.zclabs.panova.plugins.job.scheduler.bridge..")
        .should().haveSimpleNameEndingWith("Enum");

    /** 插件内部的 MapStruct 转换器必须显式声明 componentModel = DEFAULT */
    @ArchTest
    static final ArchRule PLUGIN_MAPPERS_USE_DEFAULT_COMPONENT_MODEL = classes()
        .that().areAnnotatedWith(Mapper.class)
        .and().resideInAPackage("cn.zclabs.panova.plugins..")
        .should().beAnnotatedWith(mapperWithComponentModel(MappingConstants.ComponentModel.DEFAULT));

    /** 仓储实现使用 QueryConditions / UpdateConditions，不直接调用 Wrappers */
    @ArchTest
    static final ArchRule REPOSITORY_IMPL_NO_RAW_WRAPPERS = noClasses()
        .that().resideInAPackage("..persistence.repository..")
        .should().dependOnClassesThat().haveFullyQualifiedName(Wrappers.class.getName());

    /** 部分更新的 @MappingTarget 方法必须声明 @BeanMapping(ignoreByDefault = true)，历史全字段更新例外除外 */
    @ArchTest
    static final ArchRule MAPPING_TARGET_REQUIRES_IGNORE_BY_DEFAULT = methods()
        .that().areDeclaredInClassesThat().areAnnotatedWith(Mapper.class)
        .and().areDeclaredInClassesThat().resideInAPackage("cn.zclabs.panova..")
        .should(useIgnoreByDefaultOnMappingTarget());

    /** 主仓库严禁依赖 com.xxl..（GPL-3.0 调度代码已彻底剥离至独立仓库 panova-job-server） */
    @ArchTest
    static final ArchRule NO_XXL_DEPENDENCIES = noClasses()
        .should().dependOnClassesThat().resideInAPackage("com.xxl..");

    /** MapStruct 转换器都引用共享配置，漏映射和类型不匹配在编译期报错；插件在此基础上只把组件模型改为 DEFAULT */
    @ArchTest
    static final ArchRule MAPSTRUCT_SHARED_CONFIG = classes()
        .that().areAnnotatedWith(Mapper.class)
        .should().beAnnotatedWith(mapperConfiguredBy(MapStructConfiguration.class));

    /**
     * 只检查项目 Mapper 接口上声明的方法，跳过 BaseMapper 继承方法
     *
     * @return {@link ArchCondition} 要求方法名以 select、insert、update 或 delete 开头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static ArchCondition<JavaMethod> startWithSqlVerb() {
        Pattern pattern = Pattern.compile("^(?:select|insert|update|delete)(?:[A-Z].*)?$");
        return new ArchCondition<>("start with select, insert, update, or delete") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                if (!method.getOwner().getPackageName().contains("persistence.mapper")) {
                    return;
                }
                if (!pattern.matcher(method.getName()).matches()) {
                    events.add(SimpleConditionEvent.violated(method,
                        "Mapper method %s must start with select, insert, update, or delete"
                            .formatted(method.getFullName())));
                }
            }
        };
    }

    /**
     * 匹配引用指定共享配置的 {@code @Mapper}
     *
     * @param configType 共享配置接口
     * @return {@link DescribedPredicate} 注解的 config 等于共享配置时成立
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static DescribedPredicate<JavaAnnotation<?>> mapperConfiguredBy(Class<?> configType) {
        return new DescribedPredicate<>("@Mapper(config = %s.class)".formatted(configType.getSimpleName())) {
            @Override
            public boolean test(JavaAnnotation<?> annotation) {
                return annotation.getRawType().isEquivalentTo(Mapper.class)
                    && annotation.get("config")
                        .filter(JavaClass.class::isInstance)
                        .map(config -> ((JavaClass) config).isEquivalentTo(configType))
                        .orElse(false);
            }
        };
    }

    /**
     * 创建方法前缀检查条件
     *
     * @param prefixes 禁止的前缀
     * @param layer     分层名称
     * @return {@link ArchCondition} ArchUnit 检查条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static ArchCondition<JavaMethod> notStartWith(String prefixes, String layer) {
        Pattern pattern = Pattern.compile("^(?:%s)(?:[A-Z].*|$)".formatted(prefixes));
        return new ArchCondition<>("use the %s method vocabulary".formatted(layer)) {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                if (pattern.matcher(method.getName()).matches()) {
                    events.add(SimpleConditionEvent.violated(method,
                        "%s method %s uses a forbidden prefix".formatted(layer, method.getFullName())));
                }
            }
        };
    }

    private static DescribedPredicate<JavaClass> outsideCoreModules() {
        Pattern modulePattern = Pattern.compile("^cn\\.zclabs\\.panova\\.modules\\.([^.]+)(?:\\..*)?$");
        Set<String> coreModules = Set.of("system", "log");
        return DescribedPredicate.describe("optional business module classes", javaClass -> {
            Matcher matcher = modulePattern.matcher(javaClass.getPackageName());
            return matcher.matches() && !coreModules.contains(matcher.group(1));
        });
    }

    private static ArchCondition<JavaClass> notDependOnOtherModuleImplementation() {
        Pattern modulePattern = Pattern.compile("^cn\\.zclabs\\.panova\\.modules\\.([^.]+)(?:\\.([^.]+))?(?:\\..*)?$");
        return new ArchCondition<>("only depend on other business modules via their api package") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                Matcher sourceMatcher = modulePattern.matcher(javaClass.getPackageName());
                if (!sourceMatcher.matches()) {
                    return;
                }
                String ownModule = sourceMatcher.group(1);
                for (Dependency dependency : javaClass.getDirectDependenciesFromSelf()) {
                    Matcher targetMatcher = modulePattern.matcher(dependency.getTargetClass().getPackageName());
                    if (targetMatcher.matches()) {
                        String targetModule = targetMatcher.group(1);
                        String segment = targetMatcher.group(2);
                        if (!Objects.equals(ownModule, targetModule) && !"api".equals(segment)) {
                            events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription()));
                        }
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaMethod> notExposePersistenceTypes() {
        return new ArchCondition<>("not expose DO, Mapper, Wrapper, or IPage types") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                if (isPersistenceType(method.getRawReturnType())) {
                    events.add(SimpleConditionEvent.violated(method,
                        "%s exposes persistence return type %s".formatted(method.getFullName(), method.getRawReturnType().getName())));
                }
                for (JavaClass paramType : method.getRawParameterTypes()) {
                    if (isPersistenceType(paramType)) {
                        events.add(SimpleConditionEvent.violated(method,
                            "%s accepts persistence parameter type %s".formatted(method.getFullName(), paramType.getName())));
                    }
                }
            }
        };
    }

    private static boolean isPersistenceType(JavaClass type) {
        String pkg = type.getPackageName();
        return pkg.contains(".persistence.dataobject")
            || pkg.contains(".persistence.mapper")
            || pkg.startsWith("com.baomidou.mybatisplus.core.conditions")
            || type.isEquivalentTo(IPage.class);
    }

    private static ArchCondition<JavaClass> haveNoLazyParameters() {
        return new ArchCondition<>("not annotate parameters with @Lazy") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                for (JavaConstructor constructor : javaClass.getConstructors()) {
                    for (JavaParameter param : constructor.getParameters()) {
                        if (param.isAnnotatedWith(Lazy.class)) {
                            events.add(SimpleConditionEvent.violated(param,
                                "%s has @Lazy constructor parameter".formatted(constructor.getFullName())));
                        }
                    }
                }
                for (JavaMethod method : javaClass.getMethods()) {
                    for (JavaParameter param : method.getParameters()) {
                        if (param.isAnnotatedWith(Lazy.class)) {
                            events.add(SimpleConditionEvent.violated(param,
                                "%s has @Lazy method parameter".formatted(method.getFullName())));
                        }
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaMethod> declareExceptionRollbackFor() {
        return new ArchCondition<>("declare rollbackFor including Exception.class or Throwable.class") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                Transactional tx = method.getAnnotationOfType(Transactional.class);
                boolean ok = Arrays.stream(tx.rollbackFor())
                    .anyMatch(clazz -> clazz == Exception.class || clazz == Throwable.class);
                if (!ok) {
                    events.add(SimpleConditionEvent.violated(method,
                        "%s uses @Transactional without rollbackFor = Exception.class".formatted(method.getFullName())));
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notHardInjectSysApprovalApi() {
        return new ArchCondition<>("inject SysApprovalApi via ObjectProvider rather than directly") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                for (JavaField field : javaClass.getFields()) {
                    if (field.getRawType().isEquivalentTo(SysApprovalApi.class)) {
                        events.add(SimpleConditionEvent.violated(field,
                            "%s hard-injects SysApprovalApi field".formatted(field.getFullName())));
                    }
                }
                for (JavaConstructor constructor : javaClass.getConstructors()) {
                    for (JavaParameter param : constructor.getParameters()) {
                        if (param.getRawType().isEquivalentTo(SysApprovalApi.class)) {
                            events.add(SimpleConditionEvent.violated(param,
                                "%s hard-injects SysApprovalApi in constructor".formatted(constructor.getFullName())));
                        }
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> followApiServiceNaming() {
        return new ArchCondition<>("end with ApiService when implementing a *Api interface") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                if (javaClass.getModifiers().contains(JavaModifier.ABSTRACT) || !javaClass.isTopLevelClass()) {
                    return;
                }
                boolean implementsApi = javaClass.getRawInterfaces().stream()
                    .anyMatch(iface -> iface.getSimpleName().endsWith("Api"));
                if (implementsApi && !javaClass.getSimpleName().endsWith("ApiService")) {
                    events.add(SimpleConditionEvent.violated(javaClass,
                        "%s implements an *Api interface without ApiService suffix".formatted(javaClass.getName())));
                }
            }
        };
    }

    private static DescribedPredicate<JavaAnnotation<?>> mapperWithComponentModel(String model) {
        return new DescribedPredicate<>("@Mapper(componentModel = \"%s\")".formatted(model)) {
            @Override
            public boolean test(JavaAnnotation<?> annotation) {
                return annotation.getRawType().isEquivalentTo(Mapper.class)
                    && annotation.get("componentModel")
                        .filter(String.class::isInstance)
                        .map(model::equals)
                        .orElse(false);
            }
        };
    }

    private static ArchCondition<JavaMethod> useIgnoreByDefaultOnMappingTarget() {
        Set<String> legacyExceptions = Set.of(
            "SysCodeRuleAssembler#updateEntity"
        );
        return new ArchCondition<>("declare @BeanMapping(ignoreByDefault = true) when using @MappingTarget") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                boolean hasTarget = method.getParameters().stream()
                    .anyMatch(param -> param.isAnnotatedWith(MappingTarget.class));
                if (!hasTarget || legacyExceptions.contains(method.getOwner().getSimpleName() + "#" + method.getName())) {
                    return;
                }
                boolean hasIgnoreByDefault = method.tryGetAnnotationOfType(BeanMapping.class)
                    .map(BeanMapping::ignoreByDefault)
                    .orElse(false);
                if (!hasIgnoreByDefault) {
                    events.add(SimpleConditionEvent.violated(method,
                        "%s uses @MappingTarget without @BeanMapping(ignoreByDefault = true)".formatted(method.getFullName())));
                }
            }
        };
    }
}
