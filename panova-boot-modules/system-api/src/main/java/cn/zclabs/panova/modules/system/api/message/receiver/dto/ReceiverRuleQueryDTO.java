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

import java.util.List;
import java.util.Map;

/**
 * 按接收人规则计算用户时的入参
 *
 * @param rules        规则，按列表顺序计算
 * @param anchorOrgId  单据所属组织 ID，角色、岗位按单据限定范围时使用
 * @param anchorDeptId 单据所属部门 ID，角色、岗位按单据限定范围和直属上级解析时使用
 * @param persons      人员基准编码到用户 ID 的映射，审批中为 {@code initiator} 对应发起人
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record ReceiverRuleQueryDTO(List<ReceiverRuleCriteriaDTO> rules, Long anchorOrgId,
                                   Long anchorDeptId, Map<String, List<Long>> persons) {

    /**
     * 规则和人员基准复制为不可变视图
     *
     * @param rules        规则
     * @param anchorOrgId  单据所属组织 ID
     * @param anchorDeptId 单据所属部门 ID
     * @param persons      人员基准编码到用户 ID 的映射
     */
    public ReceiverRuleQueryDTO {
        rules = CollectionUtils.copyList(rules);
        persons = CollectionUtils.copyMap(persons);
    }
}
