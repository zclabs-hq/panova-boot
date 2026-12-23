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
import cn.zclabs.panova.infrastructure.log.capture.InboundApiLogCaptureAspect;
import cn.zclabs.panova.infrastructure.lock.DistributedLockAspect;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.ratelimit.RateLimitAspect;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.datascope.DataScopeConfiguration;
import cn.zclabs.panova.infrastructure.web.mvc.WebMvcInterceptorConfiguration;
import cn.zclabs.panova.infrastructure.security.token.PreAuthTokenManager;
import cn.zclabs.panova.infrastructure.security.token.RefreshTokenManager;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.satoken.SaTokenInterceptorConfiguration;
import cn.zclabs.panova.infrastructure.security.xss.XssFilterConfiguration;
import cn.zclabs.panova.infrastructure.tablefilter.TableFilterConfiguration;
import cn.zclabs.panova.infrastructure.web.client.RestClientConfiguration;
import cn.zclabs.panova.infrastructure.web.mvc.WebMvcConfiguration;
import cn.zclabs.panova.infrastructure.datascope.web.DataScopeWebMvcConfiguration;
import cn.zclabs.panova.modules.system.infrastructure.schedule.ImpersonationSessionExpirationJob;
import cn.zclabs.panova.modules.system.infrastructure.schedule.LoginSessionExpirationJob;
import cn.zclabs.panova.modules.system.infrastructure.schedule.TenantExpirationJob;
import cn.zclabs.panova.modules.sales.infrastructure.approval.SalesOrderApprovalSynchronizer;
import cn.zclabs.panova.modules.system.infrastructure.startup.MessagePresetTemplateChecker;
import cn.zclabs.panova.modules.system.infrastructure.startup.MessageTemplateCompatibilityChecker;
import cn.zclabs.panova.modules.system.infrastructure.startup.ContractEnumDictSynchronizer;
import cn.zclabs.panova.modules.system.infrastructure.startup.SettingDefinitionSynchronizer;
import cn.zclabs.panova.modules.system.infrastructure.startup.TableFilterFieldSynchronizer;
import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.AutoConfigurationExcludeFilter;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * 四组合装配夹具：扫描范围与生产一致，保留自动配置排除过滤器，并挡掉需要实库/Redis/完整 Web 的启动器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@SpringBootApplication
@ComponentScan(
    basePackageClasses = PanovaBootApplication.class,
    excludeFilters = {
        @ComponentScan.Filter(type = FilterType.CUSTOM, classes = TypeExcludeFilter.class),
        @ComponentScan.Filter(type = FilterType.CUSTOM, classes = AutoConfigurationExcludeFilter.class),
        @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = TestConfiguration.class),
        @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {
            PanovaBootApplication.class,
            TableFilterConfiguration.class,
            DataScopeConfiguration.class,
            SaTokenInterceptorConfiguration.class,
            WebMvcInterceptorConfiguration.class,
            DataScopeWebMvcConfiguration.class,
            WebMvcConfiguration.class,
            XssFilterConfiguration.class,
            RestClientConfiguration.class,
            TableFilterFieldSynchronizer.class,
            SettingDefinitionSynchronizer.class,
            ContractEnumDictSynchronizer.class,
            SalesOrderApprovalSynchronizer.class,
            MessagePresetTemplateChecker.class,
            MessageTemplateCompatibilityChecker.class,
            DistributedLockAspect.class,
            RateLimitAspect.class,
            OperationLogRecorder.class,
            InboundApiLogCaptureAspect.class,
            RedisClient.class,
            SessionContextCache.class,
            UserContextCache.class,
            RefreshTokenManager.class,
            PreAuthTokenManager.class,
            SessionRevocationManager.class,
            ImpersonationSessionExpirationJob.class,
            LoginSessionExpirationJob.class,
            TenantExpirationJob.class
        })
    })
@MapperScan(basePackages = "cn.zclabs.panova.modules.*.infrastructure.persistence.mapper", annotationClass = Mapper.class)
public class PluginAssemblyTestApplication {
}
