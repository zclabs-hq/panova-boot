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

package cn.zclabs.panova.modules.system.api.message.receiver;

import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleCriteriaDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleQueryDTO;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 其他模块按接收人规则计算接收人时使用，与消息中心的接收人计算是同一份实现；按当前工作区计算，只返回工作区内的有效成员
 * <p>
 * 人员、部门等名称和选人选项见 {@link cn.zclabs.panova.modules.system.api.org.SysOrgAffiliationApi}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public interface SysReceiverRuleApi {

    /**
     * 计算规则命中的用户：包含规则的并集减去排除规则的并集，只保留当前工作区的有效成员
     * <p>
     * 规则之间按列表顺序，指定用户按选择顺序，其他规则内按用户 ID 升序，重复的人保留首次出现的位置；
     * 引用失效、缺少人员基准或范围参照的规则不产生结果
     *
     * @param query 规则、单据组织部门和人员基准
     * @return {@link List} 用户 ID；没有命中时为空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<Long> listUserIds(ReceiverRuleQueryDTO query);

    /**
     * 判断指定用户是否满足规则，与 {@link #listUserIds} 采用相同规则；只判断这一个人，不汇总全部命中的用户
     *
     * @param query  规则、单据组织部门和人员基准
     * @param userId 用户 ID
     * @return {@code true} 命中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    boolean containsUser(ReceiverRuleQueryDTO query, Long userId);

    /**
     * 批量判断同一用户符合哪些接收范围，各范围独立计算包含和排除规则
     *
     * @param queries 按业务 ID 分组的规则和人员基准
     * @param userId  用户 ID
     * @return {@link Set} 命中的业务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    Set<Long> matchingIds(Map<Long, ReceiverRuleQueryDTO> queries, Long userId);

    /**
     * 找出每条规则中已失效的引用：用户已离开当前工作区，角色、岗位、部门或组织已删除、停用或不属于当前工作区
     *
     * @param rules 规则
     * @return {@link List} 与 {@code rules} 同序，每项为该规则失效的 ID；没有失效引用或规则不引用 ID 时为空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<List<Long>> listInvalidReferences(List<ReceiverRuleCriteriaDTO> rules);

    /**
     * 规则未命中任何用户时的默认接收人：租户工作区取租户所有者，所有者已不是有效成员时为空；平台工作区取平台管理员角色的有效成员
     *
     * @return {@link List} 用户 ID，按 ID 升序；没有时为空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<Long> listFallbackUserIds();

    /**
     * 按原顺序筛出当前工作区的有效成员，已离开工作区、停用或删除的用户去掉
     *
     * @param userIds 用户 ID
     * @return {@link List} 有效成员的用户 ID，顺序不变；入参为空时为空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<Long> listActiveMembers(Collection<Long> userIds);
}
