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

import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.application.assembler.SysTableFilterFieldAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysTableFilterField;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTableFilterFieldRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.TableFilterFieldCache;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 筛选字段配置的启停写入操作日志，保存失败时不记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
class SysTableFilterFieldOperationLogTest {

    /** 筛选字段配置仓储 */
    private final SysTableFilterFieldRepository repository = mock(SysTableFilterFieldRepository.class);

    /**
     * 接收操作日志的分发器，测试从中读取写入的日志
     */
    private final LogDispatcher logDispatcher = mock(LogDispatcher.class);

    /** 操作日志入口 */
    private final OperationLogRecorder audit = OperationLogTestSupport.recorder(logDispatcher);

    /** 被测筛选字段配置服务 */
    private final SysTableFilterFieldService service = new SysTableFilterFieldService(
        new CustomFieldEntityRegistry(java.util.List.of()), new FieldPermissionRegistry(java.util.List.of()),
        mock(FilterableTableRegistry.class), audit, repository,
        mock(SysTableFilterFieldAssembler.class), mock(SysDictApi.class),
        FieldPermissionAuthorizer.ALLOW_ALL,
        new FieldPermissionCatalog(new FieldPermissionRegistry(java.util.List.of()),
            new CustomFieldEntityRegistry(java.util.List.of()), mock(SysCustomFieldDefRepository.class)),
        mock(TableFilterFieldCache.class));

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        source.setDefaultEncoding("UTF-8");
        new I18nUtils(source);
        when(repository.findById(5L)).thenReturn(SysTableFilterField.builder()
            .id(5L).tableKey("orders").fieldKey("status").filterActive(1).build());
    }

    @Test
    void disablingFieldRecordsTableAndFieldKey() {
        when(repository.update(any(SysTableFilterField.class))).thenReturn(true);

        service.updateFilterActive(5L, 0);

        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).singleElement().satisfies(event -> {
            assertThat(event.operationType()).isEqualTo(OperationType.UPDATE);
            assertThat(event.bizId()).isEqualTo("5");
            assertThat(event.bizNo()).isEqualTo("orders.status");
            assertThat(event.content()).isEqualTo("调整筛选字段状态");
        });
    }

    @Test
    void concurrentUpdateDoesNotRecord() {
        when(repository.update(any(SysTableFilterField.class))).thenReturn(false);

        assertThatThrownBy(() -> service.updateFilterActive(5L, 0)).isInstanceOf(BizException.class);
        verifyNoInteractions(logDispatcher);
    }
}
