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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.modules.system.api.enums.RecycleBinStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;
import java.util.Map;

/**
 * 回收站记录，保存已删除业务数据的摘要、归属和当前状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysRecycleBin extends BaseEntity {

    @Serial
    private static final long serialVersionUID = -4928173645109283746L;

    /**
     * 工作区类型：1 表示平台后台，2 表示租户工作区
     */
    private WorkspaceType workspaceType;

    /**
     * 业务类型编码，如 sales.order、system.announcement
     */
    private String bizType;

    /**
     * 被删除记录的主表主键 ID
     */
    private Long bizId;

    /**
     * 单据编号或业务编码
     */
    private String bizNo;

    /**
     * 业务展示标题或名称
     */
    private String bizTitle;

    /**
     * 删除时留存的关键只读摘要，不含敏感明文
     */
    private Map<String, Object> snapshotSummary;

    /**
     * 原业务记录所属组织 ID，可为空
     */
    private Long orgId;

    /**
     * 原业务记录所属部门 ID，可为空
     */
    private Long deptId;

    /**
     * 逻辑删除时间
     */
    private Instant deletedAt;

    /**
     * 执行删除的用户 ID
     */
    private Long deletedBy;

    /**
     * 执行删除的用户名称
     */
    private String deletedByName;

    /**
     * 自动物理清理到期时间，为空表示永久保留
     */
    private Instant expireAt;

    /**
     * 回收站记录状态
     */
    private RecycleBinStatus status;

    /**
     * 恢复时间
     */
    private Instant restoredAt;

    /**
     * 执行恢复的用户 ID
     */
    private Long restoredBy;

    /**
     * 执行恢复的用户名称
     */
    private String restoredByName;

    /**
     * 归属租户 ID，平台后台记录为空
     */
    private Long tenantId;

    /**
     * 判断当前记录是否仍处于可恢复状态
     *
     * @return {@code boolean} 可恢复时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public boolean isRecyclable() {
        return status == RecycleBinStatus.RECYCLABLE;
    }

    /**
     * 标记记录已恢复，并填写恢复操作信息
     *
     * @param restoredAt     恢复时间
     * @param restoredBy     恢复操作人 ID
     * @param restoredByName 恢复操作人名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public void markRestored(Instant restoredAt, Long restoredBy, String restoredByName) {
        this.status = RecycleBinStatus.RESTORED;
        this.restoredAt = restoredAt;
        this.restoredBy = restoredBy;
        this.restoredByName = restoredByName;
    }

    /**
     * 标记记录已彻底清理
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public void markPurged() {
        this.status = RecycleBinStatus.PURGED;
    }
}
