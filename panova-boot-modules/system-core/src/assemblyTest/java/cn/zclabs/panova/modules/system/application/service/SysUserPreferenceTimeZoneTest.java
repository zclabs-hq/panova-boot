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
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserPreferenceUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysUserPreferenceSettingVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.UserPreferenceSetting;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 个人时区保存和恢复默认只在事务提交后清当前用户上下文
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-08
 */
class SysUserPreferenceTimeZoneTest {

    /** 测试用户 ID */
    private static final long USER_ID = 7L;

    /** 用户仓储替身，模拟偏好字段的读写 */
    private SysUserRepository sysUserRepository;
    /** 设置转换器替身 */
    private SysSettingAssembler sysSettingAssembler;
    /** 请求参数校验器 */
    private Validator validator;
    /** 用户上下文缓存替身 */
    private UserContextCache userContextCache;
    /** 被测应用服务 */
    private SysUserPreferenceService service;

    /**
     * 准备不访问数据库的偏好服务，并把当前线程固定成这名用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @BeforeEach
    void setUp() {
        sysUserRepository = mock(SysUserRepository.class);
        SysSettingRuntimeService runtime = mock(SysSettingRuntimeService.class);
        sysSettingAssembler = mock(SysSettingAssembler.class);
        validator = mock(Validator.class);
        userContextCache = mock(UserContextCache.class);
        service = new SysUserPreferenceService(sysUserRepository, runtime, sysSettingAssembler, validator,
            userContextCache);
        when(runtime.getCurrentSettings()).thenReturn(null);
        when(validator.validate(any())).thenReturn(Set.of());
        when(sysSettingAssembler.toVO(any(UserPreferenceSetting.class))).thenAnswer(invocation -> toView(invocation.getArgument(0)));
        SysUser user = mock(SysUser.class);
        when(user.getPreferences()).thenReturn(null);
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);
        when(sysUserRepository.updatePreferencesByMerge(eq(USER_ID), any())).thenReturn(true);
        UserContextHolder.set(context(TimeZones.DEFAULT_ID));
    }

    /**
     * 清掉手动打开的事务线程状态，以及本测试写入的用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clear();
        UserContextHolder.clear();
    }

    /**
     * 提交前不删缓存；提交后删除该用户全部分区，并把当前线程改成新时区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void saveEvictsCurrentUserAfterCommit() {
        beginTransaction();
        service.updateCurrentPreference(preference(null, "Asia/Tokyo"));
        verify(userContextCache, never()).evict(anyLong());
        commit();
        verify(userContextCache).evict(USER_ID);
        assertEquals("Asia/Tokyo", UserContextHolder.peek().timeZone());
    }

    /**
     * 回滚不执行提交回调，缓存和当前线程都保持原时区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void rollbackSkipsEvict() {
        beginTransaction();
        service.updateCurrentPreference(preference(null, "Asia/Tokyo"));
        rollback();
        verify(userContextCache, never()).evict(anyLong());
        assertEquals(TimeZones.DEFAULT_ID, UserContextHolder.peek().timeZone());
    }

    /**
     * 只改外观时不登记用户上下文失效
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void appearanceChangeDoesNotEvict() {
        beginTransaction();
        service.updateCurrentPreference(preference("dark", null));
        commit();
        verify(userContextCache, never()).evict(anyLong());
        assertEquals(TimeZones.DEFAULT_ID, UserContextHolder.peek().timeZone());
    }

    /**
     * 恢复个人默认同样等到提交后，再清当前用户并回到基线时区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void resetEvictsCurrentUserAfterCommit() {
        UserContextHolder.set(context("Asia/Tokyo"));
        beginTransaction();
        service.removeCurrentPreference();
        verify(userContextCache, never()).evict(anyLong());
        commit();
        verify(userContextCache).evict(USER_ID);
        assertEquals(TimeZones.DEFAULT_ID, UserContextHolder.peek().timeZone());
    }

    /**
     * 打开一个尚未提交的事务，让缓存失效先登记、后执行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static void beginTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }

    /**
     * 按登记顺序执行提交回调
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static void commit() {
        List<TransactionSynchronization> synchronizations = List.copyOf(TransactionSynchronizationManager.getSynchronizations());
        synchronizations.forEach(TransactionSynchronization::afterCommit);
    }

    /**
     * 通知事务已回滚；提交回调不应运行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static void rollback() {
        List<TransactionSynchronization> synchronizations = List.copyOf(TransactionSynchronizationManager.getSynchronizations());
        synchronizations.forEach(synchronization -> synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
    }

    /**
     * 构造只带用户编号和时区的上下文，其余身份字段留空
     *
     * @param timeZone 当前线程使用的时区
     * @return {@link UserContext} 测试用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static UserContext context(String timeZone) {
        return new UserContext(USER_ID, "user", "user", null, null, List.of(), List.of(), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), timeZone, null, null);
    }

    /**
     * 组装一次偏好提交；主题和时区可以只填其中一个
     *
     * @param themeMode 主题；不改时为空
     * @param timeZone  时区；不改时为空
     * @return {@link SysUserPreferenceUpdateDTO} 稀疏更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysUserPreferenceUpdateDTO preference(String themeMode, String timeZone) {
        return new SysUserPreferenceUpdateDTO(themeMode, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
            null, null, null, null, null, timeZone);
    }

    /**
     * 把校验后的偏好记录转换成接口响应结构
     *
     * @param setting 已通过校验的偏好
     * @return {@link SysUserPreferenceSettingVO} 与记录字段一致的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysUserPreferenceSettingVO toView(UserPreferenceSetting setting) {
        return new SysUserPreferenceSettingVO(setting.themeMode(), setting.colorScheme(), setting.grayscale(), setting.colorWeak(),
            setting.appSize(), setting.fontFamily(), setting.fontWeightMode(), setting.radius(), setting.layout(), setting.navMode(), setting.headerFullWidth(), setting.sidebarWidth(), setting.sidebarDark(),
            setting.headerDark(), setting.locale(), setting.searchVisible(), setting.multiTabVisible(),
            setting.multiTabDraggable(), setting.multiTabMiddleClose(), setting.multiTabMode(),
            setting.multiTabGrouped(), setting.multiTabNumbered(), setting.timeZone());
    }
}
