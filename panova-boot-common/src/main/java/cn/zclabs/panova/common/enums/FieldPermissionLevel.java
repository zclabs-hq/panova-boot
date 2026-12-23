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

package cn.zclabs.panova.common.enums;

import org.apache.commons.lang3.EnumUtils;

/**
 * 角色对业务字段的访问与编辑权限级别
 * <p>
 * 同一字段按隐藏、只读、可编辑的顺序合并，没有角色规则时沿用字段默认权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@ContractEnum(dict = true)
public enum FieldPermissionLevel {

    /**
     * 可见且可编辑（默认级别）
     */
    EDITABLE(2),

    /**
     * 仅可见不可修改
     */
    READ_ONLY(1),

    /**
     * 不可见，禁止读取和写入
     */
    HIDDEN(0);

    /**
     * 权限范围，数值越小限制越严格
     */
    private final int rank;

    /**
     * 指定字段的访问范围
     *
     * @param rank 访问级别
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    FieldPermissionLevel(int rank) {
        this.rank = rank;
    }

    /**
     * 按存储码解析权限级别，空值或未知码按最严级别 {@link #HIDDEN} 处理
     *
     * @param code 存储码
     * @return {@link FieldPermissionLevel} 权限级别，未知时返回 {@link #HIDDEN}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static FieldPermissionLevel fromCode(String code) {
        return EnumUtils.getEnum(FieldPermissionLevel.class, code, HIDDEN);
    }

    /**
     * 判断存储码是否为空或不对应任何字段权限级别
     *
     * @param code 待校验的存储码
     * @return {@code boolean} 存储码为空或未知时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static boolean isUnknownCode(String code) {
        return !EnumUtils.isValidEnum(FieldPermissionLevel.class, code);
    }

    /**
     * 取两个权限中限制更严格的一个
     *
     * @param other 另一权限级别
     * @return {@link FieldPermissionLevel} 两者都允许的访问级别
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public FieldPermissionLevel stricter(FieldPermissionLevel other) {
        return rank <= other.rank ? this : other;
    }
}
