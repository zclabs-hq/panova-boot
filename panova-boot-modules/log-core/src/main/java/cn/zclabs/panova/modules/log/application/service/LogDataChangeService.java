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

package cn.zclabs.panova.modules.log.application.service;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.persistence.metadata.TableColumnCommentQuery;
import cn.zclabs.panova.modules.log.application.assembler.LogDataChangeAssembler;
import cn.zclabs.panova.modules.log.application.dto.datachange.LogDataChangeQueryDTO;
import cn.zclabs.panova.modules.log.application.guard.LogFieldChangeSanitizer;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.controller.vo.datachange.LogDataChangeVO;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChange;
import cn.zclabs.panova.modules.log.domain.model.LogFieldChange;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.policy.LogContextPolicy;
import cn.zclabs.panova.modules.log.domain.repository.LogDataChangeRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 数据变更日志读用例
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@Service
@RequiredArgsConstructor
public class LogDataChangeService {

    private final LogDataChangeRepository logDataChangeRepository;

    private final LogQueryGuard logQueryGuard;

    private final LogDataChangeAssembler logDataChangeAssembler;

    private final TableColumnCommentQuery tableColumnCommentQuery;
    private final LogFieldChangeSanitizer logFieldChangeSanitizer;

    /**
     * 分页查询数据变更，租户工作区不返回 context 中的平台排查字段，并剔除当前用户无权查看的隐藏字段
     *
     * @param query 查询条件
     * @return {@link RPage} 列表页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    public RPage<LogDataChangeVO> page(LogDataChangeQueryDTO query) {
        query.applyDefaultRange();
        LogQueryScope scope = logQueryGuard.currentScope();
        Map<String, LogFieldChangeSanitizer.SanitizeRule> ruleCache = new HashMap<>();
        return logDataChangeRepository.findPageDataChange(query, scope)
            .map(entity -> toVO(entity, scope, ruleCache));
    }

    /**
     * 数据变更详情，租户工作区不返回 context 中的平台排查字段，并剔除当前用户无权查看的隐藏字段
     *
     * @param id 主键
     * @return {@link LogDataChangeVO} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    public LogDataChangeVO getDetail(UUID id) {
        LogQueryScope scope = logQueryGuard.currentScope();
        return logDataChangeRepository.findDataChange(id, scope)
            .map(entity -> toVO(entity, scope, new HashMap<>()))
            .orElseThrow(() -> BizException.i18n("log.query.not-found"));
    }

    /**
     * 将日志转为响应对象，剔除隐藏列后为字段变更补充列名说明，并按查询范围移除 context 中的平台排查字段
     *
     * @param entity    领域对象
     * @param scope     当前查询范围
     * @param ruleCache 单次查询内按表名复用的裁剪规则缓存
     * @return {@link LogDataChangeVO} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    private LogDataChangeVO toVO(LogDataChange entity, LogQueryScope scope,
                                 Map<String, LogFieldChangeSanitizer.SanitizeRule> ruleCache) {
        LogDataChangeVO vo = logDataChangeAssembler.toVO(entity);
        LogFieldChangeSanitizer.SanitizeRule rule = ruleCache.computeIfAbsent(
            entity.tableName(), logFieldChangeSanitizer::sanitizeRule);
        List<LogFieldChange> visibleChanges = logFieldChangeSanitizer.sanitizeFieldChanges(
            LogFieldChange.parseAll(entity.changes()), rule);
        String[] changedFields = vo.getChangedFields();
        if (!ObjectUtils.isEmpty(changedFields) && !rule.hasNoRestrictions()) {
            boolean extVisible = LogFieldChangeSanitizer.containsExtFieldsChange(visibleChanges);
            vo.setChangedFields(logFieldChangeSanitizer.sanitizeColumnNames(
                Arrays.asList(changedFields), rule, extVisible).toArray(String[]::new));
        }
        vo.setChanges(toFieldVOs(entity.tableName(), visibleChanges));
        vo.setContext(LogContextPolicy.visibleContext(vo.getContext(), scope));
        return vo;
    }

    /**
     * 为裁剪后的字段变更列表补充列名说明
     *
     * @param tableName      物理表名
     * @param visibleChanges 已按查看人权限裁剪的字段变更列表
     * @return {@link List} 可见的字段变更列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    private List<LogDataChangeVO.Field> toFieldVOs(String tableName, List<LogFieldChange> visibleChanges) {
        return visibleChanges.stream()
            .map(change -> logDataChangeAssembler.toFieldVO(
                change, tableColumnCommentQuery.labelOf(tableName, change.field())))
            .toList();
    }
}
