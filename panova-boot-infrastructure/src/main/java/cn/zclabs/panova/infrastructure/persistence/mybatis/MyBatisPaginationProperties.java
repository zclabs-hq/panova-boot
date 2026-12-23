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

package cn.zclabs.panova.infrastructure.persistence.mybatis;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 分页限制配置，用于限制每页最大条数，并设置页码超过总页数时的处理方式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "panova.mybatis.pagination")
public class MyBatisPaginationProperties {

    /**
     * 每页允许查询的最大条数，超出时由 MyBatis-Plus 自动截断
     *
     * @since 1.0.0 - 2026-01-17
     */
    @NotNull(message = "{common.validation.pagination.max-size.required}")
    @Min(value = 1, message = "{common.validation.pagination.max-size.min}")
    private Long maxLimit = 200L;

    /**
     * 请求页码超过总页数时是否返回第一页
     */
    private boolean overflowToFirstPage = false;
}
