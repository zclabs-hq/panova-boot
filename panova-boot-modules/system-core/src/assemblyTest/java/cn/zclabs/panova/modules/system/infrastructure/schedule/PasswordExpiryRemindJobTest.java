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

package cn.zclabs.panova.modules.system.infrastructure.schedule;

import cn.zclabs.panova.common.context.OriginContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.i18n.I18nTestSupport;
import cn.zclabs.panova.infrastructure.job.PanovaJobContext;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.application.service.SysSettingRuntimeService;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.PasswordSetting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 密码到期提醒任务：永不过期时跳过，命中用户在所属的每个工作区各发一条，邮件只随第一条，单个失败不中断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@ExtendWith(MockitoExtension.class)
class PasswordExpiryRemindJobTest {

    /** 90 天有效期、到期前 7 天提醒的策略 */
    private static final PasswordSetting POLICY = new PasswordSetting(8, true, true, true, false, 90, 7, false);

    @Mock
    private SysSettingRuntimeService sysSettingRuntimeService;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysTenantRepository sysTenantRepository;

    @Mock
    private SysMessageApi sysMessageApi;

    /** 当前测试对应的任务执行上下文 */
    private PanovaJobContext jobContext;

    /** 被测任务 */
    private PasswordExpiryRemindJob job;

    @BeforeEach
    void setUp() {
        I18nTestSupport.initialize();
        jobContext = new PanovaJobContext(1L, null, 1L, 1L, null, 0, 1);
        PanovaJobContext.set(jobContext);
        job = new PasswordExpiryRemindJob(sysSettingRuntimeService, sysTenantRepository, sysUserRepository,
            sysMessageApi);
    }

    @AfterEach
    void tearDown() {
        PanovaJobContext.clear();
    }

    @Test
    void neverExpiringPolicySkipsTheScan() {
        when(sysSettingRuntimeService.getPasswordPolicy())
            .thenReturn(new PasswordSetting(8, true, true, true, false, 0, 7, false));

        job.remindOnSchedule();

        verifyNoInteractions(sysUserRepository, sysTenantRepository, sysMessageApi);
        assertEquals(PanovaJobContext.HANDLE_CODE_SUCCESS, jobContext.getHandleCode());
        assertNull(OriginContextHolder.get());
    }

    @Test
    void remindsEachWorkspaceMemberAndEmailsOnlyOnce() {
        SysUser expiring = user(1L, Instant.now().minus(Duration.ofDays(85).plusHours(1)), null);
        Instant created = Instant.now().minus(Duration.ofDays(100));
        SysUser expired = user(2L, null, created);
        when(sysSettingRuntimeService.getPasswordPolicy()).thenReturn(POLICY);
        when(sysUserRepository.findPasswordExpiringUsers(any())).thenReturn(List.of(expiring, expired));
        when(sysTenantRepository.findUsableIds()).thenReturn(List.of(10L));
        when(sysUserRepository.findActiveWorkspaceMemberIds(null, List.of(1L, 2L))).thenReturn(List.of(1L));
        when(sysUserRepository.findActiveWorkspaceMemberIds(10L, List.of(1L, 2L))).thenReturn(List.of(1L, 2L));
        List<Long> sentIn = new ArrayList<>();
        when(sysMessageApi.send(any())).thenAnswer(invocation -> {
            assertEquals("password-expiry-remind", OriginContextHolder.get().jobName());
            sentIn.add(UserContextHolder.tenantId());
            return 1L;
        });

        job.remindOnSchedule();

        // 有效期 90 天并提前 7 天提醒，密码起算时间至少在 83 天前才纳入提醒
        ArgumentCaptor<Instant> anchorBefore = ArgumentCaptor.forClass(Instant.class);
        verify(sysUserRepository).findPasswordExpiringUsers(anchorBefore.capture());
        Instant expected = Instant.now().minus(Duration.ofDays(83));
        assertFalse(anchorBefore.getValue().isAfter(expected));
        assertTrue(anchorBefore.getValue().isAfter(expected.minusSeconds(60)));

        // 用户 1 在平台和租户 10 都有成员身份，用户 2 只在租户 10 收到提醒
        ArgumentCaptor<MessageSendCommandDTO> commands = ArgumentCaptor.forClass(MessageSendCommandDTO.class);
        verify(sysMessageApi, times(3)).send(commands.capture());
        assertEquals(Arrays.asList(null, 10L, 10L), sentIn);
        List<MessageSendCommandDTO> sent = commands.getAllValues();

        MessageSendCommandDTO platformFirst = sent.get(0);
        Instant expireAt = expiring.passwordAnchor().plus(Duration.ofDays(90));
        assertEquals("auth.password.expiring", platformFirst.sceneCode());
        assertEquals("1:" + expireAt.atZone(TimeZones.DEFAULT_ZONE).toLocalDate(), platformFirst.bizKey());
        assertEquals(5L, platformFirst.variables().get("daysRemaining"));
        assertEquals(expireAt, platformFirst.variables().get("expireDate"));
        assertEquals(List.of(1L), platformFirst.userIds());
        assertTrue(platformFirst.channels().isEmpty());

        // 用户 1 在第二个工作区只收到站内信，避免重复发送邮件
        assertEquals(Set.of(MessageChannel.IN_APP), sent.get(1).channels());
        assertEquals(platformFirst.bizKey(), sent.get(1).bizKey());

        // 用户 2 未修改过密码，按账号创建时间计算到期日，已过期时剩余天数为 0
        MessageSendCommandDTO expiredCommand = sent.get(2);
        assertEquals("2:" + created.plus(Duration.ofDays(90)).atZone(TimeZones.DEFAULT_ZONE).toLocalDate(),
            expiredCommand.bizKey());
        assertEquals(0L, expiredCommand.variables().get("daysRemaining"));
        assertTrue(expiredCommand.channels().isEmpty());
        assertEquals(PanovaJobContext.HANDLE_CODE_SUCCESS, jobContext.getHandleCode());
        assertNull(OriginContextHolder.get());
    }

    @Test
    void emptyWindowSendsNothing() {
        when(sysSettingRuntimeService.getPasswordPolicy()).thenReturn(POLICY);
        when(sysUserRepository.findPasswordExpiringUsers(any())).thenReturn(List.of());

        job.remindOnSchedule();

        verifyNoInteractions(sysTenantRepository, sysMessageApi);
        verify(sysUserRepository, never()).findActiveWorkspaceMemberIds(any(), any());
        assertEquals(PanovaJobContext.HANDLE_CODE_SUCCESS, jobContext.getHandleCode());
    }

    @Test
    void continuesAfterOneFailureButReportsFailedRun() {
        SysUser first = user(1L, Instant.now().minus(Duration.ofDays(85)), null);
        SysUser second = user(2L, Instant.now().minus(Duration.ofDays(86)), null);
        when(sysSettingRuntimeService.getPasswordPolicy()).thenReturn(POLICY);
        when(sysUserRepository.findPasswordExpiringUsers(any())).thenReturn(List.of(first, second));
        when(sysTenantRepository.findUsableIds()).thenReturn(List.of());
        when(sysUserRepository.findActiveWorkspaceMemberIds(null, List.of(1L, 2L))).thenReturn(List.of(1L, 2L));
        when(sysMessageApi.send(any())).thenAnswer(invocation -> {
            MessageSendCommandDTO command = invocation.getArgument(0);
            if (command.userIds().contains(1L)) {
                throw new IllegalStateException("test failure");
            }
            return 2L;
        });

        assertThrows(IllegalStateException.class, () -> job.remindOnSchedule());

        verify(sysMessageApi, times(2)).send(any());
        assertEquals(PanovaJobContext.HANDLE_CODE_FAIL, jobContext.getHandleCode());
        assertNull(OriginContextHolder.get());
    }

    /**
     * 构造一个启用用户
     *
     * @param id                     用户 ID
     * @param lastPasswordUpdateTime 最近改密时间，可为空
     * @param createdAt              建号时间，可为空
     * @return {@link SysUser} 用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static SysUser user(Long id, Instant lastPasswordUpdateTime, Instant createdAt) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setLastPasswordUpdateTime(lastPasswordUpdateTime);
        user.setCreatedAt(createdAt);
        return user;
    }
}
