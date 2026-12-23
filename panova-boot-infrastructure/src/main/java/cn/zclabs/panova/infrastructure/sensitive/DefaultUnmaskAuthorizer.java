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
 * 未提供解除脱敏策略时使用的默认授权器，始终拒绝输出敏感字段原值
 * <p>
 * Spring 中缺少其他 {@link UnmaskAuthorizer} 实现时启用，敏感字段仍保持脱敏
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public final class DefaultUnmaskAuthorizer implements UnmaskAuthorizer {

    /**
     * 对所有敏感字段类型返回拒绝，不读取当前用户或角色
     *
     * @param type 敏感字段类型，本实现不区分类型
     * @return {@code boolean} 始终为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    public boolean canUnmask(SensitiveType type) {
        return false;
    }
}
