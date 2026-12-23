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

package cn.zclabs.panova.modules.system.api.org;

import cn.zclabs.panova.common.enums.LeaderState;
import cn.zclabs.panova.modules.system.api.org.dto.DirectLeaderResultDTO;

import java.util.ArrayList;
import java.util.List;

/**
 * 其他模块查找用户直属上级时使用，消息中心的接收人规则和工作流的“直属上级审批”共用
 * <p>
 * 按当前工作区（平台或租户）查找，平台与各租户的汇报关系互相独立
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public interface SysDirectLeaderApi {

    /**
     * 查询用户向上第 N 级的直属上级，并区分找不到的原因；每一级按以下顺序查找：
     * <ol>
     * <li>单据所属部门中该用户的直属上级</li>
     * <li>主部门中该用户的直属上级</li>
     * <li>主部门负责人；本人就是负责人时，取上级部门的负责人</li>
     * </ol>
     * 一级有多人时全部返回，下一级从这些人分别向上；失效人员剔除，剔除后为空按未设置往下找
     * <p>
     * 找不到时，这一级还有上级但都已在更低的层级出现过的为 {@link LeaderState#CYCLE}，没有任何上级的为 {@link LeaderState#TOP}；循环只在闭合的那一级返回，
     * 更高的层级已没有新的上级，返回 {@link LeaderState#TOP}
     *
     * @param userId     起点用户 ID
     * @param billDeptId 单据所属部门 ID；没有单据部门时为 null
     * @param level      第几级，至少为 1
     * @return {@link DirectLeaderResultDTO} 这一级的上级和结果类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    DirectLeaderResultDTO getDirectLeaders(Long userId, Long billDeptId, int level);

    /**
     * 从起点向上逐级查询，到顶或遇到循环时以该状态结束
     *
     * @param userId     起点用户
     * @param billDeptId 单据所属部门
     * @param levels     最多查询的级数
     * @return {@link List} 各级上级及停止原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    default List<DirectLeaderResultDTO> listDirectLeaderLevels(Long userId, Long billDeptId, int levels) {
        List<DirectLeaderResultDTO> results = new ArrayList<>();
        for (int level = 1; level <= levels; level++) {
            DirectLeaderResultDTO result = getDirectLeaders(userId, billDeptId, level);
            results.add(result);
            if (result.state() != LeaderState.FOUND) {
                break;
            }
        }
        return results;
    }
}
