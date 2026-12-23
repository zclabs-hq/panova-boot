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

package cn.zclabs.panova.infrastructure.job;

import cn.zclabs.panova.common.constants.Chars;
import com.google.common.base.Splitter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 扫描并维护容器中的 {@link PanovaJob} 处理器映射，支持 {@code init} 与 {@code destroy} 生命周期方法
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Slf4j
public class PanovaJobRegistry {

    /**
     * 按处理器名称索引的已注册处理器
     */
    private final ConcurrentMap<String, RegisteredJobHandler> handlers = new ConcurrentHashMap<>();

    /**
     * 扫描指定 Spring 容器中的 Bean，收集全部合法的 {@link PanovaJob} 处理器
     *
     * @param applicationContext Spring 应用上下文
     * @param excludedPackages   跳过扫描的包或 Bean 名前缀，逗号分隔
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public void scan(ApplicationContext applicationContext, String excludedPackages) {
        if (applicationContext == null) {
            return;
        }
        List<String> excludedPrefixes = StringUtils.isBlank(excludedPackages)
            ? List.of()
            : Splitter.on(Chars.COMMA).trimResults().omitEmptyStrings().splitToList(excludedPackages);

        // 1. 先检查 Bean 类型上的注解，命中后再从容器获取 Bean 实例，避免提前触发无关 Bean 初始化
        for (String beanName : applicationContext.getBeanDefinitionNames()) {
            if (isExcluded(beanName, excludedPrefixes)) {
                continue;
            }
            Class<?> declaredType = applicationContext.getType(beanName, false);
            if (declaredType == null || isExcluded(declaredType.getName(), excludedPrefixes)) {
                continue;
            }
            Class<?> userType = ClassUtils.getUserClass(declaredType);
            Map<Method, PanovaJob> declaredAnnotated = findPanovaJobMethods(userType);
            if (declaredAnnotated.isEmpty()) {
                continue;
            }

            // 2. 加载实际 Bean 并逐个校验签名、生命周期方法及重名约束
            Object bean = applicationContext.getBean(beanName);
            Class<?> targetType = AopUtils.getTargetClass(bean);
            Map<Method, PanovaJob> annotatedMethods = findPanovaJobMethods(targetType);
            for (Map.Entry<Method, PanovaJob> entry : annotatedMethods.entrySet()) {
                registerHandler(bean, targetType, entry.getKey(), entry.getValue());
            }
        }
        log.info("PanovaJob 处理器扫描完成: handlerCount={}", handlers.size());
    }

    /**
     * 按处理器名称查找已注册条目
     *
     * @param name 处理器名称
     * @return {@link RegisteredJobHandler} 已注册条目，不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public RegisteredJobHandler find(String name) {
        return StringUtils.isBlank(name) ? null : handlers.get(name);
    }

    /**
     * 返回当前全部已注册的处理器名称集合
     *
     * @return {@link Set} 处理器名称快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public Set<String> handlerNames() {
        return Set.copyOf(handlers.keySet());
    }

    /**
     * 返回当前全部已注册处理器条目
     *
     * @return {@link Collection} 处理器条目快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public Collection<RegisteredJobHandler> entries() {
        return List.copyOf(handlers.values());
    }

    /**
     * 清空已注册处理器表
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public void clear() {
        handlers.clear();
    }

    /**
     * 查找类上标注 {@link PanovaJob} 的全部方法
     *
     * @param type 目标类型
     * @return {@link Map} 方法到注解的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static Map<Method, PanovaJob> findPanovaJobMethods(Class<?> type) {
        return MethodIntrospector.selectMethods(type,
            (MethodIntrospector.MetadataLookup<PanovaJob>) method ->
                AnnotatedElementUtils.findMergedAnnotation(method, PanovaJob.class));
    }

    /**
     * 判断类名或 Bean 名是否命中排除前缀列表
     *
     * @param name             Bean 名或全限定类名
     * @param excludedPrefixes 排除前缀集合
     * @return {@code boolean} 需要跳过时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static boolean isExcluded(String name, List<String> excludedPrefixes) {
        for (String prefix : excludedPrefixes) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 校验单个处理器方法与生命周期钩子后写入注册表
     *
     * @param bean       Spring Bean 实例
     * @param targetType Bean 实际目标类
     * @param method     标注 {@link PanovaJob} 的方法
     * @param annotation {@link PanovaJob} 注解元数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private void registerHandler(Object bean, Class<?> targetType, Method method, PanovaJob annotation) {
        // 1. 校验处理器名称非空且任务方法无参数
        String name = annotation.value();
        if (StringUtils.isBlank(name)) {
            throw new IllegalStateException("@PanovaJob 处理器名称不能为空: %s#%s"
                .formatted(targetType.getName(), method.getName()));
        }
        if (method.getParameterCount() > 0) {
            throw new IllegalStateException("@PanovaJob 方法不能声明参数: %s#%s"
                .formatted(targetType.getName(), method.getName()));
        }

        // 2. 查找可调用方法与可选生命周期方法，校验无重名后写入注册表
        Method executeMethod = findCallableMethod(bean, method);
        Method initMethod = findLifecycleMethod(bean, targetType, annotation.init(), "init");
        Method destroyMethod = findLifecycleMethod(bean, targetType, annotation.destroy(), "destroy");

        RegisteredJobHandler entry = new RegisteredJobHandler(name, bean, executeMethod, initMethod, destroyMethod);
        RegisteredJobHandler previous = handlers.putIfAbsent(name, entry);
        if (previous != null) {
            throw new IllegalStateException("重复的 @PanovaJob 处理器名称: %s (%s 与 %s)"
                .formatted(name, previous.targetType().getName(), targetType.getName()));
        }
    }

    /**
     * 查找通过当前 Bean 引用可调用的方法（兼容 AOP 代理）
     *
     * @param bean   Spring Bean 实例
     * @param method 目标类方法
     * @return {@link Method} 可调用方法
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static Method findCallableMethod(Object bean, Method method) {
        Method callable = AopUtils.selectInvocableMethod(method, bean.getClass());
        ReflectionUtils.makeAccessible(callable);
        return callable;
    }

    /**
     * 查找并校验无参 {@code init} / {@code destroy} 生命周期方法
     *
     * @param bean       Spring Bean 实例
     * @param targetType Bean 目标类型
     * @param methodName 注解中声明的方法名
     * @param stageName  阶段标签（init 或 destroy）
     * @return {@link Method} 找到的无参生命周期方法，未配置时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static Method findLifecycleMethod(Object bean, Class<?> targetType, String methodName, String stageName) {
        if (StringUtils.isBlank(methodName)) {
            return null;
        }
        Method lifecycle = ReflectionUtils.findMethod(targetType, methodName);
        if (lifecycle == null || lifecycle.getParameterCount() > 0) {
            throw new IllegalStateException("@PanovaJob %s 方法不存在或包含参数: %s#%s"
                .formatted(stageName, targetType.getName(), methodName));
        }
        return findCallableMethod(bean, lifecycle);
    }

    /**
     * 已扫描并校验通过的 {@link PanovaJob} 处理器条目
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static final class RegisteredJobHandler {

        /**
         * 处理器名称
         */
        private final String name;

        /**
         * 处理器所属 Bean 实例
         */
        private final Object bean;

        /**
         * 任务执行方法
         */
        private final Method executeMethod;

        /**
         * 可选初始化方法
         */
        private final Method initMethod;

        /**
         * 可选销毁方法
         */
        private final Method destroyMethod;

        /**
         * 构造处理器条目
         *
         * @param name          处理器名称
         * @param bean          所属 Bean 实例
         * @param executeMethod 执行方法
         * @param initMethod    初始化方法，可为空
         * @param destroyMethod 销毁方法，可为空
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        public RegisteredJobHandler(String name, Object bean, Method executeMethod,
                                    Method initMethod, Method destroyMethod) {
            this.name = name;
            this.bean = bean;
            this.executeMethod = executeMethod;
            this.initMethod = initMethod;
            this.destroyMethod = destroyMethod;
        }

        /**
         * 获取处理器名称
         *
         * @return {@link String} 处理器名称
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        public String name() {
            return name;
        }

        /**
         * 获取 Bean 实际类型
         *
         * @return {@link Class} Bean 目标类
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        public Class<?> targetType() {
            return AopUtils.getTargetClass(bean);
        }

        /**
         * 执行声明的初始化方法
         *
         * @throws Throwable 初始化方法抛出的底层异常
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        public void invokeInit() throws Throwable {
            if (initMethod != null) {
                invokeMethod(initMethod);
            }
        }

        /**
         * 执行任务处理方法
         *
         * @throws Throwable 处理方法抛出的底层异常
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        public void invokeExecute() throws Throwable {
            invokeMethod(executeMethod);
        }

        /**
         * 执行声明的销毁方法
         *
         * @throws Throwable 销毁方法抛出的底层异常
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        public void invokeDestroy() throws Throwable {
            if (destroyMethod != null) {
                invokeMethod(destroyMethod);
            }
        }

        /**
         * 反射调用无参方法，解包 {@link InvocationTargetException}
         *
         * @param target 目标方法
         * @throws Throwable 被调用方法抛出的真实异常
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        private void invokeMethod(Method target) throws Throwable {
            try {
                target.invoke(bean);
            } catch (InvocationTargetException ex) {
                throw ex.getTargetException();
            }
        }
    }
}
