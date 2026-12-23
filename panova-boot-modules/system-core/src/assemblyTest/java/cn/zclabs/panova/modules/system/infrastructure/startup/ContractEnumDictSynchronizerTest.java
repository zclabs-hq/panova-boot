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

package cn.zclabs.panova.modules.system.infrastructure.startup;

import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.infrastructure.contract.ContractEnumRegistry;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;
import cn.zclabs.panova.modules.system.domain.entity.SysDictItem;
import cn.zclabs.panova.modules.system.domain.repository.SysDictItemRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysDictRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.DictCache;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionOperations;

import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 枚举字典启动同步只补缺：缺字典和缺值时新建占位，已有记录一个字段都不改，多出的值只告警
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@ExtendWith(MockitoExtension.class)
class ContractEnumDictSynchronizerTest {

    /**
     * 与 MenuType 一致的定义
     */
    private static final ContractEnumRegistry.Definition MENU_TYPE = ContractEnumRegistry.Definition.builder()
        .key("menu_type")
        .module("system")
        .enumType(MenuType.class)
        .dict(true)
        .items(List.of(
            ContractEnumRegistry.Item.builder().name("DIRECTORY").value(0).build(),
            ContractEnumRegistry.Item.builder().name("MENU").value(1).build(),
            ContractEnumRegistry.Item.builder().name("BUTTON").value(2).build()))
        .build();

    /**
     * 用于验证批量查询的第二个枚举定义
     */
    private static final ContractEnumRegistry.Definition COMMON_STATUS = ContractEnumRegistry.Definition.builder()
        .key("common_status")
        .module("system")
        .enumType(CommonStatus.class)
        .dict(true)
        .items(List.of(
            ContractEnumRegistry.Item.builder().name("ENABLED").value(1).build(),
            ContractEnumRegistry.Item.builder().name("DISABLED").value(0).build()))
        .build();

    @Mock
    private SysDictRepository sysDictRepository;

    @Mock
    private SysDictItemRepository sysDictItemRepository;

    @Mock
    private DictCache dictCache;

    @Test
    @SuppressWarnings("unchecked")
    void missingDictAndItemsAreCreatedAsPlaceholders() {
        when(sysDictRepository.findByCodes(List.of("menu_type"))).thenReturn(List.of());
        when(sysDictRepository.findMaxSort(true)).thenReturn(10200);
        doAnswer(invocation -> {
            invocation.<SysDict>getArgument(0).setId(7L);
            return null;
        }).when(sysDictRepository).save(any(SysDict.class));

        ContractEnumDictSynchronizer.SyncResult result = synchronizer().synchronize(MENU_TYPE);

        assertThat(result).isEqualTo(ContractEnumDictSynchronizer.SyncResult.builder().dictCreated(true).createdItemCount(3).build());
        verify(sysDictItemRepository, never()).findByDictIds(any());
        verify(sysDictItemRepository, never()).findByDictId(any());
        ArgumentCaptor<SysDict> dict = ArgumentCaptor.forClass(SysDict.class);
        verify(sysDictRepository).save(dict.capture());
        assertThat(dict.getValue().getName()).isEqualTo("menu_type");
        assertThat(dict.getValue().isBuiltin()).isTrue();
        assertThat(dict.getValue().getSort()).isEqualTo(10210);
        ArgumentCaptor<Collection<SysDictItem>> items = ArgumentCaptor.forClass(Collection.class);
        verify(sysDictItemRepository).saveAll(items.capture());
        assertThat(items.getValue()).extracting(SysDictItem::getDictId, SysDictItem::getDictCode, SysDictItem::getValue,
                SysDictItem::getLabel, SysDictItem::getSort, SysDictItem::getStatus, SysDictItem::getBuiltin)
            .containsExactly(
                tuple(7L, "menu_type", "0", "DIRECTORY", 10, 1, 1),
                tuple(7L, "menu_type", "1", "MENU", 20, 1, 1),
                tuple(7L, "menu_type", "2", "BUTTON", 30, 1, 1));
        verify(dictCache).evictAllForDictChange("menu_type");
    }

    @Test
    void existingDataIsNeverChangedAndExtraValuesOnlyWarn() {
        SysDict dict = SysDict.builder().code("menu_type").name("菜单类型").build();
        dict.setId(7L);
        SysDictItem renamed = item("0", "目录（改过）", 0);
        SysDictItem disabledLegacy = item("9", "旧类型", 0);
        when(sysDictRepository.findByCodes(List.of("menu_type"))).thenReturn(List.of(dict));
        when(sysDictItemRepository.findByDictIds(List.of(7L)))
            .thenReturn(List.of(renamed, item("1", "菜单", 1), item("2", "按钮", 1), disabledLegacy));

        Logger logger = (Logger) LoggerFactory.getLogger(ContractEnumDictSynchronizer.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            ContractEnumDictSynchronizer.SyncResult result = synchronizer().synchronize(MENU_TYPE);

            assertThat(result).isEqualTo(ContractEnumDictSynchronizer.SyncResult.builder().dictCreated(false).createdItemCount(0).build());
            assertThat(appender.list).anyMatch(event -> event.getFormattedMessage().contains("values=[9]"));
        } finally {
            logger.detachAppender(appender);
        }
        verify(sysDictRepository, never()).save(any());
        verify(sysDictRepository, never()).update(any());
        verify(sysDictItemRepository, never()).saveAll(any());
        verify(sysDictItemRepository, never()).update(any());
        verify(sysDictItemRepository, never()).removeByIds(any());
        verify(dictCache, never()).evictAllForDictChange(anyString());
        assertThat(renamed.getLabel()).isEqualTo("目录（改过）");
        assertThat(disabledLegacy.getStatus()).isZero();
    }

    @Test
    void onlyMissingValuesAreAddedToExistingDict() {
        SysDict dict = SysDict.builder().code("menu_type").name("菜单类型").build();
        dict.setId(7L);
        when(sysDictRepository.findByCodes(List.of("menu_type"))).thenReturn(List.of(dict));
        SysDictItem directory = item("0", "目录", 1);
        directory.setSort(10);
        SysDictItem menu = item("1", "菜单", 1);
        menu.setSort(25);
        when(sysDictItemRepository.findByDictIds(List.of(7L))).thenReturn(List.of(directory, menu));

        ContractEnumDictSynchronizer.SyncResult result = synchronizer().synchronize(MENU_TYPE);

        assertThat(result).isEqualTo(ContractEnumDictSynchronizer.SyncResult.builder().dictCreated(false).createdItemCount(1).build());
        verify(sysDictItemRepository).saveAll(argThat(items ->
            items.size() == 1 && items.iterator().next().getValue().equals("2")
                && items.iterator().next().getSort() == 35));
    }

    @Test
    void concurrentInsertIsSkipped() {
        SysDict dict = SysDict.builder().code("menu_type").name("菜单类型").build();
        dict.setId(7L);
        when(sysDictRepository.findByCodes(List.of("menu_type"))).thenReturn(List.of(dict));
        when(sysDictItemRepository.findByDictIds(List.of(7L))).thenReturn(List.of());
        doThrow(new DuplicateKeyException("uk_sys_dict_item_dict_value")).when(sysDictItemRepository).saveAll(any());

        ContractEnumDictSynchronizer.SyncResult result = synchronizer().synchronize(MENU_TYPE);

        assertThat(result).isEqualTo(ContractEnumDictSynchronizer.SyncResult.builder().dictCreated(false).createdItemCount(0).build());
    }

    @Test
    void synchronizeAllLoadsDictsAndItemsInTwoBatchQueries() {
        SysDict menuDict = SysDict.builder().code("menu_type").name("菜单类型").build();
        menuDict.setId(7L);
        SysDict statusDict = SysDict.builder().code("common_status").name("通用状态").build();
        statusDict.setId(8L);
        when(sysDictRepository.findByCodes(List.of("menu_type", "common_status")))
            .thenReturn(List.of(menuDict, statusDict));
        when(sysDictItemRepository.findByDictIds(argThat(ids ->
            ids.size() == 2 && ids.containsAll(List.of(7L, 8L)))))
            .thenReturn(List.of(
                item("0", "目录", 1),
                item("1", "菜单", 1),
                item("2", "按钮", 1),
                SysDictItem.builder().dictId(8L).dictCode("common_status").value("1").label("启用").status(1).build(),
                SysDictItem.builder().dictId(8L).dictCode("common_status").value("0").label("停用").status(1).build()));

        List<ContractEnumDictSynchronizer.SyncResult> results = synchronizer().synchronizeAll(List.of(MENU_TYPE, COMMON_STATUS));

        assertThat(results).containsExactly(
            ContractEnumDictSynchronizer.SyncResult.builder().dictCreated(false).createdItemCount(0).build(),
            ContractEnumDictSynchronizer.SyncResult.builder().dictCreated(false).createdItemCount(0).build());
        verify(sysDictRepository, times(1)).findByCodes(List.of("menu_type", "common_status"));
        verify(sysDictItemRepository, times(1)).findByDictIds(any());
        verify(sysDictRepository, never()).findByCode(anyString());
        verify(sysDictItemRepository, never()).findByDictId(any());
        verify(sysDictItemRepository, never()).saveAll(any());
    }

    @Test
    void concurrentDictInsertFallsBackToExistingDictAndItems() {
        SysDict existingDict = SysDict.builder().code("menu_type").name("菜单类型").build();
        existingDict.setId(7L);
        when(sysDictRepository.findByCodes(List.of("menu_type"))).thenReturn(List.of());
        when(sysDictRepository.findMaxSort(true)).thenReturn(10200);
        doThrow(new DuplicateKeyException("uk_sys_dict_code")).when(sysDictRepository).save(any(SysDict.class));
        when(sysDictRepository.findByCode("menu_type")).thenReturn(existingDict);
        when(sysDictItemRepository.findByDictId(7L))
            .thenReturn(List.of(item("0", "目录", 1), item("1", "菜单", 1), item("2", "按钮", 1)));

        ContractEnumDictSynchronizer.SyncResult result = synchronizer().synchronize(MENU_TYPE);

        assertThat(result).isEqualTo(ContractEnumDictSynchronizer.SyncResult.builder().dictCreated(false).createdItemCount(0).build());
        verify(sysDictItemRepository, never()).saveAll(any());
        verify(dictCache, never()).evictAllForDictChange(anyString());
    }

    /**
     * 待测同步器
     *
     * @return {@link ContractEnumDictSynchronizer} 同步器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private ContractEnumDictSynchronizer synchronizer() {
        return new ContractEnumDictSynchronizer(
            sysDictItemRepository, sysDictRepository, dictCache, TransactionOperations.withoutTransaction(), mock(CapabilityRegistry.class));
    }

    /**
     * 库中已有的字典项
     *
     * @param value  值
     * @param label  文案
     * @param status 状态
     * @return {@link SysDictItem} 字典项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static SysDictItem item(String value, String label, int status) {
        return SysDictItem.builder().dictId(7L).dictCode("menu_type").value(value).label(label).status(status).build();
    }
}
