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

package cn.zclabs.panova.modules.system.domain.valueobject;

import cn.zclabs.panova.common.util.CollectionUtils;

import java.io.Serial;
import java.io.Serializable;
import java.util.Map;

/**
 * 站内信的跳转目标：场景声明的路由加业务传入的参数
 *
 * @param route  前端路由
 * @param params 路由参数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageAction(String route, Map<String, Object> params) implements Serializable {

    @Serial
    private static final long serialVersionUID = -365500353063926820L;

    /**
     * 参数为空时使用空映射；参数值允许为空，因此不用 {@link Map#copyOf}
     *
     * @param route  前端路由
     * @param params 路由参数
     */
    public MessageAction {
        params = CollectionUtils.copyOrderedMap(params);
    }
}
