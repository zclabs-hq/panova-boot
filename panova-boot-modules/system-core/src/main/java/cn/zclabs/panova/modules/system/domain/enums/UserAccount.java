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

package cn.zclabs.panova.modules.system.domain.enums;

import lombok.Getter;

/**
 * 系统受保护账号枚举，集中表达不允许被删除/重命名的内置账号；变更受保护用户仅允许 admin 账号本人操作
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Getter
public enum UserAccount {

    /**
     * 系统初始化的平台管理员账号，不区分大小写，禁止删除
     */
    ADMIN("admin");

    /**
     * 获取账号字符串
     */
    private final String account;

    /**
     * 初始化枚举值
     *
     * @param account 账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    UserAccount(String account) {
        this.account = account;
    }

    /**
     * 不区分大小写匹配 ADMIN 账号
     *
     * @param account 待匹配的账号
     * @return {@code boolean} true 表示与系统受保护的 admin 账号匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static boolean isAdmin(String account) {
        return ADMIN.account.equalsIgnoreCase(account);
    }

}
