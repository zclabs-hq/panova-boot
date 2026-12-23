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

package cn.zclabs.panova.modules.sales;

import cn.zclabs.panova.modules.system.api.approval.SysApprovalApi;

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionWriteGuard;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.modules.sales.api.enums.SalesOrderStatus;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderApprovalSubmitDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderCreateDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderUpdateDTO;
import cn.zclabs.panova.modules.sales.application.service.SalesOrderService;
import cn.zclabs.panova.modules.sales.controller.SalesOrderController;
import cn.zclabs.panova.modules.sales.domain.constants.SalesFileTypes;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.sales.infrastructure.access.SalesOrderAccessProvider;
import cn.zclabs.panova.modules.system.api.coderule.SysCodeRuleApi;
import cn.zclabs.panova.modules.system.api.customfield.SysCustomFieldApi;
import cn.zclabs.panova.modules.system.api.file.SysFileApi;
import cn.zclabs.panova.modules.system.api.org.SysOrgAffiliationApi;
import cn.zclabs.panova.modules.system.api.recyclebin.SysRecycleBinApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证未装配 {@link SysApprovalApi} 时，仅装配 {@code sales} 模块容器可正常启动、常规业务与数据权限受控，
 * 且审批动作明确不可用、附件权限不因审批缺失而放宽
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
class SalesModuleStandaloneAssemblyTest {

    /**
     * 订单 ID 夹具
     */
    private static final Long ORDER_ID = 100L;

    /**
     * 测试租户 ID
     */
    private static final Long TENANT_ID = 9L;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        source.setDefaultEncoding("UTF-8");
        new I18nUtils(source);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        WorkspaceTestSupport.enter(TENANT_ID);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        DataScopeContextHolder.clear();
    }

    @Test
    void assemblesSalesWithoutWorkflowAndEnforcesStrictApprovalAndAccessBoundaries() {
        SalesOrderRepository repository = mock(SalesOrderRepository.class);
        SalesOrderAssembler assembler = mock(SalesOrderAssembler.class);
        SysCodeRuleApi codeRuleApi = mock(SysCodeRuleApi.class);
        SysCustomFieldApi customFieldApi = mock(SysCustomFieldApi.class);
        when(customFieldApi.validateForCreate(any(), any())).thenReturn(java.util.Map.of());
        SysFileApi fileApi = mock(SysFileApi.class);
        SysFileApi moduleFiles = mock(SysFileApi.class);
        when(fileApi.module(SalesFileTypes.ORDER)).thenReturn(moduleFiles);
        SysOrgAffiliationApi orgApi = mock(SysOrgAffiliationApi.class);
        SysRecycleBinApi recycleBinApi = mock(SysRecycleBinApi.class);
        OperationLogRecorder logRecorder = OperationLogTestSupport.recorder(mock(LogDispatcher.class));

        // 1. 构建仅装配销售组件、容器内完全不存在 SysApprovalApi 的 Spring 上下文
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(SalesOrderRepository.class, () -> repository);
            context.registerBean(SalesOrderAssembler.class, () -> assembler);
            context.registerBean(SysCodeRuleApi.class, () -> codeRuleApi);
            context.registerBean(SysCustomFieldApi.class, () -> customFieldApi);
            context.registerBean(SysFileApi.class, () -> fileApi);
            context.registerBean(SysOrgAffiliationApi.class, () -> orgApi);
            context.registerBean(SysRecycleBinApi.class, () -> recycleBinApi);
            context.registerBean(FieldPermissionAuthorizer.class, () -> FieldPermissionAuthorizer.ALLOW_ALL);
            context.registerBean(FieldPermissionWriteGuard.class,
                () -> new FieldPermissionWriteGuard(FieldPermissionAuthorizer.ALLOW_ALL, new FieldPermissionRegistry(List.of())));
            context.registerBean(OperationLogRecorder.class, () -> logRecorder);
            context.register(
                SalesOrderService.class,
                SalesOrderAccessProvider.class,
                SalesOrderController.class);
            context.refresh();

            assertThat(context.getBeanProvider(SysApprovalApi.class).getIfAvailable()).isNull();
            SalesOrderService service = context.getBean(SalesOrderService.class);
            SalesOrderAccessProvider accessProvider = context.getBean(SalesOrderAccessProvider.class);
            assertThat(context.getBean(SalesOrderController.class)).isNotNull();

            // 2. 普通订单新增、修改、删除按订单自身状态与数据范围规则运行
            SalesOrderCreateDTO createDTO = new SalesOrderCreateDTO();
            createDTO.setBillType("STANDARD");
            createDTO.setOrgId(10L);
            createDTO.setDeptId(20L);
            createDTO.setAmount(new BigDecimal("500.00"));
            SalesOrder draft = draftOrder(ORDER_ID, SalesOrderStatus.DRAFT);
            when(assembler.toCreateEntity(createDTO)).thenReturn(draft);
            when(codeRuleApi.next(any(), any())).thenReturn("SO-2026-001");

            assertThat(service.create(createDTO)).isEqualTo(ORDER_ID);
            verify(repository).save(draft);

            SalesOrderUpdateDTO updateDTO = new SalesOrderUpdateDTO();
            updateDTO.setId(ORDER_ID);
            updateDTO.setVersion(0);
            updateDTO.setBillType("STANDARD");
            updateDTO.setOrgId(10L);
            updateDTO.setDeptId(20L);
            when(repository.findById(ORDER_ID)).thenReturn(draft);
            when(assembler.toUpdateEntity(updateDTO)).thenReturn(draft);
            when(repository.updateEditable(draft, 0)).thenReturn(true);
            service.update(updateDTO);
            verify(repository).updateEditable(draft, 0);

            // 删除待审核或已审核订单仍必须拒绝
            SalesOrder locked = draftOrder(ORDER_ID, SalesOrderStatus.PENDING);
            when(repository.findByIds(List.of(ORDER_ID))).thenReturn(List.of(locked));
            assertThatThrownBy(() -> service.removeWithVersions(List.of(new IdVersionDTO(ORDER_ID, 0))))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getMessageKey())
                .isEqualTo("sales.order.status.locked");

            // 即使退回后的状态也是草稿，无审批服务时也不能跳过取消；历史记录未知时同样阻止删除
            SalesOrder returned = draftOrder(ORDER_ID, SalesOrderStatus.DRAFT);
            when(repository.findByIds(List.of(ORDER_ID))).thenReturn(List.of(returned));
            when(repository.removeEditable(ORDER_ID, 0)).thenReturn(true);
            for (Boolean previouslySubmitted : java.util.Arrays.asList(true, null)) {
                returned.setApprovalSubmitted(previouslySubmitted);
                assertThatThrownBy(() -> service.removeWithVersions(List.of(new IdVersionDTO(ORDER_ID, 0))))
                    .isInstanceOf(BizException.class)
                    .extracting(ex -> ((BizException) ex).getMessageKey())
                    .isEqualTo("sales.order.approval.cancel-unavailable");
            }

            // 从未送审的新订单可正常清理订单与附件，不依赖 SysApprovalApi
            when(repository.findByIds(List.of(ORDER_ID))).thenReturn(List.of(draft));
            service.removeWithVersions(List.of(new IdVersionDTO(ORDER_ID, 0)));
            verify(repository).removeEditable(ORDER_ID, 0);
            verify(moduleFiles).onBusinessRemoved(List.of(ORDER_ID));
            verify(recycleBinApi).record(any());

            // 3. 未装配审批实现时，提交审批与试算准备必须明确失败，不得自动审批通过或写入状态
            when(repository.findById(ORDER_ID)).thenReturn(draft);
            SalesOrderApprovalSubmitDTO submitDTO = new SalesOrderApprovalSubmitDTO();
            submitDTO.setVersion(0);
            assertThatThrownBy(() -> service.submitApproval(ORDER_ID, submitDTO))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getMessageKey())
                .isEqualTo("sales.order.approval.unavailable");
            verify(repository, never()).updateStatus(anyLong(), any(), any(), any());

            when(repository.findById(ORDER_ID)).thenReturn(draft);
            assertThatThrownBy(() -> service.getApprovalPreparation(ORDER_ID))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getMessageKey())
                .isEqualTo("sales.order.approval.unavailable");

            // 4. 附件与操作记录访问校验不因审批缺失而放宽权限
            when(repository.findById(ORDER_ID)).thenReturn(draft);
            when(repository.findById(999L)).thenReturn(null);
            when(repository.findByIds(List.of(ORDER_ID, 999L))).thenReturn(List.of(draft));
            assertThat(accessProvider.canRead(ORDER_ID)).isTrue();
            assertThat(accessProvider.canRead(999L)).isFalse();
            assertThat(accessProvider.filterReadable(List.of(ORDER_ID, 999L))).containsExactly(ORDER_ID);
            doAnswer(_ -> {
                assertThat(DataScopeContextHolder.get().isWriteScoped()).isTrue();
                return null;
            }).when(repository).findById(999L);
            assertThat(accessProvider.canWrite(999L)).isFalse();

            // 平台会话依然严格拒绝读取租户订单附件
            WorkspaceTestSupport.enter(null);
            assertThat(accessProvider.canRead(ORDER_ID)).isFalse();
            assertThat(accessProvider.filterReadable(List.of(ORDER_ID))).isEqualTo(Set.of());
            assertThat(accessProvider.canWrite(ORDER_ID)).isFalse();
        }
    }

    private static SalesOrder draftOrder(Long id, SalesOrderStatus status) {
        SalesOrder order = new SalesOrder();
        order.setId(id);
        order.setBillNo("SO-2026-001");
        order.setOrgId(10L);
        order.setDeptId(20L);
        order.setBillType("STANDARD");
        order.setAmount(new BigDecimal("500.00"));
        order.setStatus(status);
        order.setVersion(0);
        return order;
    }
}
