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

package cn.zclabs.panova.common.core;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.ObjectUtils;

import java.io.Serial;
import java.io.Serializable;

/**
 * 通用分页查询对象，保存页码、每页条数和排序方向
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@Getter
@Setter
public class PageQuery implements Serializable {

    @Serial
    private static final long serialVersionUID = 4234103917849950164L;

    /**
     * 未传或传入非法值时使用的每页条数
     */
    private static final int DEFAULT_PAGE_SIZE = 20;

    /**
     * 页码（从 1 开始）
     *
     * @since 1.0.0 - 2026-01-17
     */
    @Schema(title = "页码", description = "要查询的页码，从 1 开始计数。", example = "1")
    @Min(value = 1, message = "{common.validation.page.min}")
    private Integer pageNo = 1;

    /**
     * 每页条数
     *
     * @since 1.0.0 - 2026-01-17
     */
    @Schema(title = "每页条数", description = "每页最多返回的记录数。", example = "20")
    @Min(value = 1, message = "{common.validation.page-size.min}")
    private Integer pageSize = DEFAULT_PAGE_SIZE;

    /**
     * 排序方向：asc 或 desc
     *
     * @since 1.0.0 - 2026-01-17
     */
    @Schema(title = "排序方向", description = "默认排序方向，asc 表示升序，desc 表示降序。", example = "desc")
    private String order = "desc";

    /**
     * 获取归一化后的页码
     *
     * @return {@code long} 页码（至少为 1）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public long normalizedPageNo() {
        Integer safePageNo = ObjectUtils.getIfNull(pageNo, 1);
        return safePageNo < 1 ? 1L : safePageNo.longValue();
    }

    /**
     * 获取归一化后的分页大小
     *
     * @return {@code long} 分页大小（至少为 1）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public long normalizedPageSize() {
        Integer safePageSize = ObjectUtils.getIfNull(pageSize, DEFAULT_PAGE_SIZE);
        return safePageSize < 1 ? DEFAULT_PAGE_SIZE : safePageSize.longValue();
    }
}
