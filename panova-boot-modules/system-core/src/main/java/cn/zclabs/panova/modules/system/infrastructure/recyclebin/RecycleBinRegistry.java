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

package cn.zclabs.panova.modules.system.infrastructure.recyclebin;

import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.modules.system.api.recyclebin.spi.RecycleBinHandler;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 启动时收集各业务模块注册的回收站处理器，按业务类型编码索引
 * 业务类型编码为空或重复登记时在启动期直接失败
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Component
public class RecycleBinRegistry {

    /**
     * 业务类型编码到回收站处理器的有序只读映射
     */
    private final Map<String, RecycleBinHandler> handlers;

    /**
     * 按业务类型编码升序排列的回收站处理器只读列表
     */
    private final List<RecycleBinHandler> orderedHandlers;

    /**
     * 汇总容器中全部回收站处理器并校验业务类型唯一性
     *
     * @param handlers 容器中装配的全部回收站处理器
     * @throws IllegalStateException 业务类型编码为空或重复注册时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public RecycleBinRegistry(List<RecycleBinHandler> handlers) {
        Map<String, RecycleBinHandler> index = new LinkedHashMap<>();
        List<RecycleBinHandler> sorted = handlers == null ? List.of() : handlers.stream()
            .sorted(Comparator.comparing(
                handler -> StringUtils.trimToNull(handler.bizType()),
                Comparator.nullsFirst(String::compareTo)))
            .toList();
        for (RecycleBinHandler handler : sorted) {
            String bizType = StringUtils.trimToNull(handler.bizType());
            if (bizType == null) {
                throw new IllegalStateException("回收站处理器业务类型编码不能为空, class=%s"
                    .formatted(handler.getClass().getName()));
            }
            if (handler.supportedWorkspace() == null) {
                throw new IllegalStateException("回收站处理器适用工作区不能为空, bizType=%s".formatted(bizType));
            }
            RecycleBinHandler previous = index.putIfAbsent(bizType, handler);
            if (previous != null) {
                throw new IllegalStateException("回收站处理器业务类型重复注册, bizType=%s, existing=%s, duplicate=%s"
                    .formatted(bizType, previous.getClass().getName(), handler.getClass().getName()));
            }
        }
        this.handlers = Collections.unmodifiableMap(index);
        this.orderedHandlers = List.copyOf(index.values());
    }

    /**
     * 按业务类型编码查找处理器
     *
     * @param bizType 业务类型编码
     * @return {@link Optional} 对应的处理器；未装配对应模块或未注册时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public Optional<RecycleBinHandler> find(String bizType) {
        if (StringUtils.isBlank(bizType)) {
            return Optional.empty();
        }
        return Optional.ofNullable(handlers.get(bizType.trim()));
    }

    /**
     * 按业务类型查找适用于指定工作区的处理器
     *
     * @param bizType       业务类型编码
     * @param workspaceType 当前工作区类型
     * @return {@link Optional} 已装配且覆盖该工作区的处理器；业务模块未装配或不适用时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public Optional<RecycleBinHandler> find(String bizType, WorkspaceType workspaceType) {
        return find(bizType).filter(handler -> handler.supportedWorkspace().covers(workspaceType));
    }

    /**
     * 按工作区列出当前已装配且支持该工作区的全部处理器
     *
     * @param workspaceType 当前工作区类型（平台或租户）
     * @return {@link List} 支持当前工作区的处理器列表，按业务类型编码排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public List<RecycleBinHandler> listByWorkspace(WorkspaceType workspaceType) {
        if (workspaceType == null || workspaceType == WorkspaceType.ALL) {
            return List.of();
        }
        return orderedHandlers.stream()
            .filter(handler -> handler.supportedWorkspace().covers(workspaceType))
            .toList();
    }
}
