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

package cn.zclabs.panova.modules.system.api.recyclebin.dto;

import lombok.Builder;

import java.util.Map;

/**
 * 写入回收站记录的命令对象
 *
 * @param bizType         业务类型编码，需与已注册的回收站处理器一致
 * @param bizId           被删除业务记录的主表主键 ID
 * @param bizNo           业务单据编号或编码，可为空
 * @param bizTitle        业务展示标题或名称
 * @param snapshotSummary 删除时留存的关键只读摘要，严禁包含密钥或敏感明文，可为空
 * @param orgId           原记录所属组织 ID，可为空
 * @param deptId          原记录所属部门 ID，可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Builder
public record RecycleBinRecordCommandDTO(
    String bizType,
    Long bizId,
    String bizNo,
    String bizTitle,
    Map<String, Object> snapshotSummary,
    Long orgId,
    Long deptId
) {
}
