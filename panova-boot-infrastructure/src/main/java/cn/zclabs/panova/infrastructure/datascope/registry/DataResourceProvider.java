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

package cn.zclabs.panova.infrastructure.datascope.registry;

import java.util.List;

/**
 * 数据资源补充提供方 SPI，允许未挂载本地 MyBatis-Plus 实体的插件显式向 {@link DataResourceRegistry} 注册可授权资源
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public interface DataResourceProvider {

    /**
     * 提供需要纳入统一角色数据权限目录的数据资源定义
     *
     * @return {@link List} 数据资源元数据列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<DataResourceMetadata> provide();
}
