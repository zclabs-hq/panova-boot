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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.assembler.SysCodeSequenceAssembler;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeSequenceSetDTO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeSequenceVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeSequence;
import cn.zclabs.panova.modules.system.domain.repository.SysCodeSequenceRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.CodeSequenceKey;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

/**
 * 查询、递增和设置工作区流水，租户使用平台规则时仍独立计数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Service
@RequiredArgsConstructor
public class SysCodeSequenceService {

    /**
     * 计数行列表上限，按最近更新排序
     */
    private static final int LIST_LIMIT = 200;

    private final SysCodeSequenceRepository sysCodeSequenceRepository;

    private final OperationLogRecorder operationLog;

    private final SysCodeRuleService sysCodeRuleService;

    private final SysCodeSequenceAssembler sysCodeSequenceAssembler;

    /**
     * 原子递增，计数键不存在时以初始值创建，已存在时加增量；加入调用方事务，行锁持有到提交
     *
     * @param key          计数键
     * @param initialValue 计数键不存在时写入的值，即这一批最后一个流水值
     * @param delta        计数键已存在时增加的值，即数量乘以步长
     * @return {@code long} 执行后的当前值，即这一批最后一个流水值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public long createOrAdvance(CodeSequenceKey key, long initialValue, long delta) {
        return sysCodeSequenceRepository.saveOrAdvance(key, initialValue, delta);
    }

    /**
     * 查询规则最近更新的计数行，带下一个编号
     *
     * @param tenantId 租户 ID，平台工作区为 {@code null} 时查平台，租户工作区忽略
     * @param ruleCode 规则编码
     * @return {@link List} 计数行，按更新时间倒序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public List<SysCodeSequenceVO> listSequences(Long tenantId, String ruleCode) {
        Long pickedTenantId = sysCodeRuleService.getWorkspaceTenantId(tenantId);
        SysCodeRule rule = usableRuleOrNull(pickedTenantId, ruleCode);
        return sysCodeSequenceRepository.findRecentByRuleCode(pickedTenantId, ruleCode, LIST_LIMIT).stream()
            .map(sequence -> toVO(sequence, rule)).toList();
    }

    /**
     * 批量设置当前流水值，只能调大，计数键不存在时按设置值创建
     *
     * @param tenantId 租户 ID，平台工作区为 {@code null} 时设置平台，租户工作区忽略
     * @param setDTO   规则编码及要设置的计数键与值
     * @return {@link List} 设置后各计数键的当前值
     * @throws BizException 计数键与规则的重置周期或计数维度不匹配、流水值小于已有值，或规则不可用时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public List<SysCodeSequenceVO> updateSequences(Long tenantId, SysCodeSequenceSetDTO setDTO) {
        // 1. 确定目标工作区，并读取当前生效的编码规则
        String ruleCode = StringUtils.trim(setDTO.ruleCode());
        Long pickedTenantId = sysCodeRuleService.getWorkspaceTenantId(tenantId);
        SysCodeRule rule = sysCodeRuleService.getEffectiveRule(pickedTenantId, ruleCode);

        // 2. 先校验计数键，批量读取旧值，重复键仍按原行逐项检查，不能用较大值掩盖调低流水值的请求
        Set<String> dimensions = new HashSet<>(rule.getSequenceDimensions());
        List<CodeSequenceKey> keys = new ArrayList<>(setDTO.items().size());
        BizException keyError = null;
        for (SysCodeSequenceSetDTO.Item item : setDTO.items()) {
            try {
                assertKeyMatches(rule, dimensions, item, keys.size() + 1);
            } catch (BizException ex) {
                // 先检查前面各行是否调低了流水值，仍按提交顺序报告首个错误
                keyError = ex;
                break;
            }
            keys.add(new CodeSequenceKey(pickedTenantId, ruleCode, item.periodValue(), item.dimensions()));
        }
        Map<CodeSequenceKey, Long> beforeValues = sysCodeSequenceRepository.findCurrentValues(
            pickedTenantId, ruleCode, keys.stream().distinct().toList());
        Map<CodeSequenceKey, SysCodeSequence> merged = new LinkedHashMap<>();
        for (int index = 0; index < keys.size(); index++) {
            SysCodeSequenceSetDTO.Item item = setDTO.items().get(index);
            CodeSequenceKey key = keys.get(index);
            Long stored = beforeValues.get(key);
            if (stored != null && item.currentValue() < stored) {
                throw BizException.i18n("code.rule.sequence.value.lower", index + 1, stored);
            }
            merged.merge(key, sysCodeSequenceAssembler.toEntity(item),
                (left, right) -> left.getCurrentValue() >= right.getCurrentValue() ? left : right);
        }

        if (keyError != null) {
            throw keyError;
        }

        // 3. 批量写入，并只为实际变化的流水值记录操作日志
        List<SysCodeSequence> updated = sysCodeSequenceRepository.saveOrRaiseAll(pickedTenantId, ruleCode,
            List.copyOf(merged.values()));
        boolean changed = updated.stream().anyMatch(sequence -> !Objects.equals(
            beforeValues.get(new CodeSequenceKey(pickedTenantId, ruleCode, sequence.getPeriodValue(), sequence.getDimensions())),
            sequence.getCurrentValue()));
        if (changed) {
            operationLog.update(rule.getId(), ruleCode)
                .record("system.operation.code-sequence.update");
        }
        return updated.stream().map(sequence -> toVO(sequence, rule)).toList();
    }

    /**
     * 取工作区当前可用的规则，不可用时返回 {@code null}，计数行仍可列出
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param ruleCode 规则编码
     * @return {@link SysCodeRule} 当前使用的规则，不可用时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private SysCodeRule usableRuleOrNull(Long tenantId, String ruleCode) {
        try {
            return sysCodeRuleService.getEffectiveRule(tenantId, ruleCode);
        } catch (BizException ex) {
            return null;
        }
    }

    /**
     * 校验计数键与规则一致，周期值符合重置周期，维度恰好是计数维度，值不为负且不超上限
     *
     * @param rule     规则
     * @param expected 规则要求的维度
     * @param item     提交的计数键和流水值
     * @param position 第几项，从 1 开始，用于错误信息
     * @throws BizException 不一致时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void assertKeyMatches(SysCodeRule rule, Set<String> expected, SysCodeSequenceSetDTO.Item item, int position) {
        if (!rule.getResetCycle().isValidPeriod(item.periodValue())) {
            throw BizException.i18n("code.rule.sequence.period.invalid", position, rule.getResetCycle().name());
        }
        if (!expected.equals(item.dimensions().keySet()) || item.dimensions().values().stream().anyMatch(StringUtils::isEmpty)) {
            throw BizException.i18n("code.rule.sequence.dimension.invalid", position);
        }
        if (item.currentValue() < 0 || item.currentValue() > SysCodeRule.maxSequenceValue(SysCodeRule.MAX_SEQUENCE_LENGTH)) {
            throw BizException.i18n("code.rule.sequence.value.invalid", position);
        }
    }

    /**
     * 计数行转视图，下一个编号按计数键中的周期值和维度值还原
     *
     * @param sequence 计数行
     * @param rule     当前使用的规则，不可用时为 {@code null}
     * @return {@link SysCodeSequenceVO} 计数视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private SysCodeSequenceVO toVO(SysCodeSequence sequence, SysCodeRule rule) {
        return sysCodeSequenceAssembler.toVO(sequence, nextCode(sequence, rule));
    }

    /**
     * 还原下一个编号，计数键与规则不匹配或渲染失败时为 {@code null}
     *
     * @param sequence 计数行
     * @param rule     当前使用的规则，不可用时为 {@code null}
     * @return {@link String} 下一个编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private String nextCode(SysCodeSequence sequence, SysCodeRule rule) {
        if (rule == null) {
            return null;
        }
        if (!rule.getResetCycle().isValidPeriod(sequence.getPeriodValue())
            || !new HashSet<>(rule.getSequenceDimensions()).equals(sequence.getDimensions().keySet())) {
            return null;
        }
        try {
            LocalDate date = rule.getResetCycle().referenceDate(sequence.getPeriodValue(),
                LocalDate.now(TimeZones.DEFAULT_ZONE));
            return rule.renderFromOutputs(date, sequence.getDimensions(),
                sequence.getCurrentValue() + rule.sequenceSegment().step());
        } catch (BizException ex) {
            return null;
        }
    }
}
