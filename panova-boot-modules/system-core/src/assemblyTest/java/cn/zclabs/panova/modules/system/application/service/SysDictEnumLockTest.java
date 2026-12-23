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

import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.application.assembler.SysDictAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysDictItemAssembler;
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemUpdateDTO;
import cn.zclabs.panova.modules.system.application.guard.SysDictGuard;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;
import cn.zclabs.panova.modules.system.domain.entity.SysDictItem;
import cn.zclabs.panova.modules.system.domain.repository.SysDictItemRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysDictRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.DictCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 绑定枚举的字典：平台管理员也不能改值、停用或删除枚举中的值，不能新增枚举外的值，也不能删除字典；
 * 文案可以改，库里多出的旧值可以停用和删除，未绑定的字典不受影响
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
class SysDictEnumLockTest {

    /**
     * 字典项转换器
     */
    private final SysDictItemAssembler itemAssembler = mock(SysDictItemAssembler.class);

    /**
     * 字典项仓储
     */
    private final SysDictItemRepository itemRepository = mock(SysDictItemRepository.class);

    /**
     * 字典仓储
     */
    private final SysDictRepository dictRepository = mock(SysDictRepository.class);

    /**
     * 当前用户身份，默认是平台管理员
     */
    private final UserGuard userGuard = mock(UserGuard.class);

    /**
     * 待测字典项服务
     */
    private SysDictItemService itemService;

    /**
     * 待测字典服务
     */
    private SysDictService dictService;

    @BeforeEach
    void setUp() {
        OperationLogRecorder operationLog = mock(OperationLogRecorder.class, RETURNS_DEEP_STUBS);
        DictCache dictCache = mock(DictCache.class);
        itemService = new SysDictItemService(itemAssembler, operationLog, itemRepository, dictRepository, dictCache,
            new SysDictGuard(), userGuard);
        dictService = new SysDictService(mock(SysDictAssembler.class), operationLog, dictRepository, itemService,
            dictCache, new SysDictGuard(), userGuard);
        when(userGuard.isCurrentPlatformAdmin()).thenReturn(true);
        when(itemAssembler.toUpdateEntity(any())).thenAnswer(_ -> SysDictItem.builder().build());
        when(itemAssembler.toCreateEntity(any())).thenAnswer(_ -> SysDictItem.builder().builtin(1).build());
        when(itemRepository.update(any())).thenReturn(true);

        // 父字典属于平台，当前会话通过归属校验后才能测到字典项的枚举限制
        SysDict menuType = SysDict.builder().id(3L).code("menu_type").name("菜单类型").build();
        when(dictRepository.findById(3L)).thenReturn(menuType);
        when(dictRepository.findByIds(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return ids.stream()
                .map(id -> SysDict.builder().id(id).code("menu_type").name("菜单类型").build())
                .toList();
        });
    }

    @Test
    void valueOfBoundItemCannotChange() {
        stubItem(1L, "1");
        stubItem(9L, "9");

        assertRejected(() -> itemService.update(update(1L, "5", 1)), "system.dict-item.enum-bound.value-locked");
        assertRejected(() -> itemService.update(update(9L, "8", 1)), "system.dict-item.enum-bound.value-locked");
    }

    @Test
    void enumValueCannotBeDisabledButLegacyValueCan() {
        stubItem(1L, "1");
        stubItem(9L, "9");

        assertRejected(() -> itemService.update(update(1L, "1", 0)), "system.dict-item.enum-bound.disable-forbidden");
        assertThatCode(() -> itemService.update(update(9L, "9", 0))).doesNotThrowAnyException();
        assertThatCode(() -> itemService.update(update(1L, "1", 1))).doesNotThrowAnyException();
    }

    @Test
    void boundDictOnlyAcceptsEnumValues() {
        SysDict menuGroup = SysDict.builder().code("menu_group").name("菜单分组").build();
        when(dictRepository.findById(4L)).thenReturn(menuGroup);

        assertRejected(() -> itemService.create(create(3L, "5")), "system.dict-item.enum-bound.value-not-allowed");
        assertThatCode(() -> itemService.create(create(3L, "2"))).doesNotThrowAnyException();
        assertThatCode(() -> itemService.create(create(4L, "5"))).doesNotThrowAnyException();
    }

    @Test
    void enumValueCannotBeRemovedButLegacyValueCan() {
        SysDictItem enumValue = item(1L, "1");
        SysDictItem legacy = item(9L, "9");
        when(itemRepository.findByIds(List.of(1L, 9L))).thenReturn(List.of(enumValue, legacy));
        when(itemRepository.findByIds(List.of(9L))).thenReturn(List.of(legacy));

        assertRejected(() -> itemService.remove(List.of(1L, 9L)), "system.dict-item.enum-bound.delete-forbidden");
        verify(itemRepository, never()).removeByIds(any());
        itemService.remove(List.of(9L));
        verify(itemRepository).removeByIds(List.of(9L));
    }

    @Test
    void boundDictCannotBeRemoved() {
        SysDict menuType = SysDict.builder().code("menu_type").name("菜单类型").builtin(0).build();
        menuType.setId(3L);
        when(dictRepository.findByIds(List.of(3L))).thenReturn(List.of(menuType));

        assertRejected(() -> dictService.remove(List.of(3L)), "system.dict.enum-bound.delete-forbidden");
        verify(dictRepository, never()).removeByIds(any());
    }

    /**
     * 让仓储按 ID 返回 menu_type 下的字典项
     *
     * @param id    字典项 ID
     * @param value 字典项值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private void stubItem(Long id, String value) {
        when(itemRepository.findById(id)).thenReturn(item(id, value));
    }

    /**
     * menu_type 下的内置字典项
     *
     * @param id    字典项 ID
     * @param value 字典项值
     * @return {@link SysDictItem} 字典项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static SysDictItem item(Long id, String value) {
        SysDictItem item = SysDictItem.builder().dictId(3L).dictCode("menu_type").value(value).label("项 " + value)
            .builtin(1).status(1).build();
        item.setId(id);
        return item;
    }

    /**
     * 字典项更新请求
     *
     * @param id     字典项 ID
     * @param value  提交的值
     * @param status 提交的状态
     * @return {@link SysDictItemUpdateDTO} 更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static SysDictItemUpdateDTO update(Long id, String value, int status) {
        SysDictItemUpdateDTO dto = new SysDictItemUpdateDTO();
        dto.setId(id);
        dto.setVersion(0);
        dto.setLabel("新文案");
        dto.setValue(value);
        dto.setStatus(status);
        return dto;
    }

    /**
     * 字典项创建请求
     *
     * @param dictId 字典 ID
     * @param value  提交的值
     * @return {@link SysDictItemCreateDTO} 创建请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static SysDictItemCreateDTO create(Long dictId, String value) {
        SysDictItemCreateDTO dto = new SysDictItemCreateDTO();
        dto.setDictId(dictId);
        dto.setLabel("新项");
        dto.setValue(value);
        return dto;
    }

    /**
     * 操作应以指定的 i18n 键拒绝
     *
     * @param action 操作
     * @param key    i18n 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static void assertRejected(Executable action, String key) {
        assertThatThrownBy(action::execute).hasFieldOrPropertyWithValue("messageKey", key);
    }
}
