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

package cn.zclabs.panova.plugins.log.storage.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

import java.util.List;

/**
 * 异常分类，对应 log_exception.exception_type 的 CHECK 集合；只用于异常日志，不作操作或登录结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@ContractEnum(dict = true)
public enum LogExceptionType {

    /**
     * 外部依赖故障，如数据库、Redis、下游接口
     */
    DEPENDENCY,

    /**
     * 代码缺陷，如空指针、类型转换、非法状态
     */
    BUG,

    /**
     * 未归类的运行时异常
     */
    UNEXPECTED,

    /**
     * 未登录或令牌无效
     */
    AUTHENTICATION,

    /**
     * 已登录但无权限
     */
    AUTHORIZATION,

    /**
     * 业务规则拒绝
     */
    BUSINESS,

    /**
     * 入参校验失败
     */
    VALIDATION;

    /** 平台概览只统计依赖故障、代码缺陷和未归类的运行时异常 */
    public static final List<String> SYSTEM_TYPES = List.of(DEPENDENCY.name(), BUG.name(), UNEXPECTED.name());
}
