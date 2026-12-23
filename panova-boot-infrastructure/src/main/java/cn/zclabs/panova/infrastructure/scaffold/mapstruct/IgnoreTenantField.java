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

package cn.zclabs.panova.infrastructure.scaffold.mapstruct;

import org.mapstruct.Mapping;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.ANNOTATION_TYPE;
import static java.lang.annotation.ElementType.METHOD;

/**
 * 在标注的 MapStruct 映射方法中忽略目标 tenantId，不影响其他映射方法
 * 租户工作区的插入填充由 AuditFieldFillHandler 根据当前租户上下文处理，本注解不校验租户权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Target({METHOD, ANNOTATION_TYPE})
@Retention(RetentionPolicy.CLASS)
@Mapping(target = "tenantId", ignore = true)
public @interface IgnoreTenantField {
}
