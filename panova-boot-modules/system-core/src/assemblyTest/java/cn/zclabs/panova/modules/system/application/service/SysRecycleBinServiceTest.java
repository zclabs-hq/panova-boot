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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.DataScopeOwnershipBuilder;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.system.api.enums.RecycleBinStatus;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRecordCommandDTO;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRestoreCheckDTO;
import cn.zclabs.panova.modules.system.api.recyclebin.spi.RecycleBinHandler;
import cn.zclabs.panova.modules.system.application.dto.recyclebin.SysRecycleBinQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.recyclebin.SysRecycleBinVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRecycleBin;
import cn.zclabs.panova.modules.system.domain.repository.SysRecycleBinRepository;
import cn.zclabs.panova.modules.system.domain.setting.RecycleBinSetting;
import cn.zclabs.panova.modules.system.infrastructure.recyclebin.RecycleBinRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.StaticMessageSource;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 校验回收站服务的登记脱敏、工作区隔离、恢复与彻底删除，以及业务模块未装配时的处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class SysRecycleBinServiceTest {

    /**
     * 演示租户 ID
     */
    private static final Long TENANT_ID = 100L;

    /**
     * 回收站仓储替身
     */
    private SysRecycleBinRepository repository;

    /**
     * 设置值服务替身
     */
    private SysSettingValueService settingValueService;

    /**
     * 操作日志记录器替身
     */
    private OperationLogRecorder operationLog;

    /**
     * 业务处理器替身
     */
    private RecycleBinHandler orderHandler;

    /**
     * 数据范围归属计算器
     */
    private DataScopeOwnershipBuilder ownershipBuilder;

    /**
     * 字段权限目录
     */
    private FieldPermissionRegistry fieldPermissionRegistry;

    /**
     * 待测服务
     */
    private SysRecycleBinService service;

    @BeforeEach
    void setUp() {
        StaticMessageSource messageSource = new StaticMessageSource();
        messageSource.addMessage("sales.recycle-bin.type.order", Locale.SIMPLIFIED_CHINESE, "销售订单");
        messageSource.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messageSource);

        repository = mock(SysRecycleBinRepository.class);
        settingValueService = mock(SysSettingValueService.class);
        operationLog = mock(OperationLogRecorder.class, Answers.RETURNS_MOCKS);
        orderHandler = mock(RecycleBinHandler.class);
        when(orderHandler.bizType()).thenReturn("sales.order");
        when(orderHandler.labelI18nKey()).thenReturn("sales.recycle-bin.type.order");
        when(orderHandler.supportedWorkspace()).thenReturn(WorkspaceType.TENANT);
        when(orderHandler.fieldPermissionResourceCode()).thenReturn(SalesDataResources.ORDER);
        when(orderHandler.dataResourceCode()).thenReturn(SalesDataResources.ORDER);

        ownershipBuilder = mock(DataScopeOwnershipBuilder.class);
        fieldPermissionRegistry = new FieldPermissionRegistry(List.of(SalesOrderVO.class));
        service = new SysRecycleBinService(fieldPermissionRegistry, new RecycleBinRegistry(List.of(orderHandler)),
            operationLog, repository, settingValueService, FieldPermissionAuthorizer.ALLOW_ALL, ownershipBuilder);

        WorkspaceTestSupport.bindUser(UserContext.builder()
            .userId(88L)
            .account("admin")
            .realName("张管理员")
            .roleCodes(List.of(RoleCode.TENANT_ADMIN.getCode()))
            .timeZone("Asia/Shanghai")
            .build());
        WorkspaceTestSupport.enter(TENANT_ID);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void recordComputesExpireAtAndStripsSensitiveSummaryFields() {
        when(settingValueService.getRecycleBinSetting(TENANT_ID)).thenReturn(new RecycleBinSetting(30));
        when(repository.findRecyclableByBiz(TENANT_ID, "sales.order", 501L)).thenReturn(null);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("amount", "1280.00");
        summary.put("clientSecret", "top-secret");
        summary.put("api_token", "abc");

        service.record(RecycleBinRecordCommandDTO.builder()
            .bizType("sales.order")
            .bizId(501L)
            .bizNo("SO202612060001")
            .bizTitle("SO202612060001")
            .snapshotSummary(summary)
            .orgId(10L)
            .deptId(20L)
            .build());

        ArgumentCaptor<SysRecycleBin> captor = ArgumentCaptor.forClass(SysRecycleBin.class);
        verify(repository).save(captor.capture());
        SysRecycleBin saved = captor.getValue();
        assertThat(saved.getWorkspaceType()).isEqualTo(WorkspaceType.TENANT);
        assertThat(saved.getTenantId()).isEqualTo(TENANT_ID);
        assertThat(saved.getStatus()).isEqualTo(RecycleBinStatus.RECYCLABLE);
        assertThat(saved.getDeletedByName()).isEqualTo("张管理员");
        assertThat(saved.getExpireAt()).isNotNull();
        assertThat(saved.getSnapshotSummary()).containsOnlyKeys("amount");
    }

    @Test
    void recordLeavesExpireAtNullWhenRetentionDaysIsZero() {
        when(settingValueService.getRecycleBinSetting(TENANT_ID)).thenReturn(new RecycleBinSetting(0));
        when(repository.findRecyclableByBiz(TENANT_ID, "sales.order", 502L)).thenReturn(null);

        service.record(RecycleBinRecordCommandDTO.builder()
            .bizType("sales.order")
            .bizId(502L)
            .bizNo("SO202612060002")
            .bizTitle("SO202612060002")
            .build());

        ArgumentCaptor<SysRecycleBin> captor = ArgumentCaptor.forClass(SysRecycleBin.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getExpireAt()).isNull();
    }

    @Test
    void pageMarksMissingOptionalModuleRecordAsReadOnly() {
        SysRecycleBinService withoutSales = new SysRecycleBinService(
            fieldPermissionRegistry, new RecycleBinRegistry(List.of()), operationLog, repository, settingValueService,
            FieldPermissionAuthorizer.ALLOW_ALL, ownershipBuilder);

        SysRecycleBinVO vo = new SysRecycleBinVO();
        vo.setId(1L);
        vo.setBizType("sales.order");
        vo.setBizId(501L);
        when(repository.findPage(eq(TENANT_ID), any(), any())).thenReturn(RPage.of(1, 20, 1, List.of(vo)));

        RPage<SysRecycleBinVO> result = withoutSales.page(new SysRecycleBinQueryDTO());

        assertThat(result.data()).hasSize(1);
        assertThat(result.data().getFirst().isHandlerAvailable()).isFalse();
        assertThat(result.data().getFirst().getBizTypeLabel()).isEqualTo("sales.order");
    }

    @Test
    void pageAppliesDataScopeVisibilityStripsHiddenSnapshotsAndNarrowsCustomFilter() {
        // 1. 构建真实 DataScopeOwnershipBuilder，验证 CUSTOM_FILTER 保守丢弃自身并保留已验证的 ORG 范围
        DataResourceRegistry resourceRegistry = mock(DataResourceRegistry.class);
        when(resourceRegistry.findByCode(SalesDataResources.ORDER)).thenReturn(Optional.of(
            DataResourceMetadata.builder()
                .code(SalesDataResources.ORDER)
                .labelKey("data-resource.sales.order")
                .tableName("sls_order")
                .entityType(Object.class)
                .ownerColumn("created_by")
                .orgColumn("org_id")
                .deptColumn("dept_id")
                .filterFields(List.of("billType"))
                .workspace(WorkspaceType.TENANT)
                .build()));
        DataScopeRuntimeProvider runtimeProvider = mock(DataScopeRuntimeProvider.class);
        FilterExpression.Rule filterRule = new FilterExpression.Rule();
        filterRule.setFieldKey("billType");
        filterRule.setOperator(FilterOperator.EQ);
        filterRule.setValue("STANDARD");
        FilterExpression.Group filterGroup = new FilterExpression.Group();
        filterGroup.setLogic(FilterExpression.Logic.AND);
        filterGroup.setChildren(List.of(filterRule));
        when(runtimeProvider.listAssignments(SalesDataResources.ORDER, DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filterGroup),
            new DataScopeAssignment(DataScopeType.ORG, List.of(), null)));

        FieldPermissionAuthorizer viewerAuthorizer = resourceCode -> Map.of(
            "amount", FieldPermissionLevel.HIDDEN,
            "remark", FieldPermissionLevel.HIDDEN,
            "billType", FieldPermissionLevel.READ_ONLY);

        SysRecycleBinService nonAdminService = new SysRecycleBinService(
            fieldPermissionRegistry,
            new RecycleBinRegistry(List.of(orderHandler)),
            operationLog,
            repository,
            settingValueService,
            viewerAuthorizer,
            new DataScopeOwnershipBuilder(resourceRegistry, runtimeProvider));

        WorkspaceTestSupport.bindUser(UserContext.builder()
            .userId(99L)
            .account("staff")
            .realName("普通业务员")
            .roleCodes(List.of(RoleCode.COMMON_USER.getCode()))
            .orgIds(List.of(10L))
            .deptIds(List.of(20L))
            .timeZone("Asia/Shanghai")
            .build());
        WorkspaceTestSupport.enter(TENANT_ID);

        SysRecycleBinVO orderVo = new SysRecycleBinVO();
        orderVo.setId(2L);
        orderVo.setBizType("sales.order");
        orderVo.setBizId(502L);
        orderVo.setSnapshotSummary(Map.of(
            "billType", "STANDARD",
            "amount", "1880.00",
            "remark", "敏感内部备注",
            "status", "DRAFT"));
        when(repository.findPage(eq(TENANT_ID), any(), any())).thenReturn(RPage.of(1, 20, 1, List.of(orderVo)));

        RPage<SysRecycleBinVO> page = nonAdminService.page(new SysRecycleBinQueryDTO());

        ArgumentCaptor<SysRecycleBinRepository.Visibility> visibilityCaptor =
            ArgumentCaptor.forClass(SysRecycleBinRepository.Visibility.class);
        verify(repository).findPage(eq(TENANT_ID), any(), visibilityCaptor.capture());
        SysRecycleBinRepository.Visibility visibility = visibilityCaptor.getValue();
        assertThat(visibility.unrestricted()).isFalse();
        assertThat(visibility.rulesByBizType()).containsKey("sales.order");
        assertThat(visibility.rulesByBizType().get("sales.order").unrestricted()).isFalse();
        assertThat(visibility.rulesByBizType().get("sales.order").ownerIds()).isEmpty();
        assertThat(visibility.rulesByBizType().get("sales.order").orgIds()).containsExactly(10L);

        // HIDDEN 的 amount / remark 已从查看人快照摘要移除，READ_ONLY 的 billType 与 status 仍保留
        assertThat(page.data()).singleElement().satisfies(item -> {
            assertThat(item.getSnapshotSummary()).containsEntry("billType", "STANDARD");
            assertThat(item.getSnapshotSummary()).containsEntry("status", "DRAFT");
            assertThat(item.getSnapshotSummary()).doesNotContainKeys("amount", "remark");
        });

        // 当非管理员没有任何可见业务范围时直接返回空分页
        when(runtimeProvider.listAssignments(SalesDataResources.ORDER, DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.NONE, List.of(), null)));
        RPage<SysRecycleBinVO> emptyPage = nonAdminService.page(new SysRecycleBinQueryDTO());
        assertThat(emptyPage.data()).isEmpty();
        assertThat(emptyPage.total()).isZero();
        verify(repository, times(1)).findPage(eq(TENANT_ID), any(), any());

        // 当非管理员遇到缺失处理器的遗留记录时保守清空快照摘要
        SysRecycleBinService missingHandlerService = new SysRecycleBinService(
            fieldPermissionRegistry,
            new RecycleBinRegistry(List.of(new RecycleBinHandler() {
                @Override
                public String bizType() {
                    return "plain.doc";
                }

                @Override
                public String labelI18nKey() {
                    return "plain.doc";
                }

                @Override
                public WorkspaceType supportedWorkspace() {
                    return WorkspaceType.TENANT;
                }

                @Override
                public RecycleBinRestoreCheckDTO checkRestore(Long bizId) {
                    return RecycleBinRestoreCheckDTO.ok();
                }

                @Override
                public void restore(Long bizId) {
                }

                @Override
                public void purge(Long bizId) {
                }
            })),
            operationLog,
            repository,
            settingValueService,
            viewerAuthorizer,
            ownershipBuilder);
        SysRecycleBinVO orphanVo = new SysRecycleBinVO();
        orphanVo.setId(3L);
        orphanVo.setBizType("sales.order");
        orphanVo.setBizId(503L);
        orphanVo.setSnapshotSummary(Map.of("amount", "999.00"));
        when(repository.findPage(eq(TENANT_ID), any(), any())).thenReturn(RPage.of(1, 20, 1, List.of(orphanVo)));
        RPage<SysRecycleBinVO> orphanPage = missingHandlerService.page(new SysRecycleBinQueryDTO());
        assertThat(orphanPage.data()).singleElement().satisfies(item ->
            assertThat(item.getSnapshotSummary()).isNull());

        // 嵌套 extFields（Map 与 JSON 字符串）以及顶层 ext.* 同样按可见白名单裁剪，损坏 JSON 直接移除
        FieldPermissionAuthorizer extAuthorizer = mock(FieldPermissionAuthorizer.class, Answers.CALLS_REAL_METHODS);
        when(extAuthorizer.getResourceLevels(SalesDataResources.ORDER))
            .thenReturn(Map.of("ext.secret_cost", FieldPermissionLevel.HIDDEN));
        when(extAuthorizer.visibleCustomFieldKeys(SalesDataResources.ORDER)).thenReturn(Optional.of(Set.of("season")));
        SysRecycleBinService extFilteredService = new SysRecycleBinService(
            fieldPermissionRegistry, new RecycleBinRegistry(List.of(orderHandler)), operationLog, repository,
            settingValueService, extAuthorizer, new DataScopeOwnershipBuilder(resourceRegistry, runtimeProvider));
        SysRecycleBinVO nestedMapVo = new SysRecycleBinVO();
        nestedMapVo.setId(4L);
        nestedMapVo.setBizType("sales.order");
        nestedMapVo.setBizId(504L);
        Map<String, Object> original = Map.of(
            "billType", "STANDARD",
            "ext.secret_cost", "99",
            "extFields.season", "SPRING",
            "extFields", Map.of("season", "SPRING", "secret_cost", "99"));
        nestedMapVo.setSnapshotSummary(original);
        SysRecycleBinVO nestedJsonVo = new SysRecycleBinVO();
        nestedJsonVo.setId(5L);
        nestedJsonVo.setBizType("sales.order");
        nestedJsonVo.setBizId(505L);
        nestedJsonVo.setSnapshotSummary(Map.of(
            "ext_fields", "{\"season\":\"SUMMER\",\"secret_cost\":120}",
            "extFields", "{broken-json"));
        when(runtimeProvider.listAssignments(SalesDataResources.ORDER, DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.ORG, List.of(), null)));
        when(repository.findPage(eq(TENANT_ID), any(), any()))
            .thenReturn(RPage.of(1, 20, 2, List.of(nestedMapVo, nestedJsonVo)));
        RPage<SysRecycleBinVO> extPage = extFilteredService.page(new SysRecycleBinQueryDTO());
        verify(extAuthorizer).hiddenFieldKeys(fieldPermissionRegistry.findByCode(SalesDataResources.ORDER).orElseThrow());
        verify(extAuthorizer).visibleCustomFieldKeys(SalesDataResources.ORDER);
        assertThat(original).containsEntry("ext.secret_cost", "99")
            .containsEntry("extFields", Map.of("season", "SPRING", "secret_cost", "99"));
        assertThat(extPage.data().get(0).getSnapshotSummary())
            .containsEntry("billType", "STANDARD")
            .containsEntry("extFields.season", "SPRING")
            .doesNotContainKey("ext.secret_cost")
            .containsEntry("extFields", Map.of("season", "SPRING"));
        assertThat(extPage.data().get(1).getSnapshotSummary())
            .containsEntry("ext_fields", Map.of("season", "SUMMER"))
            .doesNotContainKey("extFields");
    }

    @Test
    void restoreRejectsWhenOptionalModuleIsUnassembled() {
        SysRecycleBinService withoutSales = new SysRecycleBinService(
            fieldPermissionRegistry, new RecycleBinRegistry(List.of()), operationLog, repository, settingValueService,
            FieldPermissionAuthorizer.ALLOW_ALL, ownershipBuilder);
        SysRecycleBin entry = recyclableEntry(11L, "sales.order", 501L, TENANT_ID, Instant.now().plus(10, ChronoUnit.DAYS));
        when(repository.findByWorkspaceAndId(TENANT_ID, 11L)).thenReturn(entry);

        assertThatThrownBy(() -> withoutSales.restore(11L))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.recycle-bin.handler.unavailable");
        verify(repository, never()).update(any());
    }

    @Test
    void restoreSucceedsAndUpdatesStatusWithOperatorInfo() {
        SysRecycleBin entry = recyclableEntry(12L, "sales.order", 501L, TENANT_ID, Instant.now().plus(10, ChronoUnit.DAYS));
        when(repository.findByWorkspaceAndId(TENANT_ID, 12L)).thenReturn(entry);
        when(orderHandler.checkRestore(501L)).thenReturn(RecycleBinRestoreCheckDTO.ok());
        when(repository.update(entry)).thenReturn(true);

        service.restore(12L);

        verify(orderHandler).restore(501L);
        verify(repository).update(entry);
        assertThat(entry.getStatus()).isEqualTo(RecycleBinStatus.RESTORED);
        assertThat(entry.getRestoredBy()).isEqualTo(88L);
        assertThat(entry.getRestoredByName()).isEqualTo("张管理员");
        assertThat(entry.getRestoredAt()).isNotNull();
    }

    @Test
    void restoreStopsWhenHandlerCheckRejects() {
        SysRecycleBin entry = recyclableEntry(13L, "sales.order", 501L, TENANT_ID, Instant.now().plus(10, ChronoUnit.DAYS));
        when(repository.findByWorkspaceAndId(TENANT_ID, 13L)).thenReturn(entry);
        when(orderHandler.checkRestore(501L))
            .thenReturn(RecycleBinRestoreCheckDTO.reject("system.recycle-bin.restore.org-invalid"));

        assertThatThrownBy(() -> service.restore(13L))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.recycle-bin.restore.org-invalid");
        verify(orderHandler, never()).restore(any());
        verify(repository, never()).update(any());
    }

    @Test
    void purgeDeletesUnderlyingRecordAndMarksPurged() {
        SysRecycleBin entry = recyclableEntry(14L, "sales.order", 501L, TENANT_ID, Instant.now().plus(10, ChronoUnit.DAYS));
        when(repository.findByWorkspaceAndId(TENANT_ID, 14L)).thenReturn(entry);
        when(repository.update(entry)).thenReturn(true);

        service.purge(14L);

        verify(orderHandler).purge(501L);
        assertThat(entry.getStatus()).isEqualTo(RecycleBinStatus.PURGED);
    }

    @Test
    void purgeExpiredSingleSkipsPermanentAndNonExpiredRecords() {
        Instant now = Instant.now();
        SysRecycleBin permanent = recyclableEntry(20L, "sales.order", 601L, TENANT_ID, null);
        SysRecycleBin future = recyclableEntry(21L, "sales.order", 602L, TENANT_ID, now.plus(3, ChronoUnit.DAYS));
        SysRecycleBin expired = recyclableEntry(22L, "sales.order", 603L, TENANT_ID, now.minus(1, ChronoUnit.HOURS));

        when(repository.findByWorkspaceAndId(TENANT_ID, 20L)).thenReturn(permanent);
        when(repository.findByWorkspaceAndId(TENANT_ID, 21L)).thenReturn(future);
        when(repository.findByWorkspaceAndId(TENANT_ID, 22L)).thenReturn(expired);
        when(repository.update(expired)).thenReturn(true);

        assertThat(service.purgeExpiredSingle(20L, now)).isFalse();
        assertThat(service.purgeExpiredSingle(21L, now)).isFalse();
        assertThat(service.purgeExpiredSingle(22L, now)).isTrue();

        verify(orderHandler, never()).purge(601L);
        verify(orderHandler, never()).purge(602L);
        verify(orderHandler).purge(603L);
        assertThat(expired.getStatus()).isEqualTo(RecycleBinStatus.PURGED);
    }

    @Test
    void restoreCheckDtoAllowsNullMessageArgsAndRemainsUnmodifiable() {
        RecycleBinRestoreCheckDTO rejected = RecycleBinRestoreCheckDTO.reject(
            "system.recycle-bin.restore.unique-conflict", "SO001", null);

        assertThat(rejected.restorable()).isFalse();
        assertThat(rejected.messageArgs()).containsExactly("SO001", null);
        assertThatThrownBy(() -> rejected.messageArgs().add("extra"))
            .isInstanceOf(UnsupportedOperationException.class);

        RecycleBinRestoreCheckDTO copied = new RecycleBinRestoreCheckDTO(false, "k", Arrays.asList("a", null));
        assertThat(copied.messageArgs()).containsExactly("a", null);
        assertThatThrownBy(() -> copied.messageArgs().clear())
            .isInstanceOf(UnsupportedOperationException.class);
    }

    private static SysRecycleBin recyclableEntry(Long id, String bizType, Long bizId, Long tenantId, Instant expireAt) {
        SysRecycleBin entry = new SysRecycleBin();
        entry.setId(id);
        entry.setWorkspaceType(tenantId == null ? WorkspaceType.PLATFORM : WorkspaceType.TENANT);
        entry.setBizType(bizType);
        entry.setBizId(bizId);
        entry.setBizNo("SO001");
        entry.setBizTitle("SO001");
        entry.setTenantId(tenantId);
        entry.setExpireAt(expireAt);
        entry.setStatus(RecycleBinStatus.RECYCLABLE);
        return entry;
    }
}
