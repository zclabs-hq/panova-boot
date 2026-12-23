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

package cn.zclabs.panova.modules.system.infrastructure.customfield;

import cn.zclabs.panova.modules.system.api.customfield.spi.CustomFieldEntityProvider;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 启动时收集各业务模块登记的自定义字段实体，按实体编码和表格标识查找；重复登记时启动失败
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Component
public class CustomFieldEntityRegistry {

    /**
     * 实体编码到实体提供者的映射
     */
    private final Map<String, CustomFieldEntityProvider> byEntityCode;

    /**
     * 表格标识到实体提供者的映射
     */
    private final Map<String, CustomFieldEntityProvider> byTableKey;

    /**
     * 汇总各业务模块声明的自定义字段实体
     *
     * @param providers 各业务模块注册的自定义字段实体提供者
     * @throws IllegalStateException 实体编码或表格标识为空或重复时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public CustomFieldEntityRegistry(List<CustomFieldEntityProvider> providers) {
        Map<String, CustomFieldEntityProvider> entityMap = new LinkedHashMap<>();
        Map<String, CustomFieldEntityProvider> tableMap = new LinkedHashMap<>();
        // 按实体编码排序后登记，实体列表顺序不随 Bean 装配顺序变化
        List<CustomFieldEntityProvider> sorted = providers.stream()
            .sorted(Comparator.comparing(CustomFieldEntityProvider::entityCode, Comparator.nullsFirst(String::compareTo)))
            .toList();
        for (CustomFieldEntityProvider provider : sorted) {
            String entityCode = provider.entityCode();
            if (StringUtils.isBlank(entityCode)) {
                throw new IllegalStateException("自定义字段实体编码不能为空：%s".formatted(provider.getClass().getName()));
            }
            if (entityMap.putIfAbsent(entityCode, provider) != null) {
                throw new IllegalStateException("自定义字段实体编码重复登记：%s".formatted(entityCode));
            }
            String tableKey = provider.tableKey();
            if (StringUtils.isNotBlank(tableKey) && tableMap.putIfAbsent(tableKey, provider) != null) {
                throw new IllegalStateException("自定义字段表格标识重复登记：%s".formatted(tableKey));
            }
        }
        this.byEntityCode = Collections.unmodifiableMap(entityMap);
        this.byTableKey = Collections.unmodifiableMap(tableMap);
    }

    /**
     * 按表格筛选标识查找提供者
     *
     * @param tableKey 表格标识
     * @return {@link Optional} 对应的实体提供者，未登记或为空时返回空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public Optional<CustomFieldEntityProvider> findByTableKey(String tableKey) {
        if (StringUtils.isBlank(tableKey)) {
            return Optional.empty();
        }
        return Optional.ofNullable(byTableKey.get(tableKey));
    }

    /**
     * 按实体编码查找自定义字段实体提供者
     *
     * @param entityCode 业务实体编码
     * @return {@link Optional} 对应的实体提供者，未登记或为空时返回空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public Optional<CustomFieldEntityProvider> findByEntityCode(String entityCode) {
        if (StringUtils.isBlank(entityCode)) {
            return Optional.empty();
        }
        return Optional.ofNullable(byEntityCode.get(entityCode));
    }

    /**
     * 判断指定实体编码是否已登记
     *
     * @param entityCode 业务实体编码
     * @return {@code boolean} 已登记时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public boolean existsEntityCode(String entityCode) {
        return StringUtils.isNotBlank(entityCode) && byEntityCode.containsKey(entityCode);
    }

    /**
     * 返回全部已登记的自定义字段实体提供者
     *
     * @return {@link List} 已登记实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public List<CustomFieldEntityProvider> listAll() {
        return List.copyOf(byEntityCode.values());
    }
}
