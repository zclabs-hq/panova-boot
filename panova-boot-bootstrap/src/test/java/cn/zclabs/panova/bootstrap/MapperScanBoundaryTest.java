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

package cn.zclabs.panova.bootstrap;

import cn.zclabs.panova.PanovaBootApplication;
import cn.zclabs.panova.modules.system.api.file.SysFileApi;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.annotation.MapperScan;
import org.mybatis.spring.mapper.ClassPathMapperScanner;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;
import org.springframework.core.env.StandardEnvironment;

import java.lang.annotation.Annotation;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 Mapper 扫描范围及文件组件的唯一候选，不初始化外部数据库或存储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class MapperScanBoundaryTest {

    /**
     * 收窄包范围后不遗漏现有 Mapper；仅按包扫描时也不能纳入仓储、API 或 MapStruct 接口
     *
     * @param entryPoint 声明 Mapper 扫描范围的应用入口
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @ParameterizedTest
    @ValueSource(classes = {PanovaBootApplication.class, PluginAssemblyTestApplication.class})
    void packageScopeContainsAllAndOnlyPersistenceMappers(Class<?> entryPoint) {
        MapperScan configuration = entryPoint.getAnnotation(MapperScan.class);
        var expected = scan(new String[]{"cn.zclabs.panova.modules"}, Mapper.class);
        var actual = scan(configuration.basePackages(), configuration.annotationClass());
        var packageOnly = scan(configuration.basePackages(), null);

        assertThat(expected.getBeanDefinitionNames()).isNotEmpty();
        assertThat(actual.getBeanDefinitionNames())
            .containsExactlyInAnyOrder(expected.getBeanDefinitionNames());
        assertThat(packageOnly.getBeanDefinitionNames())
            .containsExactlyInAnyOrder(expected.getBeanDefinitionNames());
    }

    @Test
    void fileComponentsHaveOneCandidateForEachContract() {
        MapperScan configuration = PanovaBootApplication.class.getAnnotation(MapperScan.class);
        var beans = scan(configuration.basePackages(), configuration.annotationClass());
        new ClassPathBeanDefinitionScanner(beans).scan("cn.zclabs.panova.modules");

        assertThat(beans.getBeanNamesForType(SysFileAssembler.class, true, false))
            .containsExactly("sysFileAssemblerImpl");
        assertThat(beans.getBeanNamesForType(SysFileRepository.class, true, false))
            .containsExactly("sysFileRepositoryImpl");
        assertThat(beans.getBeanNamesForType(SysFileApi.class, true, false))
            .containsExactly("sysFileApiService");
        assertThat(beans.containsBeanDefinition("sysFileAssembler")).isFalse();
        assertThat(beans.containsBeanDefinition("sysFileRepository")).isFalse();
    }

    /**
     * 只注册定义以检查候选，不实例化 Mapper 或打开数据库连接
     *
     * @param packages 待扫描的包范围
     * @param annotation 限定注解；为空时检查包范围本身是否足够精确
     * @return {@link DefaultListableBeanFactory} 扫描得到的 Bean 定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    private static DefaultListableBeanFactory scan(String[] packages, Class<? extends Annotation> annotation) {
        var beans = new DefaultListableBeanFactory();
        var scanner = new ClassPathMapperScanner(beans, new StandardEnvironment());
        scanner.setAnnotationClass(annotation);
        scanner.registerFilters();
        scanner.scan(packages);
        return beans;
    }
}
