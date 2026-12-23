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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.system.domain.entity.SysTableFilterField;
import cn.zclabs.panova.modules.system.domain.repository.SysTableFilterFieldRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.TableFilterFieldCache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * 启动时将 QueryDTO 中尚未持久化到数据库的筛选字段补充写入
 * <p>
 * 只插新行；库里已有的配置保持不变，目录里没有的历史行也不删
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TableFilterFieldSynchronizer implements ApplicationRunner {

    /**
     * 初始字段排序值之间的间隔，便于后续插入字段
     */
    private static final int DISPLAY_ORDER_STEP = 10;

    private final SysTableFilterFieldRepository sysTableFilterFieldRepository;

    private final FilterableTableRegistry tableFilterRegistry;

    private final TableFilterFieldCache tableFilterFieldCache;
    private final TransactionOperations transactionOperations;

    /**
     * 对照注册表补缺失的筛选字段
     *
     * @param args 启动参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Override
    public void run(@NonNull ApplicationArguments args) {
        Set<String> existingKeys = sysTableFilterFieldRepository.findAll().stream()
            .map(field -> identity(field.getTableKey(), field.getFieldKey()))
            .collect(Collectors.toSet());

        // 已有配置由管理员维护，启动同步只补缺失行
        List<SysTableFilterField> toSave = tableFilterRegistry.list().stream()
            .flatMap(table -> missingRows(table, existingKeys).stream())
            .toList();

        if (!toSave.isEmpty()) {
            try {
                transactionOperations.executeWithoutResult(status -> sysTableFilterFieldRepository.saveAll(toSave));
            } catch (DuplicateKeyException exception) {
                log.warn("筛选字段补建遇到并发，其他实例已完成插入: table=sys_table_filter_field, keys={}",
                    toSave.stream().map(field -> identity(field.getTableKey(), field.getFieldKey())).toList());
            }
            // 补建完成后精确失效，避免 Redis 继续返回新增字段之前的目录
            toSave.stream().map(SysTableFilterField::getTableKey).distinct()
                .forEach(tableFilterFieldCache::evictAfterCommit);
        }
        log.info("筛选字段目录同步完成, tables={}, inserted={}", tableFilterRegistry.list().size(), toSave.size());
    }

    /**
     * 当前数据表中尚未保存配置的字段
     *
     * @param table        表格定义
     * @param existingKeys 已有 tableKey + fieldKey
     * @return {@link List} 待插入行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private List<SysTableFilterField> missingRows(FilterableTableDefinition table, Set<String> existingKeys) {
        List<FilterFieldDefinition> fields = table.fields();
        return IntStream.range(0, fields.size())
            .mapToObj(index -> Optional.of(fields.get(index))
                .filter(spec -> !existingKeys.contains(identity(table.tableKey(), spec.fieldKey())))
                .map(spec -> buildDefaultRow(table, spec, (index + 1) * DISPLAY_ORDER_STEP)))
            .flatMap(Optional::stream)
            .toList();
    }

    /**
     * 按目录给新字段写一份默认配置
     *
     * @param table        表格定义
     * @param spec         字段定义
     * @param displayOrder 配置列表顺序
     * @return {@link SysTableFilterField} 默认配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private SysTableFilterField buildDefaultRow(FilterableTableDefinition table, FilterFieldDefinition spec, int displayOrder) {
        boolean filterable = spec.submitTarget() == FilterSubmitTarget.FILTER;
        FilterOperator defaultOperator = spec.defaultOperator();
        return SysTableFilterField.builder()
            .tableKey(table.tableKey())
            .fieldKey(spec.fieldKey())
            .fieldName(spec.fieldName())
            .i18nKey(spec.i18nKey())
            .valueKind(spec.valueKind().name())
            .allowedOperators(JsonUtils.toJson(List.of(defaultOperator)))
            .defaultOperator(defaultOperator.name())
            .valueSource(Optional.ofNullable(spec.optionType()).map(Enum::name).orElse(null))
            .valueSourceKey(spec.optionKey())
            .filterActive(FlagUtils.toValue(spec.advancedFilterable() && filterable))
            .basicBarVisible(FlagUtils.toValue(spec.defaultVisible()))
            .basicBarPinned(FlagUtils.toValue(spec.fixed()))
            .queryRequired(FlagUtils.toValue(false))
            .basicBarWidth(spec.layoutSpan())
            .basicBarMaxWidth(spec.layoutSpanMax())
            .displayOrder(displayOrder)
            .submitTarget(spec.submitTarget().name())
            .build();
    }

    /**
     * 拼 tableKey 和 fieldKey，用来判断库里有没有这行
     *
     * @param tableKey 表格标识
     * @param fieldKey 字段标识
     * @return {@link String} 查找键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static String identity(String tableKey, String fieldKey) {
        return tableKey + Chars.COLON + fieldKey;
    }
}
