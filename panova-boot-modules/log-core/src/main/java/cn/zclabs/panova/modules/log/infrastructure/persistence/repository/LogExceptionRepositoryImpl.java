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
import cn.zclabs.panova.modules.log.application.assembler.LogExceptionAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageQueryAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageRecordAssembler;
import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionGroupQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionQueryDTO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionGroupVO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionVO;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogExceptionRepository;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * 异常日志仓储：转存储入参，存储记录直接转 VO
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@Repository
@RequiredArgsConstructor
public class LogExceptionRepositoryImpl implements LogExceptionRepository {

    private final ObjectProvider<LogStorage> logStorageProvider;

    private final LogExceptionAssembler logExceptionAssembler;
    private final LogStorageQueryAssembler logStorageQueryAssembler;
    private final LogStorageRecordAssembler logStorageRecordAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Override
    public RPage<LogExceptionVO> findPageExceptionVO(LogExceptionQueryDTO query, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findPageException(logStorageQueryAssembler.exception(query, scope))
            .map(logExceptionAssembler::toVO);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Override
    public Optional<LogExceptionDetailVO> findExceptionDetailVO(UUID id, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findException(id, LogStorageQueryAssembler.tenantFilterOf(scope))
            .map(logExceptionAssembler::toDetailVO);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Override
    public RPage<LogExceptionGroupVO> findPageExceptionGroupVO(LogExceptionGroupQueryDTO query, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findPageExceptionGroup(logStorageQueryAssembler.exception(query, scope))
            .map(logExceptionAssembler::toGroupVO);
    }
}
