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

package cn.zclabs.panova.modules.system.domain.valueobject;

import cn.zclabs.panova.modules.system.api.enums.TenantQuotaType;
import org.apache.commons.lang3.ObjectUtils;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户配额配置，缺少的项目表示继承套餐或不限；-1 不限、0 无额度、正数为上限
 *
 * @param values 已设置的配额
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
public record TenantQuotas(Map<TenantQuotaType, Long> values) {

    /**
     * 不限额度
     */
    public static final long UNLIMITED = -1L;

    /**
     * 没有任何设置
     */
    private static final TenantQuotas EMPTY = new TenantQuotas(Map.of());

    /**
     * 复制为不可变映射
     *
     * @param values 已设置的配额
     */
    public TenantQuotas {
        values = ObjectUtils.isEmpty(values)
            ? Map.of() : Collections.unmodifiableMap(new EnumMap<>(values));
    }

    /**
     * 没有任何设置的配额
     *
     * @return {@link TenantQuotas} 空配额
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public static TenantQuotas empty() {
        return EMPTY;
    }

    /**
     * 是否单独设置了该项
     *
     * @param type 配额种类
     * @return {@code boolean} 已设置时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public boolean has(TenantQuotaType type) {
        return values.containsKey(type);
    }

    /**
     * 优先使用本配置中的额度，未设置时使用备用配置，两者都未设置时不限额
     *
     * @param type     配额种类
     * @param fallback 后备配置，通常是套餐配额，可为空
     * @return {@code long} 生效额度，-1 表示不限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public long limitOf(TenantQuotaType type, TenantQuotas fallback) {
        Long own = values.get(type);
        if (own != null) {
            return own;
        }
        return fallback == null ? UNLIMITED : fallback.values.getOrDefault(type, UNLIMITED);
    }

    /**
     * 按配额编码输出，供持久化和接口返回使用
     *
     * @return {@link Map} 编码到额度的映射，按种类声明顺序排列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public Map<String, Long> toCodeMap() {
        Map<String, Long> codes = new LinkedHashMap<>();
        values.forEach((type, value) -> codes.put(type.getCode(), value));
        return codes;
    }

    /**
     * 检查剩余额度能否容纳本次新增量，避免直接相加超过整数范围
     *
     * @param limit  生效额度
     * @param used   已用量
     * @param amount 本次新增量
     * @return {@code boolean} 可以容纳时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public static boolean permits(long limit, long used, long amount) {
        if (used < 0 || amount < 0 || limit < UNLIMITED) {
            return false;
        }
        if (limit == UNLIMITED) {
            return amount <= Long.MAX_VALUE - used;
        }
        return used <= limit && amount <= limit - used;
    }
}
