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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import java.time.Instant;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import cn.zclabs.panova.modules.system.application.assembler.SysLoginSessionAssembler;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionStatus;
import cn.zclabs.panova.modules.system.domain.model.RefreshTokenRotation;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysLoginSessionDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysLoginSessionMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * 两种令牌轮换共用条件更新，同时保留各自对访问令牌和租户归属的修改范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
class SysLoginSessionRotationTest {

    @BeforeAll
    static void initializeTableMetadata() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "session-rotation");
        assistant.setCurrentNamespace(SysLoginSessionMapper.class.getName());
        TableInfoHelper.initTableInfo(assistant, SysLoginSessionDO.class);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @SuppressWarnings("unchecked")
    void rotationKeepsOldHashGuardAndWorkflowSpecificColumns(boolean switchTenant) {
        SysLoginSessionMapper mapper = mock(SysLoginSessionMapper.class);
        SysLoginSessionRepositoryImpl repository = new SysLoginSessionRepositoryImpl(mapper,
            mock(SysLoginSessionAssembler.class));
        Instant now = LocalDateTime.of(2026, 9, 13, 12, 0).toInstant(java.time.ZoneOffset.UTC);
        Instant expiresAt = now.plus(java.time.Duration.ofDays(7));
        RefreshTokenRotation rotation = new RefreshTokenRotation(11L, "old-refresh", "new-refresh", now, expiresAt);
        if (switchTenant) {
            repository.rotateOnSwitchTenant(rotation, 21L, 31L);
        } else {
            repository.rotateOnRefresh(rotation, "new-access");
        }
        ArgumentCaptor<LambdaUpdateWrapper<SysLoginSessionDO>> captor =
            ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), captor.capture());
        LambdaUpdateWrapper<SysLoginSessionDO> wrapper = captor.getValue();
        String where = wrapper.getSqlSegment();
        String assignments = wrapper.getSqlSet();
        Map<String, Object> params = wrapper.getParamNameValuePairs();
        assertBoundValue(where, "id", 11L, params);
        assertBoundValue(where, "status", LoginSessionStatus.ACTIVE.getCode(), params);
        assertBoundValue(where, "refresh_token_hash", "old-refresh", params);
        assertBoundValue(assignments, "refresh_token_hash", "new-refresh", params);
        assertBoundValue(assignments, "previous_refresh_hash", "old-refresh", params);
        assertBoundValue(assignments, "last_active_at", now, params);
        assertBoundValue(assignments, "updated_at", now, params);
        assertBoundValue(assignments, "expired_at", expiresAt, params);
        assertTrue(assignments.contains("version = version + 1"));
        if (switchTenant) {
            assertBoundValue(assignments, "tenant_id", 21L, params);
            assertBoundValue(assignments, "tenant_user_id", 31L, params);
            assertBoundValue(assignments, "context_type", 2, params);
            assertFalse(assignments.contains("access_token_hash"));
        } else {
            assertBoundValue(assignments, "access_token_hash", "new-access", params);
            assertFalse(assignments.contains("tenant_id"));
            assertFalse(assignments.contains("tenant_user_id"));
            assertFalse(assignments.contains("context_type"));
        }
        verifyNoMoreInteractions(mapper);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void missingOldHashNeverWrites(boolean switchTenant) {
        SysLoginSessionMapper mapper = mock(SysLoginSessionMapper.class);
        SysLoginSessionRepositoryImpl repository = new SysLoginSessionRepositoryImpl(mapper,
            mock(SysLoginSessionAssembler.class));
        Instant now = LocalDateTime.of(2026, 9, 13, 12, 0).toInstant(java.time.ZoneOffset.UTC);
        RefreshTokenRotation rotation = new RefreshTokenRotation(11L, "", "new-refresh", now,
            now.plus(java.time.Duration.ofDays(7)));
        int updated = switchTenant
            ? repository.rotateOnSwitchTenant(rotation, 21L, 31L)
            : repository.rotateOnRefresh(rotation, "new-access");
        assertEquals(0, updated);
        verifyNoInteractions(mapper);
    }

    /**
     * 核对列名与绑定值的对应关系，避免只检查参数存在却漏掉字段错配
     *
     * @param sql 条件或赋值片段
     * @param column 列名
     * @param expected 期望值
     * @param params MyBatis 绑定参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private static void assertBoundValue(String sql, String column, Object expected, Map<String, Object> params) {
        Pattern pattern = Pattern.compile(
            "\\b%s\\s*=\\s*#\\{ew\\.paramNameValuePairs\\.(MPGENVAL\\d+)\\}".formatted(column));
        Matcher matcher = pattern.matcher(sql);
        assertTrue(matcher.find(), () -> "列 %s 缺少绑定参数 %s".formatted(column, sql));
        assertEquals(expected, params.get(matcher.group(1)), column);
    }
}
