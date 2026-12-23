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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.modules.system.api.file.SysFileApi;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验证文件 API 的唯一实现及模块入口在 Spring 代理下的调用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
class SysFileApiAssemblyTest {

    /**
     * 模块方法在接口代理和类代理下都应生成有效入口，并调用注入的文件服务
     *
     * @param proxyTargetClass 是否使用类代理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void moduleMethodsWorkWithBothProxyTypes(boolean proxyTargetClass) {
        var service = mock(SysFileService.class);
        var serviceProxyFactory = new ProxyFactory(service);
        serviceProxyFactory.setProxyTargetClass(true);
        var serviceProxy = (SysFileService) serviceProxyFactory.getProxy();

        new ApplicationContextRunner()
            .withBean(SysFileService.class, () -> serviceProxy)
            .withBean(SysFileAssembler.class, () -> mock(SysFileAssembler.class))
            .withUserConfiguration(SysFileApiService.class)
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(SysFileApi.class);
                assertThat(AopUtils.isAopProxy(context.getBean(SysFileService.class))).isTrue();

                var apiProxyFactory = new ProxyFactory(context.getBean(SysFileApi.class));
                apiProxyFactory.setInterfaces(SysFileApi.class);
                apiProxyFactory.setProxyTargetClass(proxyTargetClass);
                var api = (SysFileApi) apiProxyFactory.getProxy();

                api.module(FileBusinessType.of("sales", "order")).business(22L, "SO-22")
                    .create("archive.txt", new byte[]{1});
                api.module(FileBusinessType.of("sales", null)).create("sales.txt", new byte[]{2});

                verify(service).create(eq(SysFileUploadDTO.builder()
                    .name("archive.txt")
                    .businessModule("sales")
                    .businessType("order")
                    .businessId(22L)
                    .businessNo("SO-22")
                    .build()), any(InputStream.class));
                verify(service).create(eq(SysFileUploadDTO.builder()
                    .name("sales.txt")
                    .businessModule("sales")
                    .build()), any(InputStream.class));
            });
    }
}
