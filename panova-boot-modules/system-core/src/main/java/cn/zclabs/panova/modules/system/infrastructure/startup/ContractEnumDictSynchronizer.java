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

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.contract.ContractEnumRegistry;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;
import cn.zclabs.panova.modules.system.domain.entity.SysDictItem;
import cn.zclabs.panova.modules.system.domain.repository.SysDictItemRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysDictRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.DictCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * 启动时为启用字典同步的 {@link cn.zclabs.panova.common.enums.ContractEnum} 枚举补齐字典和字典项
 * <p>
 * 只新建缺少的记录，不改已有字典和字典项的任何字段，文案、多语言和颜色在字典管理中维护；
 * 库中存在枚举之外的值时只记录告警，不删除也不停用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ContractEnumDictSynchronizer implements ApplicationRunner {

    private final SysDictItemRepository sysDictItemRepository;
    private final SysDictRepository sysDictRepository;

    private final DictCache dictCache;
    private final TransactionOperations transactionOperations;

    private final CapabilityRegistry capabilityRegistry;

    /**
     * 批量加载现有枚举字典与字典项并逐一核对，补建缺少的字典和字典项
     *
     * @param args 启动参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public void run(@NonNull ApplicationArguments args) {
        // 1. 取出全部启用字典同步的枚举定义，注册表首次访问时扫描；枚举定义不合法会使启动失败
        List<ContractEnumRegistry.Definition> definitions = ContractEnumRegistry.dictDefinitions().stream()
            .filter(capabilityRegistry::providesEnum).toList();

        // 2. 两次批量查询装载全量存量字典及字典项后逐个核对，未处理的异常会中断后续同步
        List<SyncResult> results = synchronizeAll(definitions);

        // 3. 汇总新建的字典数和字典项数，输出一条统计日志；库与枚举已经对齐时两项都是 0
        long createdDictCount = results.stream().filter(SyncResult::dictCreated).count();
        int createdItemCount = results.stream().mapToInt(SyncResult::createdItemCount).sum();
        log.info("枚举字典同步完成, registered={}, createdDictCount={}, createdItemCount={}",
            definitions.size(), createdDictCount, createdItemCount);
    }

    /**
     * 批量加载枚举对应的全部存量字典和字典项，再依次核对并补建缺失项
     *
     * @param definitions 启用字典同步的枚举定义列表
     * @return {@link List} 各枚举字典的同步结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SyncResult> synchronizeAll(List<ContractEnumRegistry.Definition> definitions) {
        if (definitions.isEmpty()) {
            return List.of();
        }

        // 1. 批量按编码查询平台字典（启动时无租户上下文）；没有存量字典时无需查询字典项表
        List<String> dictCodes = definitions.stream().map(ContractEnumRegistry.Definition::key).distinct().toList();
        Map<String, SysDict> existingByCode = sysDictRepository.findByCodes(dictCodes).stream()
            .collect(Collectors.toMap(SysDict::getCode, Function.identity(), (first, second) -> first));

        // 2. 一次性批量查出全部已有字典的字典项并按 dictId 分组，避免启动期 N+1 查询
        List<Long> existingDictIds = existingByCode.values().stream().map(SysDict::getId).toList();
        Map<Long, List<SysDictItem>> itemsByDictId = existingDictIds.isEmpty()
            ? Map.of()
            : sysDictItemRepository.findByDictIds(existingDictIds).stream()
            .collect(Collectors.groupingBy(SysDictItem::getDictId));

        return definitions.stream()
            .map(definition -> synchronize(definition, existingByCode.get(definition.key()), itemsByDictId))
            .toList();
    }

    /**
     * 核对单个枚举对应的字典
     *
     * @param definition 启用字典同步的枚举定义
     * @return {@link SyncResult} 是否新建了字典，以及新建的字典项数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SyncResult synchronize(ContractEnumRegistry.Definition definition) {
        return synchronizeAll(List.of(definition)).getFirst();
    }

    /**
     * 使用预先批量加载的字典与字典项快照核对单个枚举
     *
     * @param definition    启用字典同步的枚举定义
     * @param existing      已存在的平台字典，不存在时为 {@code null}
     * @param itemsByDictId 按字典 ID 分组的存量字典项快照
     * @return {@link SyncResult} 是否新建了字典，以及新建的字典项数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private SyncResult synchronize(ContractEnumRegistry.Definition definition, SysDict existing,
                                   Map<Long, List<SysDictItem>> itemsByDictId) {
        // 1. 库中没有这个字典时新建（名称用编码占位、内置、排序接在内置字典最后），其他实例并发先建好时改读已有字典与字典项
        String dictCode = definition.key();
        boolean dictCreated;
        SysDict dict;
        List<SysDictItem> storedItems;
        if (existing != null) {
            dictCreated = false;
            dict = existing;
            storedItems = itemsByDictId.getOrDefault(dict.getId(), List.of());
        } else {
            DictCreation creation = createDict(dictCode);
            dictCreated = creation.created();
            dict = creation.dict();
            storedItems = dictCreated ? List.of() : sysDictItemRepository.findByDictId(dict.getId());
        }

        // 2. 取出已有值集合（含停用项，不重复补建），枚举有、库中没有的值按声明顺序构建占位字典项
        Set<String> storedValues = storedItems.stream().map(SysDictItem::getValue).collect(Collectors.toSet());
        List<SysDictItem> missingItems = buildMissingItems(dict, definition, storedItems, storedValues);

        // 3. 库中有、枚举没有的值可能是历史遗留或手工新增的，代码不会识别；这里不删也不停用，只记告警等人工处理
        warnExtraValues(definition, storedValues);

        // 4. 批量写入占位字典项；多实例并发补建时由 (dict_id, value) 唯一索引去重，冲突时本实例按 0 条计
        int createdItemCount = saveItems(dictCode, missingItems);

        // 5. 有新增时清理该字典的缓存，前端下次加载即可拿到新项；同时提醒到字典管理页补充占位的名称和文案
        if (dictCreated || createdItemCount > 0) {
            dictCache.evictAllForDictChange(dictCode);
            log.warn("已按枚举补建占位数据，名称和文案暂为编码或常量名，需到字典管理页补充, dictCode={}, dictCreated={}, values={}",
                dictCode, dictCreated, missingItems.stream().map(SysDictItem::getValue).toList());
        }

        // 6. 返回本字典的同步结果，由 run 汇总成统计日志
        return SyncResult.builder().dictCreated(dictCreated).createdItemCount(createdItemCount).build();
    }

    /**
     * 新建平台字典，名称先用编码占位，排序接在内置字典之后；其他实例已先建好时改为读取已有记录
     *
     * @param dictCode 字典编码
     * @return {@link DictCreation} 库中的字典及是否由本实例新建
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private DictCreation createDict(String dictCode) {
        // 1. 组装占位字典，名称用编码，标记为内置并启用，排序取内置字典最大值加一个步长
        SysDict dict = SysDict.builder()
            .code(dictCode)
            .name(dictCode)
            .builtin(FlagUtils.toValue(true))
            .sort(SysDict.nextSort(true, sysDictRepository.findMaxSort(true)))
            .status(CommonStatus.ENABLED.getCode())
            .build();

        // 2. 写入字典；其他实例抢先插入时唯一索引冲突，改为读取对方写入的记录继续核对字典项
        try {
            transactionOperations.executeWithoutResult(status -> sysDictRepository.save(dict));
            return new DictCreation(dict, true);
        } catch (DuplicateKeyException exception) {
            log.warn("枚举字典补建遇到并发，其他实例已完成插入: table=sys_dict, dictCode={}", dictCode);
            return new DictCreation(sysDictRepository.findByCode(dictCode), false);
        }
    }

    /**
     * 按枚举声明顺序构建缺少的占位字典项，排序依次接在该字典现有最大排序之后
     *
     * @param dict         所属字典
     * @param definition   枚举定义
     * @param storedItems  库中已有的字典项
     * @param storedValues 库中已有的值
     * @return {@link List} 待新建的字典项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static List<SysDictItem> buildMissingItems(SysDict dict, ContractEnumRegistry.Definition definition,
                                                       List<SysDictItem> storedItems, Set<String> storedValues) {
        // 1. 按枚举声明顺序筛出库中还没有的常量
        List<ContractEnumRegistry.Item> missing = definition.items().stream()
            .filter(item -> !storedValues.contains(item.dictValue()))
            .toList();

        // 2. 取现有字典项的最大排序，没有字典项时从 0 起算
        int maxSort = storedItems.stream().map(SysDictItem::getSort).filter(Objects::nonNull).max(Integer::compare).orElse(0);

        // 3. 第 n 个缺失项的排序为最大排序加 n 个步长，保持声明顺序且排在已有项之后
        return IntStream.range(0, missing.size())
            .mapToObj(index -> buildItem(dict, missing.get(index), maxSort + (index + 1) * SysDict.SORT_STEP))
            .toList();
    }

    /**
     * 构建占位字典项，文案先用常量名
     *
     * @param dict 所属字典
     * @param item 枚举常量
     * @param sort 字典项排序
     * @return {@link SysDictItem} 待新建的字典项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static SysDictItem buildItem(SysDict dict, ContractEnumRegistry.Item item, int sort) {
        return SysDictItem.builder()
            .dictId(dict.getId())
            .dictCode(dict.getCode())
            .value(item.dictValue())
            .label(item.name())
            .builtin(FlagUtils.toValue(true))
            .sort(sort)
            .status(CommonStatus.ENABLED.getCode())
            .build();
    }

    /**
     * 库中存在枚举之外的值时记录告警，代码不会识别这些值
     *
     * @param definition   枚举定义
     * @param storedValues 库中已有的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static void warnExtraValues(ContractEnumRegistry.Definition definition, Set<String> storedValues) {
        List<String> extraValues = storedValues.stream().filter(value -> !definition.contains(value)).sorted().toList();
        if (!extraValues.isEmpty()) {
            log.warn("字典中有枚举之外的值，代码不会识别, dictCode={}, enumType={}, values={}",
                definition.key(), definition.enumType().getName(), extraValues);
        }
    }

    /**
     * 批量写入补建的字典项，多实例同时补建时由 (dict_id, value) 唯一索引去重
     *
     * @param dictCode 字典编码，用于日志
     * @param items    待新建的字典项
     * @return {@code int} 实际新建的数量，遇到并发冲突时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private int saveItems(String dictCode, List<SysDictItem> items) {
        // 1. 没有缺失项时不访问数据库
        if (items.isEmpty()) {
            return 0;
        }

        // 2. 批量写入；其他实例已插入同值的字典项时整批冲突，本实例不重试，交给对方的结果
        try {
            transactionOperations.executeWithoutResult(status -> sysDictItemRepository.saveAll(items));
            return items.size();
        } catch (DuplicateKeyException exception) {
            log.warn("枚举字典项补建遇到并发，其他实例已完成插入: table=sys_dict_item, dictCode={}, values={}",
                dictCode, items.stream().map(SysDictItem::getValue).toList());
            return 0;
        }
    }

    /**
     * 创建平台字典的结果，用于区分本实例新建还是并发冲突后回读已有字典
     *
     * @param dict    库中的平台字典
     * @param created 是否由本实例新建
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private record DictCreation(SysDict dict, boolean created) {
    }

    /**
     * 单个枚举字典的同步结果
     *
     * @param dictCreated      是否新建了字典
     * @param createdItemCount 新建的字典项数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Builder
    record SyncResult(boolean dictCreated, int createdItemCount) {
    }
}
