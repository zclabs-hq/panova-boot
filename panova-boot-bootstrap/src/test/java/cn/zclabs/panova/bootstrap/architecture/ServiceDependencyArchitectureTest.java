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

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaParameterizedType;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.beans.factory.ObjectProvider;

import java.util.*;
import java.util.stream.Collectors;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 校验所有业务模块的应用层依赖：不使用 application.query 包，应用服务之间的构造器依赖不形成循环
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@ArchTag("archunit")
@AnalyzeClasses(packages = "cn.zclabs.panova.modules", importOptions = ImportOption.DoNotIncludeTests.class)
class ServiceDependencyArchitectureTest {

    /**
     * 只读查询直接使用仓储，复用业务规则调用对应 Service，不再建立 Query 组件
     */
    @ArchTest
    static final ArchRule NO_QUERY_PACKAGE = noClasses()
        .should().resideInAPackage("..application.query..")
        .because("模块内读取直接使用仓储，复用业务规则时调用对应 Service");

    /**
     * 应用服务之间的构造器依赖不能形成直接或间接循环
     *
     * @param classes 已导入的类
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    @ArchTest
    static void servicesHaveNoConstructorCycles(JavaClasses classes) {
        Map<JavaClass, Set<JavaClass>> graph = buildServiceGraph(classes);
        Set<String> cycles = new TreeSet<>();
        Set<JavaClass> finished = new HashSet<>();
        for (JavaClass service : graph.keySet()) {
            collectCycles(service, graph, new ArrayDeque<>(), new HashSet<>(), finished, cycles);
        }
        if (!cycles.isEmpty()) {
            throw new AssertionError("应用服务存在构造器循环依赖：%n%s".formatted(String.join("%n".formatted(), cycles)));
        }
    }

    /**
     * 按构造器建立服务依赖图，接口映射到同包实现，{@code ObjectProvider<T>} 计入 {@code T}
     *
     * @param classes 已导入的类
     * @return {@link Map} 服务到其直接依赖服务的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static Map<JavaClass, Set<JavaClass>> buildServiceGraph(JavaClasses classes) {
        List<JavaClass> services = classes.stream()
            .filter(javaClass -> javaClass.getPackage().getName().contains(".application.service"))
            .filter(javaClass -> !javaClass.isInterface() && javaClass.isTopLevelClass())
            .filter(javaClass -> !javaClass.getModifiers().contains(JavaModifier.ABSTRACT))
            .toList();
        Map<JavaClass, Set<JavaClass>> graph = new LinkedHashMap<>();
        for (JavaClass service : services) {
            Set<JavaClass> dependencies = new LinkedHashSet<>();
            for (JavaConstructor constructor : service.getConstructors()) {
                for (JavaType parameter : constructor.getParameterTypes()) {
                    for (JavaClass dependencyType : dependencyTypes(parameter)) {
                        services.stream().filter(candidate -> candidate.isAssignableTo(dependencyType.getName()))
                            .filter(candidate -> !candidate.equals(service))
                            .forEach(dependencies::add);
                    }
                }
            }
            graph.put(service, dependencies);
        }
        return graph;
    }

    /**
     * 取出构造器参数实际依赖的类型；{@code ObjectProvider<T>} 除擦除后的类型外再计入 {@code T}
     *
     * @param parameter 构造器参数类型
     * @return {@link List} 参与建图的类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static List<JavaClass> dependencyTypes(JavaType parameter) {
        JavaClass raw = parameter.toErasure();
        if (raw.isEquivalentTo(ObjectProvider.class) && parameter instanceof JavaParameterizedType parameterized) {
            List<JavaClass> types = new ArrayList<>();
            types.add(raw);
            parameterized.getActualTypeArguments().forEach(argument -> types.add(argument.toErasure()));
            return types;
        }
        return List.of(raw);
    }

    /**
     * 深度优先遍历，遇到仍在当前路径上的服务即记录一条循环路径
     *
     * @param service  当前服务
     * @param graph    依赖图
     * @param path     当前路径
     * @param onPath   当前路径上的服务
     * @param finished 已遍历完的服务
     * @param cycles   发现的循环路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static void collectCycles(JavaClass service, Map<JavaClass, Set<JavaClass>> graph, Deque<JavaClass> path,
                                      Set<JavaClass> onPath, Set<JavaClass> finished, Set<String> cycles) {
        if (finished.contains(service)) {
            return;
        }
        path.addLast(service);
        onPath.add(service);
        for (JavaClass dependency : graph.getOrDefault(service, Set.of())) {
            if (onPath.contains(dependency)) {
                List<JavaClass> current = new ArrayList<>(path);
                List<JavaClass> cycle = new ArrayList<>(current.subList(current.indexOf(dependency), current.size()));
                cycle.add(dependency);
                cycles.add(cycle.stream().map(JavaClass::getSimpleName).collect(Collectors.joining(" → ")));
            } else {
                collectCycles(dependency, graph, path, onPath, finished, cycles);
            }
        }
        path.removeLast();
        onPath.remove(service);
        finished.add(service);
    }
}
