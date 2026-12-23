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
import cn.zclabs.panova.modules.log.application.dto.api.LogApiQueryDTO;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.controller.vo.api.LogApiDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.api.LogApiVO;
import cn.zclabs.panova.modules.log.domain.repository.LogApiRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * 接口日志读用例，仅平台后台
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Service
@RequiredArgsConstructor
public class LogApiService {

    private final LogApiRepository logApiRepository;

    private final LogQueryGuard logQueryGuard;

    /**
     * 分页查询接口日志
     *
     * @param query 查询条件
     * @return {@link RPage} 列表页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public RPage<LogApiVO> page(LogApiQueryDTO query) {
        logQueryGuard.assertPlatform();
        query.applyDefaultRange();
        return logApiRepository.findPageApiVO(query, logQueryGuard.currentScope());
    }

    /**
     * 接口日志详情
     *
     * @param id          主键
     * @param includeBody 是否返回请求/响应正文
     * @return {@link LogApiDetailVO} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public LogApiDetailVO getDetail(UUID id, boolean includeBody) {
        logQueryGuard.assertPlatform();
        LogApiDetailVO vo = logApiRepository.findApiDetailVO(id, logQueryGuard.currentScope())
            .orElseThrow(() -> BizException.i18n("log.query.not-found"));
        if (!includeBody) {
            vo.setRequestBody(null);
            vo.setResponseBody(null);
        }
        return vo;
    }
}
