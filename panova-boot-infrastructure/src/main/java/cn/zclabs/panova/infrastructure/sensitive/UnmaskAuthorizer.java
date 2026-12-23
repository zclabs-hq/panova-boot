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

package cn.zclabs.panova.infrastructure.sensitive;


/**
 * 判断敏感字段能否显示原文的接口，由 {@code SensitiveSerializer} 在输出敏感字段时调用
 * <p>
 * 未授权或无法完成判断时，实现应返回 false，序列化器不会替实现方捕获判断异常
 * 多个 Spring 实现须能确定唯一候选，例如使用 Primary，不能把候选冲突当成没有授权器
 * 该方法在字段输出时频繁调用，应避免数据库访问等耗时操作
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@FunctionalInterface
public interface UnmaskAuthorizer {

    /**
     * 日志落盘使用：任何会话都不解除脱敏
     */
    UnmaskAuthorizer NEVER = type -> false;

    /**
     * 判断当前会话是否允许解除指定类型字段的脱敏
     * <p>
     * 无法识别当前会话、角色没有权限或检查过程出错时，都必须返回 {@code false}，避免意外显示敏感原文
     *
     * @param type 敏感字段类型，不同类型可以设置不同的查看权限
     * @return {@code true} 表示当前会话可看到该类型字段的明文；{@code false} 表示必须脱敏
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    boolean canUnmask(SensitiveType type);
}
