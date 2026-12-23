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

package cn.zclabs.panova.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.regex.Pattern;

/**
 * 自定义字段的共用约定，字段定义校验与高级筛选编译使用同一份规则
 * <p>
 * 字段键规则还写在建表脚本 {@code sys_custom_field_def} 的 CHECK 约束和前端校验里，修改时一并调整
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CustomFieldConstants {

    /**
     * 字段键正则，小写字母开头，后接小写字母、数字和下划线，长度 2 到 49
     */
    public static final String FIELD_KEY_REGEX = "^[a-z][a-z0-9_]{1,48}$";

    /**
     * 预编译的字段键正则
     */
    public static final Pattern FIELD_KEY_PATTERN = Pattern.compile(FIELD_KEY_REGEX);
}
