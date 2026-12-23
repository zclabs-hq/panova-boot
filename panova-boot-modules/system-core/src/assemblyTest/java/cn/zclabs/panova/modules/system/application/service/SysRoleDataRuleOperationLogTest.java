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
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.modules.system.application.assembler.SysRoleDataRuleAssembler;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleDataRuleAssignDTO;
import cn.zclabs.panova.modules.system.application.guard.DataScopeAssignGuard;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import org.junit.jupiter.api.AfterEach;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleDataRuleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.support.ResourceBundleMessageSource;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 数据权限重复提交按业务内容去重，筛选值不进入日志摘要
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class SysRoleDataRuleOperationLogTest {

    /** 数据规则仓储 */
    private final SysRoleDataRuleRepository repository = mock(SysRoleDataRuleRepository.class);

    /**
     * 接收操作日志的分发器，测试从中读取写入的日志
     */
    private final LogDispatcher logDispatcher = mock(LogDispatcher.class);

    /** 操作日志入口 */
    private final OperationLogRecorder audit = OperationLogTestSupport.recorder(logDispatcher);

    /** 角色归属校验 */
    private final SysRoleService roles = mock(SysRoleService.class);

    /** 权限变更事件发布器 */
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    /** 被测数据权限服务 */
    private final SysRoleDataRuleService service = new SysRoleDataRuleService(mock(DataResourceRegistry.class),
        audit, repository, mock(SysRoleDataRuleAssembler.class), roles, mock(DataScopeAssignGuard.class),
        mock(RoleAssignGuard.class), mock(UserGuard.class), events, mock(ResourceFilterCompiler.class));

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        source.setDefaultEncoding("UTF-8");
        new I18nUtils(source);
        WorkspaceTestSupport.enter(null);
        DataScopeContextHolder.set(DataScopeContext.unscoped());
        SysRole role = new SysRole();
        role.setId(7L);
        role.setCode("CUSTOM_ROLE");
        role.setVersion(0);
        when(roles.requireCurrentContextRole(7L)).thenReturn(role);
        when(roles.isBuiltinAdminRole(role)).thenReturn(false);
        when(roles.incrementVersion(7L, null, 0)).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void jsonbWhitespaceKeyOrderAndScopeIdOrderDoNotCreateAChange() {
        FilterExpression.Group filter = filter("private@example.com");
        ObjectNode original = JsonUtils.requireObjectNode(filter);
        ObjectNode reordered = JsonUtils.newObjectNode();
        original.properties().stream().sorted(Map.Entry.<String, tools.jackson.databind.JsonNode>comparingByKey().reversed())
            .forEach(entry -> reordered.set(entry.getKey(), entry.getValue()));
        String storedFilter = JsonUtils.toJson(reordered).replace(":", ": ");
        SysRoleDataRule existing = SysRoleDataRule.of(7L, "sales.order", "READ", "CUSTOM_ORG",
            "[ 22, 11, 22 ]", storedFilter);
        when(repository.findByRoleId(7L)).thenReturn(List.of(existing));

        service.assign(request(List.of(11L, 22L), filter));

        verify(repository, never()).removeByRoleId(any());
        verify(repository, never()).saveAll(any());
        verifyNoInteractions(logDispatcher, events);
    }

    @Test
    void actualFilterChangeIsRecorded() {
        when(repository.findByRoleId(7L)).thenReturn(List.of(SysRoleDataRule.of(7L, "sales.order", "READ", "CUSTOM_ORG",
            "[11,22]", JsonUtils.toJson(filter("before@example.com")))));

        service.assign(request(List.of(11L, 22L), filter("after@example.com")));

        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).singleElement().satisfies(event -> {
            assertThat(event.operationType()).isEqualTo(OperationType.UPDATE);
            assertThat(event.bizId()).isEqualTo("7");
            assertThat(event.content()).isEqualTo("调整角色数据权限");
        });
    }

    /**
     * 创建含一个邮箱条件的筛选分组
     *
     * @param value 筛选值，只应参与规则比较
     * @return {@link FilterExpression.Group} 筛选分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static FilterExpression.Group filter(String value) {
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("email");
        rule.setOperator(FilterOperator.EQ);
        rule.setValue(value);
        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.AND);
        group.setChildren(List.of(rule));
        return group;
    }

    /**
     * 创建一条自定义组织范围的授权请求
     *
     * @param ids 组织范围
     * @param filter 附加筛选
     * @return {@link SysRoleDataRuleAssignDTO} 授权请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static SysRoleDataRuleAssignDTO request(List<Long> ids, FilterExpression.Group filter) {
        SysRoleDataRuleAssignDTO.Item item = new SysRoleDataRuleAssignDTO.Item();
        item.setResourceCode("sales.order");
        item.setAction("READ");
        item.setScopeType("CUSTOM_ORG");
        item.setScopeIds(ids);
        item.setScopeFilter(filter);
        SysRoleDataRuleAssignDTO dto = new SysRoleDataRuleAssignDTO();
        dto.setRoleId(7L);
        dto.setVersion(0);
        dto.setRules(List.of(item));
        return dto;
    }
}
