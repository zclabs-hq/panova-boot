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
import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionGroupQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionQueryDTO;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionGroupVO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionVO;
import cn.zclabs.panova.modules.log.domain.repository.LogExceptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * 异常日志读用例，仅平台后台
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@Service
@RequiredArgsConstructor
public class LogExceptionService {

    private final LogExceptionRepository logExceptionRepository;

    private final LogQueryGuard logQueryGuard;

    /**
     * 分页查询异常日志
     *
     * @param query 查询条件
     * @return {@link RPage} 列表页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    public RPage<LogExceptionVO> page(LogExceptionQueryDTO query) {
        logQueryGuard.assertPlatform();
        query.applyDefaultRange();
        return logExceptionRepository.findPageExceptionVO(query, logQueryGuard.currentScope());
    }

    /**
     * 异常日志详情
     *
     * @param id           主键
     * @param includeStack 是否返回堆栈
     * @return {@link LogExceptionDetailVO} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    public LogExceptionDetailVO getDetail(UUID id, boolean includeStack) {
        logQueryGuard.assertPlatform();
        LogExceptionDetailVO vo = logExceptionRepository.findExceptionDetailVO(id, logQueryGuard.currentScope())
            .orElseThrow(() -> BizException.i18n("log.query.not-found"));
        if (!includeStack) {
            vo.setStackTrace(null);
        }
        return vo;
    }

    /**
     * 按 fingerprint 聚合分页
     *
     * @param query 查询条件
     * @return {@link RPage} 聚合页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    public RPage<LogExceptionGroupVO> pageGroup(LogExceptionGroupQueryDTO query) {
        logQueryGuard.assertPlatform();
        query.applyDefaultRange();
        return logExceptionRepository.findPageExceptionGroupVO(query, logQueryGuard.currentScope());
    }
}
