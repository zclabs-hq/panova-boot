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
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserTableLayoutResetDTO;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserTableLayoutSaveDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserTableLayoutVO;
import cn.zclabs.panova.modules.system.domain.repository.SysUserTableLayoutRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserTableLayoutRepository.StoredTableLayout;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 表格列布局按用户与工作区隔离，保存与重置按版本条件写且不清理用户上下文缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-28
 */
@ExtendWith(MockitoExtension.class)
class SysUserTableLayoutServiceCacheTest {

    /**
     * 测试用户 ID
     */
    private static final Long USER_ID = 7L;

    /**
     * 测试租户 ID
     */
    private static final Long TENANT_ID = 9L;

    @Mock
    private SysUserTableLayoutRepository sysUserTableLayoutRepository;

    @Mock
    private UserContextCache userContextCache;

    @InjectMocks
    private SysUserTableLayoutService sysUserTableLayoutService;

    @BeforeEach
    void setCaller() {
        WorkspaceTestSupport.bindUser(new UserContext(USER_ID, "admin", "管理员", null, null, List.of(), List.of(),
            List.of(), null, null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(),
            TimeZones.DEFAULT_ID, null, null));
        WorkspaceTestSupport.enter(TENANT_ID);
    }

    @AfterEach
    void clearCaller() {
        UserContextHolder.clear();
    }

    @Test
    void saveAndResetDoNotEvictUserContextCacheAndReturnActualVersions() {
        when(sysUserTableLayoutRepository.updateLayout(eq(USER_ID), eq(TENANT_ID), eq("orders"), any(), eq(0)))
            .thenReturn(true);
        when(sysUserTableLayoutRepository.resetLayout(USER_ID, TENANT_ID, "orders", 1)).thenReturn(true);
        when(sysUserTableLayoutRepository.resetLayout(USER_ID, TENANT_ID, "orders", 2)).thenReturn(true);

        SysUserTableLayoutSaveDTO firstSave = saveDto("orders", null, List.of("name"));
        SysUserTableLayoutVO created = sysUserTableLayoutService.saveCurrentUserLayout(firstSave);
        assertThat(created.version()).isZero();
        assertThat(created.columnOrder()).containsExactly("name");

        SysUserTableLayoutVO updated = sysUserTableLayoutService.saveCurrentUserLayout(
            saveDto("orders", 0, List.of("code")));
        assertThat(updated.version()).isEqualTo(1);

        SysUserTableLayoutVO clearedByEmptySave = sysUserTableLayoutService.saveCurrentUserLayout(
            saveDto("orders", 1, null));
        assertThat(clearedByEmptySave.version()).isEqualTo(2);
        assertThat(clearedByEmptySave.columnOrder()).isNull();

        SysUserTableLayoutVO reset = sysUserTableLayoutService.removeCurrentUserLayout(
            new SysUserTableLayoutResetDTO("orders", 2));
        assertThat(reset.version()).isEqualTo(3);

        verify(sysUserTableLayoutRepository).insertLayout(eq(USER_ID), eq(TENANT_ID), eq("orders"),
            argThat(json -> !json.contains("tableKey") && !json.contains("version")));
        verify(sysUserTableLayoutRepository).updateLayout(eq(USER_ID), eq(TENANT_ID), eq("orders"),
            argThat(json -> !json.contains("tableKey") && !json.contains("version")), eq(0));
        verify(sysUserTableLayoutRepository).resetLayout(USER_ID, TENANT_ID, "orders", 1);
        verify(sysUserTableLayoutRepository).resetLayout(USER_ID, TENANT_ID, "orders", 2);
        verifyNoInteractions(userContextCache);
    }

    @Test
    void saveRejectsMissingVersionKeyAndMapsFirstInsertConflict() {
        SysUserTableLayoutSaveDTO missingVersion = new SysUserTableLayoutSaveDTO();
        missingVersion.setTableKey("orders");
        missingVersion.setColumnOrder(List.of("name"));
        assertThatThrownBy(() -> sysUserTableLayoutService.saveCurrentUserLayout(missingVersion))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.BAD_REQUEST));

        doThrow(new DuplicateKeyException("duplicate"))
            .when(sysUserTableLayoutRepository)
            .insertLayout(eq(USER_ID), eq(TENANT_ID), eq("orders"), any());
        assertThatThrownBy(() -> sysUserTableLayoutService.saveCurrentUserLayout(
            saveDto("orders", null, List.of("name"))))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));

        when(sysUserTableLayoutRepository.updateLayout(eq(USER_ID), eq(TENANT_ID), eq("orders"), any(), eq(3)))
            .thenReturn(false);
        assertThatThrownBy(() -> sysUserTableLayoutService.saveCurrentUserLayout(
            saveDto("orders", 3, List.of("name"))))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));
    }

    @Test
    void ignoresStoredPinningWithoutLosingUserPreferences() {
        String stored = """
            {"columnSizing":{"billNo":240},"columnPinning":{"end":["actions"]},"columnVisibility":{"amount":false}}
            """;
        when(sysUserTableLayoutRepository.findByScope(USER_ID, TENANT_ID, "orders"))
            .thenReturn(new StoredTableLayout(stored, 7));

        SysUserTableLayoutVO layout = sysUserTableLayoutService.getCurrentUserLayout("orders");

        assertThat(layout.version()).isEqualTo(7);
        assertThat(layout.columnSizing()).containsEntry("billNo", 240);
        assertThat(layout.columnVisibility()).containsEntry("amount", false);
        assertThat(JsonUtils.toJson(layout)).doesNotContain("columnPinning");
    }

    @Test
    void getCurrentUserLayoutSeparatesPlatformAndTenantAndFallsBackOnCorruptJson() {
        when(sysUserTableLayoutRepository.findByScope(USER_ID, TENANT_ID, "orders"))
            .thenReturn(new StoredTableLayout("{broken-json", 4));
        SysUserTableLayoutVO corrupt = sysUserTableLayoutService.getCurrentUserLayout("orders");
        assertThat(corrupt.version()).isEqualTo(4);
        assertThat(corrupt.columnOrder()).isNull();
        verify(sysUserTableLayoutRepository, org.mockito.Mockito.never())
            .updateLayout(anyLong(), any(), any(), any(), any());

        // 元素类型损坏（非整数列宽、非字符串列 ID）同样应回退为仅含版本号的默认布局
        when(sysUserTableLayoutRepository.findByScope(USER_ID, TENANT_ID, "orders"))
            .thenReturn(new StoredTableLayout("{\"columnSizing\":{\"billNo\":\"bad\"}}", 5));
        SysUserTableLayoutVO badSizing = sysUserTableLayoutService.getCurrentUserLayout("orders");
        assertThat(badSizing.version()).isEqualTo(5);
        assertThat(badSizing.columnSizing()).isNull();

        when(sysUserTableLayoutRepository.findByScope(USER_ID, TENANT_ID, "orders"))
            .thenReturn(new StoredTableLayout("{\"columnOrder\":[123]}", 6));
        SysUserTableLayoutVO badOrder = sysUserTableLayoutService.getCurrentUserLayout("orders");
        assertThat(badOrder.version()).isEqualTo(6);
        assertThat(badOrder.columnOrder()).isNull();

        WorkspaceTestSupport.enter(null);
        when(sysUserTableLayoutRepository.findByScope(USER_ID, null, "orders"))
            .thenReturn(new StoredTableLayout(null, 2));
        SysUserTableLayoutVO platform = sysUserTableLayoutService.getCurrentUserLayout("orders");
        assertThat(platform.version()).isEqualTo(2);
        assertThat(platform.columnOrder()).isNull();
    }

    private static SysUserTableLayoutSaveDTO saveDto(String tableKey, Integer version, List<String> columnOrder) {
        SysUserTableLayoutSaveDTO dto = new SysUserTableLayoutSaveDTO();
        dto.setTableKey(tableKey);
        dto.setVersion(version);
        dto.setColumnOrder(columnOrder);
        return dto;
    }
}
