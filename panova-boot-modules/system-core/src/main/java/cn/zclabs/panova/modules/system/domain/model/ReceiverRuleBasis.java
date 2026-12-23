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

package cn.zclabs.panova.modules.system.domain.model;

import cn.zclabs.panova.common.util.CollectionUtils;

import java.util.List;
import java.util.Map;

/**
 * 按接收人规则计算接收人时的基准：所在工作区、人员基准和单据所属组织部门
 *
 * @param tenantId     工作区租户 ID，平台为空
 * @param persons      人员基准编码到用户 ID 的映射
 * @param anchorOrgId  单据所属组织 ID
 * @param anchorDeptId 单据所属部门 ID
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record ReceiverRuleBasis(Long tenantId, Map<String, List<Long>> persons, Long anchorOrgId, Long anchorDeptId) {

    /**
     * 人员基准复制为不可变视图
     *
     * @param tenantId     工作区租户 ID
     * @param persons      人员基准编码到用户 ID 的映射
     * @param anchorOrgId  单据所属组织 ID
     * @param anchorDeptId 单据所属部门 ID
     */
    public ReceiverRuleBasis {
        persons = CollectionUtils.copyMap(persons);
    }
}
