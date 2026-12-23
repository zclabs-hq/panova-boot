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

package cn.zclabs.panova.modules.log.application.service;

import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.persistence.metadata.TableColumnCommentQuery;
import cn.zclabs.panova.modules.log.application.assembler.LogDataChangeAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogDataChangeAssemblerImpl;
import cn.zclabs.panova.modules.log.application.guard.LogFieldChangeSanitizer;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.controller.vo.datachange.LogDataChangeVO;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChange;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogDataChangeRepository;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 数据变更详情要把列注释补到 changes，租户工作区移除平台排查字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@ExtendWith(MockitoExtension.class)
class LogDataChangeServiceTest {

    @Mock
    private LogDataChangeRepository logDataChangeRepository;

    @Mock
    private LogQueryGuard logQueryGuard;

    @Spy
    private LogDataChangeAssembler logDataChangeAssembler = new LogDataChangeAssemblerImpl();

    @Mock
    private TableColumnCommentQuery tableColumnCommentQuery;

    @Spy
    private LogFieldChangeSanitizer logFieldChangeSanitizer = LogFieldChangeSanitizer.passThrough();

    @InjectMocks
    private LogDataChangeService logDataChangeService;

    /**
     * changes 里的 nickname 应带上列注释
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Test
    void detailFillsColumnLabelOnChanges() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        LogDataChange entity = new LogDataChange(id, now, now, "trace", 1L, 2L, "张三", "WEB", null, null, "sys_user", "1001", "UPDATE", new String[]{"nickname"}, "[{\"field\":\"nickname\",\"before\":\"a\",\"after\":\"b\",\"masked\":false,\"value_type\":\"string\"}]", "{}");
        when(logQueryGuard.currentScope()).thenReturn(LogQueryScope.platform());
        when(logDataChangeRepository.findDataChange(eq(id), any())).thenReturn(Optional.of(entity));
        when(logDataChangeAssembler.toVO(entity)).thenReturn(new LogDataChangeVO());
        when(tableColumnCommentQuery.labelOf("sys_user", "nickname")).thenReturn("昵称");

        LogDataChangeVO vo = logDataChangeService.getDetail(id);

        List<LogDataChangeVO.Field> changes = vo.getChanges();
        assertEquals(1, changes.size());
        assertEquals("nickname", changes.getFirst().getField());
        assertEquals("昵称", changes.getFirst().getLabel());
        assertEquals("a", changes.getFirst().getBefore());
        assertEquals("b", changes.getFirst().getAfter());
        assertEquals(Boolean.FALSE, changes.getFirst().getMasked());
        assertEquals("string", changes.getFirst().getValueType());
        assertNull(changes.getFirst().getBeforePresent());
        assertNull(changes.getFirst().getAfterPresent());
    }

    /**
     * INSERT 无旧行：只映射 snake_case 的 before_present / after_present
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Test
    void detailMapsRowSnapshotPresenceFromSqlKeys() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        LogDataChange entity = new LogDataChange(id, now, now, "trace", 1L, 2L, "张三", "WEB", null, null, "sys_user", "1001", "INSERT", new String[]{"nickname"}, "[{\"field\":\"nickname\",\"before\":null,\"after\":\"b\",\"masked\":false,\"value_type\":\"string\",\"before_present\":false,\"after_present\":true}]", "{}");
        when(logQueryGuard.currentScope()).thenReturn(LogQueryScope.platform());
        when(logDataChangeRepository.findDataChange(eq(id), any())).thenReturn(Optional.of(entity));
        when(logDataChangeAssembler.toVO(entity)).thenReturn(new LogDataChangeVO());
        when(tableColumnCommentQuery.labelOf("sys_user", "nickname")).thenReturn("昵称");

        LogDataChangeVO.Field field = logDataChangeService.getDetail(id).getChanges().getFirst();

        assertEquals(Boolean.FALSE, field.getBeforePresent());
        assertEquals(Boolean.TRUE, field.getAfterPresent());
        assertNull(field.getBefore());
        assertEquals("b", field.getAfter());
    }

    /**
     * DELETE 无新行，before 为 null 仍表示旧行存在且该列值为 null
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Test
    void detailKeepsNullValueSeparateFromMissingRowSnapshot() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        LogDataChange entity = new LogDataChange(id, now, now, "trace", 1L, 2L, "张三", "WEB", null, null, "sys_user", "1001", "DELETE", new String[]{"nickname"}, "[{\"field\":\"nickname\",\"before\":null,\"after\":null,\"masked\":false,\"value_type\":\"string\",\"before_present\":true,\"after_present\":false}]", "{}");
        when(logQueryGuard.currentScope()).thenReturn(LogQueryScope.platform());
        when(logDataChangeRepository.findDataChange(eq(id), any())).thenReturn(Optional.of(entity));
        when(logDataChangeAssembler.toVO(entity)).thenReturn(new LogDataChangeVO());
        when(tableColumnCommentQuery.labelOf("sys_user", "nickname")).thenReturn("昵称");

        LogDataChangeVO.Field field = logDataChangeService.getDetail(id).getChanges().getFirst();

        assertEquals(Boolean.TRUE, field.getBeforePresent());
        assertEquals(Boolean.FALSE, field.getAfterPresent());
        assertNull(field.getBefore());
        assertNull(field.getAfter());
    }

    /**
     * camelCase 的 beforePresent / afterPresent 不是 SQL 写出的键，不得当兼容映射
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Test
    void detailDoesNotMapCamelCasePresenceKeys() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        LogDataChange entity = new LogDataChange(id, now, now, "trace", 1L, 2L, "张三", "WEB", null, null, "sys_user", "1001", "UPDATE", new String[]{"nickname"}, "[{\"field\":\"nickname\",\"before\":\"a\",\"after\":\"b\",\"masked\":false,\"value_type\":\"string\",\"beforePresent\":false,\"afterPresent\":true}]", "{}");
        when(logQueryGuard.currentScope()).thenReturn(LogQueryScope.platform());
        when(logDataChangeRepository.findDataChange(eq(id), any())).thenReturn(Optional.of(entity));
        when(logDataChangeAssembler.toVO(entity)).thenReturn(new LogDataChangeVO());
        when(tableColumnCommentQuery.labelOf("sys_user", "nickname")).thenReturn("昵称");

        LogDataChangeVO.Field field = logDataChangeService.getDetail(id).getChanges().getFirst();

        assertNull(field.getBeforePresent());
        assertNull(field.getAfterPresent());
        assertEquals("a", field.getBefore());
        assertEquals("b", field.getAfter());
    }

    /**
     * 租户工作区不返回数据库连接身份和代入会话等平台排查字段，代入成员由单独字段返回
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Test
    void tenantDetailHidesPlatformContextAndReturnsEffectiveUser() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        LogDataChange entity = new LogDataChange(id, now, now, "trace", 9L, 42L, "平台管理员", "WEB", null, null,
            "sys_user", "1001", "UPDATE", new String[]{}, "[]", "{\"instance_id\":\"host:1\",\"effective_user_id\":7,"
                + "\"effective_user_name\":\"张三\",\"impersonation_session_id\":8,\"dbUser\":\"panova\","
                + "\"dbSessionUser\":\"panova\",\"dbApplication\":\"panova-boot\"}");
        when(logQueryGuard.currentScope()).thenReturn(LogQueryScope.tenant(9L));
        when(logDataChangeRepository.findDataChange(eq(id), any())).thenReturn(Optional.of(entity));

        LogDataChangeVO vo = logDataChangeService.getDetail(id);

        assertEquals("张三", vo.getEffectiveUserName());
        assertEquals("{}", vo.getContext());
    }

    /**
     * 对当前用户设为隐藏的业务字段，必须同时从 changedFields 与 changes 中剔除
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Test
    void detailFiltersHiddenColumnsFromChangedFieldsAndChanges() {
        DataResourceRegistry dataResourceRegistry = mock(DataResourceRegistry.class);
        when(dataResourceRegistry.findByTableName("sls_order")).thenReturn(Optional.of(
            DataResourceMetadata.builder()
                .code(SalesDataResources.ORDER)
                .labelKey("data-resource.sales.order")
                .tableName("sls_order")
                .entityType(SalesOrderDO.class)
                .build()));
        FieldPermissionRegistry fieldRegistry = new FieldPermissionRegistry(List.of(SalesOrderVO.class));
        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of(
            "amount", FieldPermissionLevel.HIDDEN,
            "billType", FieldPermissionLevel.HIDDEN,
            "remark", FieldPermissionLevel.READ_ONLY);
        LogDataChangeService filteredService = new LogDataChangeService(
            logDataChangeRepository,
            logQueryGuard,
            logDataChangeAssembler,
            tableColumnCommentQuery,
            new LogFieldChangeSanitizer(dataResourceRegistry, fieldRegistry, authorizer));

        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        String rawChanges = "[{\"field\":\"amount\",\"before\":100,\"after\":200,\"masked\":false,\"value_type\":\"number\"},"
            + "{\"field\":\"bill_type\",\"before\":\"STANDARD\",\"after\":\"SAMPLE\",\"masked\":false,\"value_type\":\"string\"},"
            + "{\"field\":\"remark\",\"before\":\"A\",\"after\":\"B\",\"masked\":false,\"value_type\":\"string\"}]";
        LogDataChange entity = new LogDataChange(id, now, now, "trace", 9L, 42L, "业务员", "WEB", null, null,
            "sls_order", "1001", "UPDATE", new String[]{"amount", "bill_type", "remark"}, rawChanges, "{}");
        when(logQueryGuard.currentScope()).thenReturn(LogQueryScope.tenant(9L));
        when(logDataChangeRepository.findDataChange(eq(id), any())).thenReturn(Optional.of(entity));
        when(tableColumnCommentQuery.labelOf("sls_order", "remark")).thenReturn("备注");

        LogDataChangeVO vo = filteredService.getDetail(id);

        assertArrayEquals(new String[]{"remark"}, vo.getChangedFields());
        assertEquals(1, vo.getChanges().size());
        assertEquals("remark", vo.getChanges().getFirst().getField());
        assertEquals("备注", vo.getChanges().getFirst().getLabel());
    }

    /**
     * 有可见字段清单和仅有隐藏规则时，都不能从变更记录读到隐藏的扩展值
     *
     * @param hasWhitelist 是否提供可见字段清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void detailSanitizesExtFieldsKeyByKeyAndDropsUnchangedItems(boolean hasWhitelist) {
        DataResourceRegistry dataResourceRegistry = mock(DataResourceRegistry.class);
        when(dataResourceRegistry.findByTableName("sls_order")).thenReturn(Optional.of(
            DataResourceMetadata.builder()
                .code(SalesDataResources.ORDER)
                .labelKey("data-resource.sales.order")
                .tableName("sls_order")
                .entityType(SalesOrderDO.class)
                .build()));
        FieldPermissionRegistry fieldRegistry = new FieldPermissionRegistry(List.of(SalesOrderVO.class));
        FieldPermissionAuthorizer authorizer = new FieldPermissionAuthorizer() {
            @Override
            public Map<String, FieldPermissionLevel> getResourceLevels(String resourceCode) {
                return Map.of("ext.secret_cost", FieldPermissionLevel.HIDDEN);
            }

            @Override
            public Optional<java.util.Set<String>> visibleCustomFieldKeys(String resourceCode) {
                return hasWhitelist ? Optional.of(java.util.Set.of("season")) : Optional.empty();
            }
        };
        LogDataChangeService filteredService = new LogDataChangeService(
            logDataChangeRepository,
            logQueryGuard,
            logDataChangeAssembler,
            tableColumnCommentQuery,
            new LogFieldChangeSanitizer(dataResourceRegistry, fieldRegistry, authorizer));

        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        String onlyHiddenChanged = "[{\"field\":\"ext_fields\",\"before\":{\"season\":\"SPRING\",\"secret_cost\":10},"
            + "\"after\":{\"season\":\"SPRING\",\"secret_cost\":20},\"masked\":false,\"value_type\":\"json\"}]";
        LogDataChange hiddenOnly = new LogDataChange(id, now, now, "trace", 9L, 42L, "业务员", "WEB", null, null,
            "sls_order", "1001", "UPDATE", new String[]{"ext_fields"}, onlyHiddenChanged, "{}");
        when(logQueryGuard.currentScope()).thenReturn(LogQueryScope.tenant(9L));
        when(logDataChangeRepository.findDataChange(eq(id), any())).thenReturn(Optional.of(hiddenOnly));

        LogDataChangeVO vo = filteredService.getDetail(id);
        assertEquals(0, vo.getChanges().size());
        assertEquals(0, vo.getChangedFields().length);

        String mixedChanged = "[{\"field\":\"ext_fields\",\"before\":{\"season\":\"SPRING\",\"secret_cost\":10},"
            + "\"after\":{\"season\":\"SUMMER\",\"secret_cost\":20},\"masked\":false,\"value_type\":\"json\"}]";
        LogDataChange mixed = new LogDataChange(id, now, now, "trace", 9L, 42L, "业务员", "WEB", null, null,
            "sls_order", "1002", "UPDATE", new String[]{"ext_fields"}, mixedChanged, "{}");
        when(logDataChangeRepository.findDataChange(eq(id), any())).thenReturn(Optional.of(mixed));

        LogDataChangeVO mixedVo = filteredService.getDetail(id);
        assertArrayEquals(new String[]{"ext_fields"}, mixedVo.getChangedFields());
        assertEquals(1, mixedVo.getChanges().size());
        assertEquals(Map.of("season", "SPRING"), mixedVo.getChanges().getFirst().getBefore());
        assertEquals(Map.of("season", "SUMMER"), mixedVo.getChanges().getFirst().getAfter());
    }
}
