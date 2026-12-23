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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.application.dto.dashboard.SysUserDashboardLayoutSaveDTO;
import cn.zclabs.panova.modules.system.controller.vo.dashboard.SysUserDashboardLayoutVO;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDashboardLayoutRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 个人工作台布局服务测试，覆盖默认读取、跨租户隔离、宽度档位校验与重置恢复
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
class SysUserDashboardLayoutServiceTest {

    /**
     * 工作台布局仓储替身
     */
    private final SysUserDashboardLayoutRepository repository = mock(SysUserDashboardLayoutRepository.class);

    /**
     * 被测工作台布局服务
     */
    private SysUserDashboardLayoutService service;

    @BeforeEach
    void setUp() {
        service = new SysUserDashboardLayoutService(repository);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void returnsDefaultWhenNoCustomLayoutExists() {
        WorkspaceTestSupport.enter(null);
        Long userId = UserContextHolder.userId();
        when(repository.findLayout(userId, WorkspaceType.PLATFORM, null)).thenReturn(null);

        SysUserDashboardLayoutVO layout = service.getCurrentUserLayout();

        assertThat(layout.workspaceType()).isEqualTo(WorkspaceType.PLATFORM.getCode());
        assertThat(layout.customized()).isFalse();
        assertThat(layout.widgets()).isEmpty();
        assertThat(layout.version()).isNull();
    }

    @Test
    void returnsVersionForResetRowWithNullLayoutConfig() {
        WorkspaceTestSupport.enter(null);
        Long userId = UserContextHolder.userId();
        when(repository.findLayout(userId, WorkspaceType.PLATFORM, null))
            .thenReturn(new SysUserDashboardLayoutRepository.StoredLayout(null, 4));

        SysUserDashboardLayoutVO layout = service.getCurrentUserLayout();

        assertThat(layout.customized()).isFalse();
        assertThat(layout.widgets()).isEmpty();
        assertThat(layout.version()).isEqualTo(4);
    }

    @Test
    void savesAndIsolatesLayoutPerTenantWorkspace() {
        WorkspaceTestSupport.enter(101L);
        Long userId = UserContextHolder.userId();

        SysUserDashboardLayoutSaveDTO dto = new SysUserDashboardLayoutSaveDTO();
        dto.setWorkspaceType(WorkspaceType.TENANT.getCode());
        dto.setVersion(null);
        dto.setWidgets(List.of(
            widgetItem("system.workspace-summary", true, 12),
            widgetItem("sales.order-overview", true, 6),
            widgetItem("sales.order-overview", false, 4)));

        SysUserDashboardLayoutVO saved = service.saveCurrentUserLayout(dto);

        assertThat(saved.customized()).isTrue();
        assertThat(saved.version()).isEqualTo(0);
        assertThat(saved.widgets()).hasSize(2);
        assertThat(saved.widgets().getFirst().widgetKey()).isEqualTo("system.workspace-summary");
        assertThat(saved.widgets().get(1).widgetKey()).isEqualTo("sales.order-overview");
        assertThat(saved.widgets().get(1).span()).isEqualTo(6);

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(repository).insertLayout(eq(userId), eq(WorkspaceType.TENANT), eq(101L), captor.capture());
        assertThat(captor.getValue())
            .contains("\"widgetKey\":\"system.workspace-summary\"")
            .contains("\"widgetKey\":\"sales.order-overview\"");
    }

    @Test
    void treatsMissingOrNullVersionAsFirstInsertAndRejectsStaleOrDuplicateInsert() {
        WorkspaceTestSupport.enter(101L);
        Long userId = UserContextHolder.userId();
        JsonMapper mapper = JsonMapper.builder().build();

        doThrow(new DuplicateKeyException("dup")).when(repository)
            .insertLayout(eq(userId), eq(WorkspaceType.TENANT), eq(101L), any());
        SysUserDashboardLayoutSaveDTO missing = mapper.readValue(
            "{\"workspaceType\":2,\"widgets\":[]}", SysUserDashboardLayoutSaveDTO.class);
        assertThatThrownBy(() -> service.saveCurrentUserLayout(missing))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));

        SysUserDashboardLayoutSaveDTO explicitNull = mapper.readValue(
            "{\"workspaceType\":2,\"widgets\":[],\"version\":null}", SysUserDashboardLayoutSaveDTO.class);
        assertThatThrownBy(() -> service.saveCurrentUserLayout(explicitNull))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));

        SysUserDashboardLayoutSaveDTO emptyUpdate = mapper.readValue(
            "{\"workspaceType\":2,\"widgets\":[],\"version\":2}", SysUserDashboardLayoutSaveDTO.class);
        when(repository.updateLayout(userId, WorkspaceType.TENANT, 101L, null, 2)).thenReturn(true);
        SysUserDashboardLayoutVO cleared = service.saveCurrentUserLayout(emptyUpdate);
        assertThat(cleared.customized()).isFalse();
        assertThat(cleared.version()).isEqualTo(3);

        SysUserDashboardLayoutSaveDTO staleUpdate = mapper.readValue(
            "{\"workspaceType\":2,\"widgets\":[],\"version\":1}", SysUserDashboardLayoutSaveDTO.class);
        when(repository.updateLayout(userId, WorkspaceType.TENANT, 101L, null, 1)).thenReturn(false);
        assertThatThrownBy(() -> service.saveCurrentUserLayout(staleUpdate))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));
        verify(repository, never()).insertLayout(eq(userId), eq(WorkspaceType.TENANT), eq(101L), eq("[]"));
    }

    @Test
    void skipsOneMalformedStoredWidgetAndKeepsTheOthersInOrder() {
        WorkspaceTestSupport.enter(101L);
        Long userId = UserContextHolder.userId();
        String stored = """
            [{"widgetKey":"first","visible":true,"span":6},
             {"widgetKey":"old","visible":true,"span":"unknown"},
             {"widgetKey":"last","visible":false,"span":3}]
            """;
        when(repository.findLayout(userId, WorkspaceType.TENANT, 101L))
            .thenReturn(new SysUserDashboardLayoutRepository.StoredLayout(stored, 2));

        SysUserDashboardLayoutVO layout = service.getCurrentUserLayout();
        assertThat(layout.version()).isEqualTo(2);
        assertThat(layout.widgets()).containsExactly(
            new SysUserDashboardLayoutVO.WidgetItem("first", true, 6),
            new SysUserDashboardLayoutVO.WidgetItem("last", false, 3));
    }

    @Test
    void rejectsMismatchedWorkspaceType() {
        WorkspaceTestSupport.enter(101L);

        SysUserDashboardLayoutSaveDTO dto = new SysUserDashboardLayoutSaveDTO();
        dto.setWorkspaceType(WorkspaceType.PLATFORM.getCode());
        dto.setVersion(0);
        dto.setWidgets(List.of(widgetItem("system.platform-metrics", true, 12)));

        assertThatThrownBy(() -> service.saveCurrentUserLayout(dto))
            .isInstanceOf(BizException.class)
            .hasMessageContaining("system.dashboard.layout.workspace-mismatch");
        verify(repository, never()).insertLayout(any(), any(), any(), any());
        verify(repository, never()).updateLayout(any(), any(), any(), any(), any());
    }

    @Test
    void rejectsInvalidColumnSpan() {
        WorkspaceTestSupport.enter(null);

        SysUserDashboardLayoutSaveDTO dto = new SysUserDashboardLayoutSaveDTO();
        dto.setWorkspaceType(WorkspaceType.PLATFORM.getCode());
        dto.setVersion(0);
        dto.setWidgets(List.of(widgetItem("system.platform-metrics", true, 5)));

        assertThatThrownBy(() -> service.saveCurrentUserLayout(dto))
            .isInstanceOf(BizException.class)
            .hasMessageContaining("system.dashboard.layout.span.invalid");
        verify(repository, never()).insertLayout(any(), any(), any(), any());
        verify(repository, never()).updateLayout(any(), any(), any(), any(), any());
    }

    @Test
    void resetsCurrentWorkspaceLayoutWithVersionAndReturnsNewVersion() {
        WorkspaceTestSupport.enter(202L);
        Long userId = UserContextHolder.userId();
        when(repository.resetLayout(userId, WorkspaceType.TENANT, 202L, 3)).thenReturn(true);

        SysUserDashboardLayoutVO reset = service.removeCurrentUserLayout(3);

        verify(repository).resetLayout(userId, WorkspaceType.TENANT, 202L, 3);
        assertThat(reset.customized()).isFalse();
        assertThat(reset.version()).isEqualTo(4);
    }

    @Test
    void resetsLayoutWithNullVersionWhenAbsentAndRejectsWhenRowExists() {
        WorkspaceTestSupport.enter(202L);
        Long userId = UserContextHolder.userId();
        when(repository.findLayout(userId, WorkspaceType.TENANT, 202L)).thenReturn(null);

        SysUserDashboardLayoutVO reset = service.removeCurrentUserLayout(null);

        assertThat(reset.customized()).isFalse();
        assertThat(reset.widgets()).isEmpty();
        assertThat(reset.version()).isNull();
        verify(repository, never()).resetLayout(any(), any(), any(), any());

        when(repository.findLayout(userId, WorkspaceType.TENANT, 202L))
            .thenReturn(new SysUserDashboardLayoutRepository.StoredLayout("[]", 0));
        assertThatThrownBy(() -> service.removeCurrentUserLayout(null))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));
    }

    @Test
    void beanValidationRejectsNullWidgetElementWithLocalizedKey() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            SysUserDashboardLayoutSaveDTO dto = new SysUserDashboardLayoutSaveDTO();
            dto.setWorkspaceType(WorkspaceType.PLATFORM.getCode());
            dto.setWidgets(Arrays.asList((SysUserDashboardLayoutSaveDTO.WidgetItem) null));

            Set<ConstraintViolation<SysUserDashboardLayoutSaveDTO>> violations = factory.getValidator().validate(dto);

            assertThat(violations)
                .extracting(ConstraintViolation::getMessageTemplate)
                .contains("{system.dashboard.layout.validation.widget.required}");
        }
    }

    private SysUserDashboardLayoutSaveDTO.WidgetItem widgetItem(String key, boolean visible, int span) {
        SysUserDashboardLayoutSaveDTO.WidgetItem item = new SysUserDashboardLayoutSaveDTO.WidgetItem();
        item.setWidgetKey(key);
        item.setVisible(visible);
        item.setSpan(span);
        return item;
    }
}
