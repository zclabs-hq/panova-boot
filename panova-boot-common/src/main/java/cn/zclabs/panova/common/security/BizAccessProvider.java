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

package cn.zclabs.panova.common.security;

import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 由业务模块判断单据读取权限，每种单据提供一个实现
 * 只校验数据范围，按钮权限由各功能入口校验；单据 ID 全局唯一，调用方只按 ID 询问，不区分单据类型
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
public interface BizAccessProvider {

    /**
     * 当前用户能否读取该单据
     *
     * @param bizId 单据 ID
     * @return {@code boolean} 单据属于本实现且在当前用户的读取范围内时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    boolean canRead(Long bizId);

    /**
     * 批量判断读取权限，结果与逐个调用 {@link #canRead(Long)} 相同；单据列表等批量场景由实现改为一次查询
     *
     * @param bizIds 单据 ID
     * @return {@link Set} 当前用户能读取的单据 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    default Set<Long> filterReadable(Collection<Long> bizIds) {
        return bizIds.stream().filter(this::canRead).collect(Collectors.toSet());
    }
}
