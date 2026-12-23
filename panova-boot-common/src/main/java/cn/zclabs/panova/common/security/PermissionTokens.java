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

package cn.zclabs.panova.common.security;

import cn.zclabs.panova.common.constants.Chars;
import com.google.common.base.Splitter;
import org.apache.commons.lang3.StringUtils;

import java.util.List;

/**
 * 解析逗号分隔的权限标识
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public final class PermissionTokens {

    private PermissionTokens() {
    }

    /**
     * 拆分权限标识，保留 token 的顺序和重复项
     *
     * @param permission 权限标识原文
     * @return {@link List} 去除首尾空白和空段后的 token
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static List<String> parse(String permission) {
        if (StringUtils.isBlank(permission)) {
            return List.of();
        }
        return Splitter.on(Chars.COMMA).trimResults().omitEmptyStrings().splitToList(permission);
    }
}
