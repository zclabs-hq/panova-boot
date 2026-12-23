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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.security.BizAccessProvider;
import cn.zclabs.panova.modules.log.api.dto.OperationTaskAccessDTO;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.domain.entity.LogOperation;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogOperationRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/**
 * 验证操作日志关联任务的跨模块只读访问权限、工作区隔离与 taskId 解析
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class LogOperationTaskApiServiceTest {

    /**
     * 模拟操作日志仓储
     */
    private final LogOperationRepository repository = mock(LogOperationRepository.class);

    /**
     * 模拟工作区可见范围检查
     */
    private final LogQueryGuard guard = mock(LogQueryGuard.class);

    /**
     * 模拟业务单据读权限检查
     */
    private final BizAccessProvider accessProvider = mock(BizAccessProvider.class);

    /**
     * 被测跨模块接口实现
     */
    private final LogOperationTaskApiService service =
        new LogOperationTaskApiService(repository, guard, List.of(accessProvider));

    @Test
    void returnsEmptyWhenOperationMissingOrWithoutTaskId() {
        UUID missingId = UUID.randomUUID();
        UUID plainId = UUID.randomUUID();
        LogQueryScope scope = LogQueryScope.tenant(88L);
        when(guard.currentScope()).thenReturn(scope);
        when(repository.findOperation(missingId, scope)).thenReturn(Optional.empty());
        when(repository.findOperation(plainId, scope)).thenReturn(
            Optional.of(operation(plainId, 88L, "100", "SO-100", "{\"source\":\"page\"}")));

        assertThat(service.getTaskAccess(null)).isEmpty();
        assertThat(service.getTaskAccess(missingId)).isEmpty();
        assertThat(service.getTaskAccess(plainId)).isEmpty();
        verifyNoInteractions(accessProvider);
    }

    @Test
    void grantsAccessWhenUserHasOperationDetailPermission() {
        UUID opId = UUID.randomUUID();
        LogQueryScope scope = LogQueryScope.tenant(88L);
        when(guard.currentScope()).thenReturn(scope);
        when(repository.findOperation(opId, scope)).thenReturn(
            Optional.of(operation(opId, 88L, null, "SO-100", "{\"taskId\":\"501\"}")));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("log:operation:detail")).thenReturn(true);

            Optional<OperationTaskAccessDTO> result = service.getTaskAccess(opId);

            assertThat(result).contains(OperationTaskAccessDTO.builder()
                .operationId(opId)
                .taskId(501L)
                .bizId(null)
                .bizNo("SO-100")
                .tenantId(88L)
                .accessible(true)
                .build());
            verifyNoInteractions(accessProvider);
        }
    }

    @Test
    void checksBizAccessProviderWhenOnlyOperationHistoryPermissionPresent() {
        UUID opId = UUID.randomUUID();
        LogQueryScope scope = LogQueryScope.tenant(88L);
        when(guard.currentScope()).thenReturn(scope);
        when(repository.findOperation(opId, scope)).thenReturn(
            Optional.of(operation(opId, 88L, "9001", "SO-9001", "{\"taskId\":601}")));
        when(accessProvider.canRead(9001L)).thenReturn(true, false);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("log:operation:detail")).thenReturn(false);
            stp.when(() -> StpUtil.hasPermission("log:operation-history:view")).thenReturn(true);

            Optional<OperationTaskAccessDTO> allowed = service.getTaskAccess(opId);
            Optional<OperationTaskAccessDTO> denied = service.getTaskAccess(opId);

            assertThat(allowed).hasValueSatisfying(dto -> {
                assertThat(dto.taskId()).isEqualTo(601L);
                assertThat(dto.bizId()).isEqualTo(9001L);
                assertThat(dto.accessible()).isTrue();
            });
            assertThat(denied).hasValueSatisfying(dto -> assertThat(dto.accessible()).isFalse());
            verify(repository, org.mockito.Mockito.times(2)).findOperation(opId, scope);
        }
    }

    /**
     * 构造测试用操作日志实体
     *
     * @param id       日志主键
     * @param tenantId 租户 ID
     * @param bizId    业务单据 ID
     * @param bizNo    业务单号
     * @param extra    附加 JSON
     * @return {@link LogOperation} 操作日志实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static LogOperation operation(UUID id, Long tenantId, String bizId, String bizNo, String extra) {
        Instant now = Instant.now();
        return new LogOperation(id, bizId, bizNo, OperationType.EXECUTE, "导入数据", null,
            now, now, 7L, "测试用户", tenantId, "API", "trace-1", null, "{}", extra);
    }
}
