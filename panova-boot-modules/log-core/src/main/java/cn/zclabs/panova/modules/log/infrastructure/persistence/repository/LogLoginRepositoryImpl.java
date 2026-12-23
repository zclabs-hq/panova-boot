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

package cn.zclabs.panova.modules.log.infrastructure.persistence.repository;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.modules.log.application.assembler.LogLoginAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageQueryAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageRecordAssembler;
import cn.zclabs.panova.modules.log.application.dto.login.LogLoginQueryDTO;
import cn.zclabs.panova.modules.log.controller.vo.login.LogLoginVO;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogLoginRepository;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

/**
 * 登录日志仓储：转存储入参，存储记录直接转 VO
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Repository
@RequiredArgsConstructor
public class LogLoginRepositoryImpl implements LogLoginRepository {

    private final ObjectProvider<LogStorage> logStorageProvider;

    private final LogLoginAssembler logLoginAssembler;
    private final LogStorageQueryAssembler logStorageQueryAssembler;
    private final LogStorageRecordAssembler logStorageRecordAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    public RPage<LogLoginVO> findPageLoginVO(LogLoginQueryDTO query, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findPageLogin(logStorageQueryAssembler.login(query, scope))
            .map(logLoginAssembler::toVO);
    }
}
