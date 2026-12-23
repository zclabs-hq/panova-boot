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

package cn.zclabs.panova.modules.system.api.message.scene.spi;

import java.util.List;

/**
 * 模块登记消息场景的入口，实现注册为 Spring Bean，消息中心启动时收集全部实现并校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public interface MessageSceneProvider {

    /**
     * 本模块声明的场景
     *
     * @return {@link List} 场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<MessageSceneDefinition> scenes();
}
