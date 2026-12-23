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

package cn.zclabs.panova.modules.system.api.recyclebin.spi;

import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRestoreCheckDTO;

/**
 * 通用回收站业务扩展点，由各业务模块实现并注册为 Spring Bean，由系统模块的注册表反向收集
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public interface RecycleBinHandler {

    /**
     * 全局唯一的业务类型编码，例如 {@code sales.order}、{@code system.announcement}
     *
     * @return {@link String} 业务类型编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    String bizType();

    /**
     * 业务类型展示名称的国际化消息键
     *
     * @return {@link String} 国际化键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    String labelI18nKey();

    /**
     * 该业务类型适用的工作区范围，可返回 {@link WorkspaceType#PLATFORM}、{@link WorkspaceType#TENANT} 或 {@link WorkspaceType#ALL}
     *
     * @return {@link WorkspaceType} 适用工作区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    WorkspaceType supportedWorkspace();

    /**
     * 恢复前校验：确认主表记录仍处于逻辑删除态、依赖组织部门有效且不存在唯一键冲突
     *
     * @param bizId 被删除记录主表主键 ID
     * @return {@link RecycleBinRestoreCheckDTO} 校验结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    RecycleBinRestoreCheckDTO checkRestore(Long bizId);

    /**
     * 执行恢复：在当前事务与工作区边界内将逻辑删除标记还原为未删除，并递增版本号
     *
     * @param bizId 被删除记录主表主键 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    void restore(Long bizId);

    /**
     * 声明关联的字段权限资源编码（如 {@code sales.order}），用于回收站列表按当前查看人裁剪隐藏快照字段
     * <p>
     * 返回空或未声明时表示该业务无字段权限控制，默认不执行字段裁剪
     *
     * @return {@link String} 字段权限资源编码，无字段权限控制时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    default String fieldPermissionResourceCode() {
        return null;
    }

    /**
     * 声明关联的数据权限资源编码（如 {@code sales.order}），用于回收站列表按原业务资源的 READ 范围过滤可见记录
     * <p>
     * 返回空或未声明时表示该业务不按组织、部门或归属人做行级隔离
     *
     * @return {@link String} 数据权限资源编码，无需行级数据范围过滤时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    default String dataResourceCode() {
        return null;
    }

    /**
     * 执行彻底删除：物理删除主表记录并清理关联业务附件等残留资源
     *
     * @param bizId 被删除记录主表主键 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    void purge(Long bizId);
}
