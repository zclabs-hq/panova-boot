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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.api.message.receiver.SysReceiverRuleApi;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleCriteriaDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleQueryDTO;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageSceneAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.model.ReceiverRuleBasis;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRoleRepository;
import com.google.common.base.Suppliers;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Supplier;

/**
 * 供其他模块按接收人规则计算接收人，按当前工作区计算
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Service
@RequiredArgsConstructor
public class SysReceiverRuleApiService implements SysReceiverRuleApi {

    private final SysReceiverRuleService sysReceiverRuleService;

    private final SysTenantRepository sysTenantRepository;
    private final SysUserRoleRepository sysUserRoleRepository;

    private final SysMessageSceneAssembler sysMessageSceneAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public List<Long> listUserIds(ReceiverRuleQueryDTO query) {
        return sysReceiverRuleService.listUserIds(basisOf(query), query.rules());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public boolean containsUser(ReceiverRuleQueryDTO query, Long userId) {
        return sysReceiverRuleService.containsUser(basisOf(query), query.rules(), userId);
    }

    @Override
    public Set<Long> matchingIds(Map<Long, ReceiverRuleQueryDTO> queries, Long userId) {
        // 单据归属或人员基准不同，即使规则相同也要分别判断
        Map<ReceiverRuleBasis, Map<ReceiverRuleCriteriaDTO, Boolean>> matches = new HashMap<>();
        Supplier<Boolean> active = Suppliers.memoize(() -> !listActiveMembers(List.of(userId)).isEmpty());
        Set<Long> ids = new HashSet<>();
        queries.forEach((id, query) -> {
            ReceiverRuleBasis basis = basisOf(query);
            var byRule = matches.computeIfAbsent(basis, _ -> new HashMap<>());
            boolean included = SysReceiverRuleService.matchesRules(query.rules(), rule ->
                byRule.computeIfAbsent(rule, r -> sysReceiverRuleService.listRuleUsers(basis, r).userIds().contains(userId)));
            if (included && active.get()) {
                ids.add(id);
            }
        });
        return ids;
    }

    /**
     * 查询转规则计算的输入，工作区取当前上下文
     *
     * @param query 规则、单据组织部门和人员基准
     * @return {@link ReceiverRuleBasis} 规则计算的输入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private ReceiverRuleBasis basisOf(ReceiverRuleQueryDTO query) {
        return sysMessageSceneAssembler.toBasis(query, UserContextHolder.tenantId());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public List<List<Long>> listInvalidReferences(List<ReceiverRuleCriteriaDTO> rules) {
        Long tenantId = UserContextHolder.tenantId();
        return sysReceiverRuleService.invalidReferencesByRule(tenantId, rules);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public List<Long> listFallbackUserIds() {
        Long tenantId = UserContextHolder.tenantId();
        if (tenantId == null) {
            List<Long> admins = sysUserRoleRepository.findPlatformUserIdsByRoleCode(RoleCode.PLATFORM_ADMIN.getCode());
            return sysReceiverRuleService.listActiveMembers(null, admins);
        }
        SysTenant tenant = sysTenantRepository.findById(tenantId);
        if (tenant == null || tenant.getOwnerUserId() == null) {
            return List.of();
        }
        return sysReceiverRuleService.listActiveMembers(tenantId, List.of(tenant.getOwnerUserId()));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public List<Long> listActiveMembers(Collection<Long> userIds) {
        if (ObjectUtils.isEmpty(userIds)) {
            return List.of();
        }
        return sysReceiverRuleService.listActiveMembers(UserContextHolder.tenantId(), userIds);
    }
}
