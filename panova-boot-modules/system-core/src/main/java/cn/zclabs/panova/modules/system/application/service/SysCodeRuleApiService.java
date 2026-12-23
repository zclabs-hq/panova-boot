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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.api.coderule.SysCodeRuleApi;
import cn.zclabs.panova.modules.system.api.enums.CodeDateSource;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 按当前工作区、规则和变量取号，租户使用平台规则时仍按租户计数
 * 仅读取规则所需变量，调用方传值优先，缺失业务变量在渲染时报错
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Service
@RequiredArgsConstructor
public class SysCodeRuleApiService implements SysCodeRuleApi {

    private final SysCodeIssuedService sysCodeIssuedService;
    private final SysCodeRuleService sysCodeRuleService;

    private final SysDeptRepository sysDeptRepository;
    private final SysOrgRepository sysOrgRepository;
    private final SysTenantRepository sysTenantRepository;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public String next(String ruleCode, Map<String, String> variables, LocalDate businessDate) {
        Long tenantId = UserContextHolder.tenantId();
        SysCodeRule rule = sysCodeRuleService.getEffectiveRule(tenantId, ruleCode);
        return sysCodeIssuedService.issue(tenantId, rule, getDate(rule, businessDate),
            getVariableValues(rule.getRuleCode(), rule.usedVariables(), variables, new HashMap<>()));
    }

    @Override
    public List<String> nextBatch(String ruleCode, List<Map<String, String>> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Long tenantId = UserContextHolder.tenantId();
        SysCodeRule rule = sysCodeRuleService.getEffectiveRule(tenantId, ruleCode);
        Set<String> used = rule.usedVariables();
        Map<String, String> builtIns = new HashMap<>();
        // 每行仍按取号当日计算周期，流水递增和已发编号登记各自提交
        return rows.stream().map(row -> sysCodeIssuedService.issue(tenantId, rule, getDate(rule, null),
            getVariableValues(rule.getRuleCode(), used, row, builtIns))).toList();
    }

    /**
     * 确定取号日期，只算一次，业务日期来源的规则优先用传入的业务日期
     *
     * @param rule         实际使用的规则
     * @param businessDate 业务日期，可为空
     * @return {@link LocalDate} 取号使用的日期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private LocalDate getDate(SysCodeRule rule, LocalDate businessDate) {
        return rule.getDateSource() == CodeDateSource.BUSINESS_DATE && businessDate != null
            ? businessDate : LocalDate.now(TimeZones.DEFAULT_ZONE);
    }

    /**
     * 合并调用方传入的变量和规则用到的内置变量
     *
     * @param ruleCode 规则编码，用于错误信息
     * @param used     规则实际用到的变量编码
     * @param provided 调用方传入的变量，可为空
     * @param builtIns 本批按需读取的会话变量
     * @return {@link Map} 变量取值，业务变量缺失时不出现
     * @throws BizException 内置变量在会话中取不到值时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private Map<String, String> getVariableValues(String ruleCode, Set<String> used, Map<String, String> provided,
                                                  Map<String, String> builtIns) {
        // 1. 优先保留调用方提供的非空变量值
        Map<String, String> values = new HashMap<>();
        if (provided != null) {
            provided.forEach((code, value) -> {
                if (StringUtils.isEmpty(value)) {
                    return;
                }

                values.put(code, value);
            });
        }

        // 2. 仅补齐规则实际使用且调用方未提供的内置变量，缺少所需会话信息时拒绝生成编号
        UserContext.Session session = UserContextHolder.session();
        if (used.contains(CodeVariables.TENANT_CODE) && !values.containsKey(CodeVariables.TENANT_CODE)) {
            putSessionVariable(values, ruleCode, CodeVariables.TENANT_CODE,
                builtIns.computeIfAbsent(CodeVariables.TENANT_CODE, _ -> getTenantCode(session)));
        }
        if (used.contains(CodeVariables.ORG_CODE) && !values.containsKey(CodeVariables.ORG_CODE)) {
            putSessionVariable(values, ruleCode, CodeVariables.ORG_CODE,
                builtIns.computeIfAbsent(CodeVariables.ORG_CODE, _ -> getOrgCode(session)));
        }
        if (used.contains(CodeVariables.DEPT_CODE) && !values.containsKey(CodeVariables.DEPT_CODE)) {
            putSessionVariable(values, ruleCode, CodeVariables.DEPT_CODE,
                builtIns.computeIfAbsent(CodeVariables.DEPT_CODE, _ -> getDeptCode(session)));
        }
        return values;
    }

    /**
     * 写入内置变量的取值，取不到时报错
     *
     * @param values       变量取值
     * @param ruleCode     规则编码
     * @param variableCode 变量编码
     * @param value        从会话取到的值，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void putSessionVariable(Map<String, String> values, String ruleCode, String variableCode, String value) {
        if (StringUtils.isEmpty(value)) {
            throw BizException.i18n("code.rule.variable.value-required", ruleCode, variableCode);
        }
        values.put(variableCode, value);
    }

    /**
     * 会话中租户的编码
     *
     * @param session 当前会话
     * @return {@link String} 租户编码，平台工作区或租户不存在时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private String getTenantCode(UserContext.Session session) {
        if (session.tenantId() == null) {
            return null;
        }
        SysTenant tenant = sysTenantRepository.findById(session.tenantId());
        return tenant == null ? null : tenant.getCode();
    }

    /**
     * 会话中当前组织的编码
     *
     * @param session 当前会话
     * @return {@link String} 组织编码，没有当前组织或组织不存在时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private String getOrgCode(UserContext.Session session) {
        Long orgId = session.currentOrgId();
        if (orgId == null) {
            return null;
        }
        return sysOrgRepository.findCodeById(orgId);
    }

    /**
     * 会话中当前部门的编码
     *
     * @param session 当前会话
     * @return {@link String} 部门编码，没有当前部门或部门不存在时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private String getDeptCode(UserContext.Session session) {
        Long deptId = session.currentDeptId();
        if (deptId == null) {
            return null;
        }
        return sysDeptRepository.findCodeById(deptId);
    }
}
