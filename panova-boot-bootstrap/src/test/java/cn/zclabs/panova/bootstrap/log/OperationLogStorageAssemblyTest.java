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

package cn.zclabs.panova.bootstrap.log;

import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.infrastructure.log.writer.LogBuffer;
import cn.zclabs.panova.infrastructure.log.writer.LogFallbackAppender;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldPlaceholder;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.application.assembler.SysTableFilterFieldAssemblerImpl;
import cn.zclabs.panova.modules.system.application.service.SysTableFilterFieldService;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTableFilterFieldRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.TableFilterFieldCache;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import cn.zclabs.panova.modules.system.infrastructure.tablefilter.SysFilterFieldConfigProvider;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.PostgresLogStorage;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogOperationDO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogApiMapper;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogDataChangeMapper;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogExceptionMapper;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogLoginMapper;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogOperationMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证筛选服务与日志存储可无循环依赖装配，操作日志同步写入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class OperationLogStorageAssemblyTest {

    /**
     * 测试写入的操作内容 key，对应简体中文文案「调整筛选字段状态」
     */
    private static final String CONTENT_KEY = "system.operation.table-filter.status";

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void filterFieldServiceWithRecorderAssemblesWithoutCircularReferences() {
        try (AnnotationConfigApplicationContext context = createContext()) {
            assertThat(context.getBean(LogStorage.class)).isInstanceOf(PostgresLogStorage.class);
            assertThat(context.getBean(SysTableFilterFieldService.class)).isNotNull();
            assertThat(context.getBean(SysFilterFieldConfigProvider.class)).isNotNull();
            assertThat(context.getBean(TableFilterCompiler.class)).isNotNull();

            context.getBean(OperationLogRecorder.class).update(42L, "sys.user").record(CONTENT_KEY);

            // 方法返回前已经到达真实存储实现，保留同步写入语义
            ArgumentCaptor<Collection<LogOperationDO>> records = ArgumentCaptor.forClass(Collection.class);
            verify(context.getBean(LogOperationMapper.class)).insert(records.capture());
            assertThat(records.getValue()).singleElement().satisfies(record -> {
                assertThat(record.getBizId()).isEqualTo("42");
                assertThat(record.getContent()).isEqualTo("调整筛选字段状态");
            });
            verifyNoInteractions(context.getBean(LogFallbackAppender.class), context.getBean(RedisClient.class),
                context.getBean(SysTableFilterFieldRepository.class));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void writeChainAssemblesWithoutFilterCompiler() {
        try (AnnotationConfigApplicationContext context = refresh(newWriteChainContext())) {
            assertThat(context.getBeanNamesForType(TableFilterCompiler.class)).isEmpty();

            context.getBean(OperationLogRecorder.class).update(42L, "sys.user").record(CONTENT_KEY);

            ArgumentCaptor<Collection<LogOperationDO>> records = ArgumentCaptor.forClass(Collection.class);
            verify(context.getBean(LogOperationMapper.class)).insert(records.capture());
            assertThat(records.getValue()).singleElement().extracting(LogOperationDO::getBizId).isEqualTo("42");
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void transactionLogsStayDeferredAndCommitOneBatchSynchronously() {
        try (AnnotationConfigApplicationContext context = createContext()) {
            OperationLogRecorder recorder = context.getBean(OperationLogRecorder.class);
            TransactionSynchronizationManager.initSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(true);

            recorder.update(42L, "sys.user").record(CONTENT_KEY);
            recorder.update(43L, "sys.role").record(CONTENT_KEY);

            verifyNoInteractions(context.getBean(LogOperationMapper.class));
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            ArgumentCaptor<Collection<LogOperationDO>> records = ArgumentCaptor.forClass(Collection.class);
            verify(context.getBean(LogOperationMapper.class)).insert(records.capture());
            assertThat(records.getValue()).extracting(LogOperationDO::getBizId).containsExactly("42", "43");
        }
    }

    @Test
    void rolledBackTransactionDoesNotReachStorage() {
        try (AnnotationConfigApplicationContext context = createContext()) {
            TransactionSynchronizationManager.initSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(true);
            context.getBean(OperationLogRecorder.class).update(42L, "sys.user").record(CONTENT_KEY);

            TransactionSynchronizationManager.getSynchronizations().forEach(sync ->
                sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

            verifyNoInteractions(context.getBean(LogOperationMapper.class), context.getBean(LogFallbackAppender.class));
        }
    }

    /**
     * 装配筛选服务与真实日志存储，禁止循环引用，外部 IO 使用替身
     *
     * @return {@link AnnotationConfigApplicationContext} 已禁止循环引用并完成刷新的上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static AnnotationConfigApplicationContext createContext() {
        AnnotationConfigApplicationContext context = newWriteChainContext();
        context.register(TableFilterCompiler.class, FilterFieldPlaceholder.class,
            FilterableTableRegistry.class, SysFilterFieldConfigProvider.class, SysTableFilterFieldService.class,
            TableFilterFieldCache.class, SysTableFilterFieldAssemblerImpl.class, CustomFieldEntityRegistry.class,
            FieldPermissionCatalog.class);
        registerMock(context, RedisClient.class);
        registerMock(context, SysDictApi.class);
        registerMock(context, SysTableFilterFieldRepository.class);
        registerMock(context, SysCustomFieldDefRepository.class);
        context.registerBean(FieldPermissionRegistry.class, () -> new FieldPermissionRegistry(List.of()));
        context.registerBean(FieldPermissionAuthorizer.class, () -> FieldPermissionAuthorizer.ALLOW_ALL);
        return refresh(context);
    }

    /**
     * 登记写入链路的真实组件和外部 IO 替身，包括记录器、分发器、缓冲和日志存储，尚未刷新
     *
     * @return {@link AnnotationConfigApplicationContext} 已禁止循环引用的上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static AnnotationConfigApplicationContext newWriteChainContext() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.setAllowCircularReferences(false);
        context.register(LogProperties.class, LogBuffer.class, LogDispatcher.class, OperationLogRecorder.class,
            PostgresLogStorage.class);
        context.registerBean("messageSource", ResourceBundleMessageSource.class, () -> {
            ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
            messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
            messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
            messages.setFallbackToSystemLocale(false);
            return messages;
        });
        registerMock(context, LogOperationMapper.class);
        registerMock(context, LogDataChangeMapper.class);
        registerMock(context, LogApiMapper.class);
        registerMock(context, LogExceptionMapper.class);
        registerMock(context, LogLoginMapper.class);
        registerMock(context, LogFallbackAppender.class);
        PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        context.registerBean(PlatformTransactionManager.class, () -> transactions);
        return context;
    }

    /**
     * 刷新上下文，失败时先关闭再抛出
     *
     * @param context 待刷新的上下文
     * @return {@link AnnotationConfigApplicationContext} 已刷新的上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static AnnotationConfigApplicationContext refresh(AnnotationConfigApplicationContext context) {
        try {
            context.refresh();
            return context;
        } catch (RuntimeException exception) {
            context.close();
            throw exception;
        }
    }

    /**
     * 登记无需访问外部服务的替身
     *
     * @param context 测试上下文
     * @param type 依赖类型
     * @param <T> 依赖类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static <T> void registerMock(AnnotationConfigApplicationContext context, Class<T> type) {
        context.registerBean(type, () -> mock(type));
    }
}
