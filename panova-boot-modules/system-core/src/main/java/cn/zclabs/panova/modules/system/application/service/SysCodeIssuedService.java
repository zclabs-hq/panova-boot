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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeIssuedQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeIssuedVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.repository.SysCodeIssuedRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.CodeSequenceKey;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Map;

/**
 * 在独立事务中递增流水并登记编号，同一工作区和规则内不重复
 * 业务回滚不退号，建议在业务事务开始前取号以减少连接占用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Service
public class SysCodeIssuedService {

    /**
     * 连续跳过已发编号的次数上限，超过后报错
     */
    public static final int MAX_CONSECUTIVE_SKIPS = 1000;

    /**
     * 确定查看哪个工作区的编号
     */
    private final SysCodeRuleService sysCodeRuleService;

    /**
     * 编码计数
     */
    private final SysCodeSequenceService sysCodeSequenceService;

    /**
     * 已发编号仓储
     */
    private final SysCodeIssuedRepository sysCodeIssuedRepository;

    /**
     * 每次开启新事务的事务模板
     */
    private final TransactionTemplate transaction;

    /**
     * 注入依赖并创建新事务模板
     *
     * @param sysCodeSequenceService  编码计数
     * @param sysCodeIssuedRepository 已发编号仓储
     * @param sysCodeRuleService      编码规则服务
     * @param transactionManager      事务管理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeIssuedService(SysCodeSequenceService sysCodeSequenceService,
                                SysCodeIssuedRepository sysCodeIssuedRepository,
                                SysCodeRuleService sysCodeRuleService,
                                PlatformTransactionManager transactionManager) {
        this.sysCodeSequenceService = sysCodeSequenceService;
        this.sysCodeIssuedRepository = sysCodeIssuedRepository;
        this.sysCodeRuleService = sysCodeRuleService;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 取一个编号，每次尝试的递增和登记在同一个短事务中提交，已发过的编号被跳过并重取
     *
     * @param tenantId 取号工作区的租户 ID，平台为 {@code null}
     * @param rule     实际使用的规则，带最大长度
     * @param date     生成编号当天的日期
     * @param values   变量取值，键为变量编码
     * @return {@link String} 登记成功的编号
     * @throws BizException 变量缺失、映射找不到、连续跳号超限、流水号用尽或编号超长时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public String issue(Long tenantId, SysCodeRule rule, LocalDate date, Map<String, String> values) {
        CodeSequenceKey key = new CodeSequenceKey(tenantId, rule.getRuleCode(), rule.periodValue(date),
            rule.dimensionOutputs(values));
        for (int skipped = 0; skipped <= MAX_CONSECUTIVE_SKIPS; skipped++) {
            String code = transaction.execute(_ -> issueOnce(key, rule, date, values));
            if (code != null) {
                return code;
            }
        }
        throw BizException.i18n("code.rule.skip.limit", rule.getRuleCode(), MAX_CONSECUTIVE_SKIPS);
    }

    /**
     * 分页查看一条规则发出的编号，最近发出的在前，用于确认编号已经用到哪里
     *
     * @param tenantId 租户 ID，平台工作区为 {@code null} 时查平台，租户工作区忽略
     * @param queryDTO 规则编码、分页和编号关键字
     * @return {@link RPage} 已发编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public RPage<SysCodeIssuedVO> page(Long tenantId, SysCodeIssuedQueryDTO queryDTO) {
        return sysCodeIssuedRepository.findPage(
            sysCodeRuleService.getWorkspaceTenantId(tenantId),
            StringUtils.trim(queryDTO.getRuleCode()),
            queryDTO);
    }

    /**
     * 一个短事务内的一次取号，递增、渲染并登记
     *
     * @param key    本次取号的计数键
     * @param rule   实际使用的规则
     * @param date   生成编号当天的日期
     * @param values 变量取值
     * @return {@link String} 登记成功的编号；该编号已发过时返回 {@code null}，由外层重取
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private String issueOnce(CodeSequenceKey key, SysCodeRule rule, LocalDate date, Map<String, String> values) {
        // 1. 递增一个步长，再按规则生成候选编号
        SysCodeRule.Segment sequence = rule.sequenceSegment();
        long value = sysCodeSequenceService.createOrAdvance(key, sequence.start(), sequence.step());
        String candidate = rule.render(date, values, value);

        // 2. 登记候选编号，唯一约束会跳过已经发出的编号
        return sysCodeIssuedRepository.saveIgnoreDuplicate(key.tenantId(), rule.getRuleCode(), candidate) ? candidate : null;
    }
}
