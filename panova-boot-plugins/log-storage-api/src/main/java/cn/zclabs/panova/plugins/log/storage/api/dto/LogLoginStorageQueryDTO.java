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

package cn.zclabs.panova.plugins.log.storage.api.dto;

import cn.zclabs.panova.common.core.PageQuery;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 登录日志存储查询；{@code common} 不能为 null；可选筛选字段空则忽略
 *
 * @param common       公共条件，对象不能为 null
 * @param page         业务侧分页，页码从 1 计；为 null 时按 {@code new PageQuery()} 默认分页
 * @param account      账号匹配值，默认前缀匹配，{@code exactAccount} 为 {@code true} 时精确匹配；空则忽略
 * @param result       结果，精确匹配；空则忽略
 * @param exactAccount 是否精确匹配账号，{@code true} 精确匹配，{@code false} 前缀右模糊匹配
 * @param action       登录动作，精确匹配，空时查询所有动作
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Builder
public record LogLoginStorageQueryDTO(
    LogQueryFilterDTO common,
    PageQuery page,
    String account,
    String result,
    boolean exactAccount,
    String action) implements Serializable {

    @Serial
    private static final long serialVersionUID = -6613708342167350327L;

    /**
     * 查询账号的全部登录动作
     *
     * @param common       公共条件
     * @param page         分页条件
     * @param account      账号
     * @param result       登录结果
     * @param exactAccount 是否精确匹配账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public LogLoginStorageQueryDTO(LogQueryFilterDTO common, PageQuery page, String account, String result,
                                   boolean exactAccount) {
        this(common, page, account, result, exactAccount, null);
    }

    /**
     * 登录日志存储查询，默认按账号右模糊匹配
     *
     * @param common  公共条件，对象不能为 null
     * @param page    业务侧分页，页码从 1 计；为 null 时按 {@code new PageQuery()} 默认分页
     * @param account 账号前缀匹配；空则忽略
     * @param result  结果，精确匹配；空则忽略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public LogLoginStorageQueryDTO(LogQueryFilterDTO common, PageQuery page, String account, String result) {
        this(common, page, account, result, false);
    }

}
