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

package cn.zclabs.panova.plugins.job.scheduler.bridge.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

/**
 * 在容器单例装配完成后将 {@code job-bridge} 各控制器上的 POST 映射显式注册到 Spring MVC
 * <p>
 * 插件实现类遵循架构规范不标注 {@code @Controller} 或 {@code @RestController}，
 * 而是由自动装配创建代理 Bean 后经本类逐个挂载端点映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@RequiredArgsConstructor
public class JobBridgeHandlerMappingRegistrar implements SmartInitializingSingleton {

    /**
     * Spring MVC 请求映射处理器
     */
    private final RequestMappingHandlerMapping handlerMapping;

    /**
     * 需要注册路由映射的桥接控制器 Bean 列表
     */
    private final List<Object> controllers;

    /**
     * 扫描每个控制器目标类上的 {@link PostMapping} 方法并注册到 {@link RequestMappingHandlerMapping}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Override
    public void afterSingletonsInstantiated() {
        for (Object controller : controllers) {
            Class<?> targetType = AopUtils.getTargetClass(controller);
            Map<Method, PostMapping> mappings = MethodIntrospector.selectMethods(
                targetType,
                (MethodIntrospector.MetadataLookup<PostMapping>) method ->
                    AnnotatedElementUtils.findMergedAnnotation(method, PostMapping.class));
            mappings.forEach((method, postMapping) -> registerPostMapping(controller, method, postMapping));
        }
    }

    /**
     * 注册单个 POST 接口映射，若对应键值已存在则跳过，避免重复注册冲突
     *
     * @param controller  控制器实例或代理
     * @param targetMethod 目标方法
     * @param postMapping POST 路径注解
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private void registerPostMapping(Object controller, Method targetMethod, PostMapping postMapping) {
        String[] paths = postMapping.path().length > 0 ? postMapping.path() : postMapping.value();
        RequestMappingInfo info = RequestMappingInfo.paths(paths)
            .methods(RequestMethod.POST)
            .options(handlerMapping.getBuilderConfiguration())
            .build();
        if (handlerMapping.getHandlerMethods().containsKey(info)) {
            return;
        }
        Method invocableMethod = AopUtils.selectInvocableMethod(targetMethod, controller.getClass());
        handlerMapping.registerMapping(info, controller, invocableMethod);
    }
}
