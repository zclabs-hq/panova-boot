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

package cn.zclabs.panova.modules.system.api.message.spi;

/**
 * 个人消息概况中的待办数量扩展，由业务模块实现并注册为 Spring Bean
 * <p>
 * 个人收件箱概况汇总各模块提供的当前用户待办数，未装配实现时返回 0
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
public interface MessageTodoCountProvider {

    /**
     * 统计当前用户在当前工作区下的待办数量
     *
     * @return {@code long} 待办数量，无可用引擎或无待办时返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    long countTodo();
}
