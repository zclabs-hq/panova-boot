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
import cn.zclabs.panova.modules.log.application.dto.operation.LogOperationQueryDTO;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationVO;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.policy.LogContextPolicy;
import cn.zclabs.panova.modules.log.domain.repository.LogOperationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * 操作日志读用例
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Service
@RequiredArgsConstructor
public class LogOperationService {

    private final LogOperationRepository logOperationRepository;

    private final LogQueryGuard logQueryGuard;

    /**
     * 分页查询操作日志
     *
     * @param query 查询条件
     * @return {@link RPage} 列表页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public RPage<LogOperationVO> page(LogOperationQueryDTO query) {
        query.applyDefaultRange();
        return logOperationRepository.findPageOperationVO(query, logQueryGuard.currentScope());
    }

    /**
     * 操作日志详情，租户工作区不返回 context 中的平台排查字段
     *
     * @param id 主键
     * @return {@link LogOperationDetailVO} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public LogOperationDetailVO getDetail(UUID id) {
        LogQueryScope scope = logQueryGuard.currentScope();
        LogOperationDetailVO vo = logOperationRepository.findOperationDetailVO(id, scope)
            .orElseThrow(() -> BizException.i18n("log.query.not-found"));
        vo.setContext(LogContextPolicy.visibleContext(vo.getContext(), scope));
        return vo;
    }
}
