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

package cn.zclabs.panova.modules.system.api.message.receiver.dto;

import cn.zclabs.panova.common.util.CollectionUtils;
import lombok.Builder;

import java.util.List;
import java.util.Map;

/**
 * 扩展规则取接收人时可用的业务上下文，只读
 *
 * @param sceneCode    场景编码
 * @param tenantId     发送工作区的租户 ID，平台为空
 * @param related      人员基准编码到用户 ID 的映射
 * @param operatorId   操作人 ID，无人操作的系统事件为空
 * @param anchorOrgId  单据所属组织 ID
 * @param anchorDeptId 单据所属部门 ID
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Builder
public record MessageReceiverContextDTO(String sceneCode, Long tenantId, Map<String, List<Long>> related,
                                        Long operatorId, Long anchorOrgId, Long anchorDeptId) {

    /**
     * 人员基准映射复制为不可变视图
     *
     * @param sceneCode    场景编码
     * @param tenantId     发送工作区的租户 ID
     * @param related      人员基准编码到用户 ID 的映射
     * @param operatorId   操作人 ID
     * @param anchorOrgId  单据所属组织 ID
     * @param anchorDeptId 单据所属部门 ID
     */
    public MessageReceiverContextDTO {
        related = CollectionUtils.copyMap(related);
    }
}
