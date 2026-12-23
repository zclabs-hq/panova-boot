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

package cn.zclabs.panova.infrastructure.tablefilter;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * 编译阶段生成逻辑字段标记，执行前由拦截器按 Mapper 映射替换为物理列
 * 每个实例使用独立随机标识，应用内编译器与拦截器须共享同一实例
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
public final class FilterFieldPlaceholder {

    /**
     * 字段标记前缀
     */
    public static final String PREFIX = "__panova_filter_field_";

    /**
     * 任意进程生成的字段标记
     */
    public static final Pattern GENERIC_PATTERN = Pattern.compile(PREFIX + "([0-9a-f]{16})_([A-Za-z_][A-Za-z0-9_$]*)__");

    /**
     * 本进程的随机标识
     */
    private final String token;

    /**
     * 生成进程专用的随机标识
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public FilterFieldPlaceholder() {
        byte[] seed = new byte[8];
        new SecureRandom().nextBytes(seed);
        token = HexFormat.of().formatHex(seed);
    }

    /**
     * 生成带字段标识的占位符
     *
     * @param fieldKey 调用方已核对目录的逻辑字段；本方法仅校验标识符格式
     * @return {@link String} 可在执行前识别的占位符
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public String field(String fieldKey) {
        if (fieldKey == null || !SqlIdentifiers.PATTERN.matcher(fieldKey).matches()) {
            throw new IllegalArgumentException("筛选字段标识不合法：%s".formatted(fieldKey));
        }
        return PREFIX + token + Chars.UNDERSCORE + fieldKey + "__";
    }

    /**
     * 判断随机标识是否由当前实例生成，不校验字段是否开放
     *
     * @param candidate 进程标识
     * @return {@code boolean} 是否相同
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public boolean owns(String candidate) {
        return token.equals(candidate);
    }
}
