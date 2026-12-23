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
import cn.zclabs.panova.modules.log.application.dto.login.LogLoginQueryDTO;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.controller.vo.login.LogLoginVO;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.policy.LogContextPolicy;
import cn.zclabs.panova.modules.log.domain.repository.LogLoginRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 登录日志读用例
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Service
@RequiredArgsConstructor
public class LogLoginService {

    private final LogLoginRepository logLoginRepository;

    private final LogQueryGuard logQueryGuard;

    /**
     * 分页查询登录日志，租户工作区不返回代入会话 ID 和 context 中的平台排查字段
     *
     * @param query 查询条件
     * @return {@link RPage} 列表页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public RPage<LogLoginVO> page(LogLoginQueryDTO query) {
        query.applyDefaultRange();
        LogQueryScope scope = logQueryGuard.currentScope();
        return logLoginRepository.findPageLoginVO(query, scope).map(vo -> visibleTo(vo, scope));
    }

    /**
     * 按查询范围移除平台排查字段，平台后台原样返回
     *
     * @param vo    登录日志
     * @param scope 当前查询范围
     * @return {@link LogLoginVO} 同一对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static LogLoginVO visibleTo(LogLoginVO vo, LogQueryScope scope) {
        if (!scope.platformWorkspace()) {
            vo.setImpersonationSessionId(null);
        }
        vo.setContext(LogContextPolicy.visibleContext(vo.getContext(), scope));
        return vo;
    }
}
