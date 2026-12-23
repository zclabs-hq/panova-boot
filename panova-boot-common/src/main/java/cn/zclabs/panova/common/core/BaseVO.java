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
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 视图对象基类，统一返回主键、审计字段与版本号
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */

@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "视图对象基类", description = "所有视图对象共用的主键、审计信息和乐观锁字段。")
public abstract class BaseVO implements Serializable {

    @Serial
    private static final long serialVersionUID = -3927461820394867153L;

    /**
     * 主键
     */
    @Schema(title = "主键 ID", description = "当前记录的唯一标识。")
    private Long id;

    /**
     * 创建时间
     */
    @Schema(title = "创建时间", description = "当前记录首次创建的时间。")
    private Instant createdAt;

    /**
     * 创建人 ID
     */
    @Schema(title = "创建人 ID", description = "创建当前记录的用户唯一标识。")
    private Long createdBy;

    /**
     * 创建人名称
     */
    @Schema(title = "创建人名称", description = "创建当前记录的用户名称。")
    private String createdByName;

    /**
     * 更新时间
     */
    @Schema(title = "更新时间", description = "当前记录最近一次更新的时间。")
    private Instant updatedAt;

    /**
     * 更新人 ID
     */
    @Schema(title = "更新人 ID", description = "最近一次更新当前记录的用户唯一标识。")
    private Long updatedBy;

    /**
     * 更新人名称
     */
    @Schema(title = "更新人名称", description = "最近一次更新当前记录的用户名称。")
    private String updatedByName;

    /**
     * 乐观锁版本号
     */
    @Schema(title = "乐观锁版本号", description = "当前记录的乐观锁版本号，用于识别并发修改。")
    private Integer version;
}
