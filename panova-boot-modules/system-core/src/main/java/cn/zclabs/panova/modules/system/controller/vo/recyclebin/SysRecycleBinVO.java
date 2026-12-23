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

package cn.zclabs.panova.modules.system.controller.vo.recyclebin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.Map;

/**
 * 回收站列表展示视图
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@Schema(title = "回收站记录", description = "回收站列表与详情展示视图。")
public class SysRecycleBinVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 5391847263019485721L;

    /**
     * 主键 ID
     */
    @Schema(description = "主键 ID")
    private Long id;

    /**
     * 工作区类型码：1 平台后台，2 租户工作区
     */
    @Schema(description = "工作区类型：1 平台后台，2 租户工作区")
    private Integer workspaceType;

    /**
     * 业务类型编码
     */
    @Schema(description = "业务类型编码")
    private String bizType;

    /**
     * 业务类型展示名称，对应模块未装配时回退为业务类型编码
     */
    @Schema(description = "业务类型展示名称")
    private String bizTypeLabel;

    /**
     * 被删除记录主表主键 ID
     */
    @Schema(description = "被删除记录主表主键 ID")
    private Long bizId;

    /**
     * 单据编号或业务编码
     */
    @Schema(description = "单据编号或业务编码")
    private String bizNo;

    /**
     * 业务展示标题或名称
     */
    @Schema(description = "业务展示标题或名称")
    private String bizTitle;

    /**
     * 删除时留存的关键只读摘要
     */
    @Schema(description = "删除时留存的关键只读摘要")
    private Map<String, Object> snapshotSummary;

    /**
     * 原业务记录所属组织 ID
     */
    @Schema(description = "原业务记录所属组织 ID")
    private Long orgId;

    /**
     * 原业务记录所属部门 ID
     */
    @Schema(description = "原业务记录所属部门 ID")
    private Long deptId;

    /**
     * 逻辑删除时间
     */
    @Schema(description = "逻辑删除时间")
    private Instant deletedAt;

    /**
     * 执行删除的用户 ID
     */
    @Schema(description = "执行删除的用户 ID")
    private Long deletedBy;

    /**
     * 执行删除的用户名称
     */
    @Schema(description = "执行删除的用户名称")
    private String deletedByName;

    /**
     * 自动物理清理到期时间，为空表示永久保留
     */
    @Schema(description = "自动物理清理到期时间，为空表示永久保留")
    private Instant expireAt;

    /**
     * 回收站状态码：0 可恢复，1 已恢复，2 已彻底清理
     */
    @Schema(description = "回收站状态：0 可恢复，1 已恢复，2 已彻底清理")
    private Integer status;

    /**
     * 恢复时间
     */
    @Schema(description = "恢复时间")
    private Instant restoredAt;

    /**
     * 执行恢复的用户 ID
     */
    @Schema(description = "执行恢复的用户 ID")
    private Long restoredBy;

    /**
     * 执行恢复的用户名称
     */
    @Schema(description = "执行恢复的用户名称")
    private String restoredByName;

    /**
     * 对应业务模块的处理器当前是否已装配可用
     */
    @Schema(description = "对应业务模块处理器当前是否已装配可用")
    private boolean handlerAvailable;

    /**
     * 乐观锁版本号
     */
    @Schema(description = "乐观锁版本号")
    private Integer version;
}
