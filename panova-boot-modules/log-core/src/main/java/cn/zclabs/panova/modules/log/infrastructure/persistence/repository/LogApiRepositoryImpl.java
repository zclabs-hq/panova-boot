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
import cn.zclabs.panova.modules.log.application.assembler.LogApiAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageQueryAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageRecordAssembler;
import cn.zclabs.panova.modules.log.application.dto.api.LogApiQueryDTO;
import cn.zclabs.panova.modules.log.controller.vo.api.LogApiDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.api.LogApiVO;
import cn.zclabs.panova.modules.log.domain.entity.LogApi;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogApiRepository;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 接口日志仓储：转存储入参再转领域对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Repository
@RequiredArgsConstructor
public class LogApiRepositoryImpl implements LogApiRepository {

    private final ObjectProvider<LogStorage> logStorageProvider;

    private final LogApiAssembler logApiAssembler;
    private final LogStorageQueryAssembler logStorageQueryAssembler;
    private final LogStorageRecordAssembler logStorageRecordAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Override
    public RPage<LogApi> findPageApi(LogApiQueryDTO query, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findPageApi(logStorageQueryAssembler.api(query, scope))
            .map(logStorageRecordAssembler::toApi);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Override
    public Optional<LogApi> findApi(UUID id, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findApi(id, LogStorageQueryAssembler.tenantFilterOf(scope))
            .map(logStorageRecordAssembler::toApi);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Override
    public Optional<LogApi> findApi(UUID id, List<Instant> recordedAt, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findApi(id, recordedAt, LogStorageQueryAssembler.tenantFilterOf(scope))
            .map(logStorageRecordAssembler::toApi);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Override
    public RPage<LogApiVO> findPageApiVO(LogApiQueryDTO query, LogQueryScope scope) {
        return findPageApi(query, scope).map(logApiAssembler::toVO);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Override
    public Optional<LogApiDetailVO> findApiDetailVO(UUID id, LogQueryScope scope) {
        return findApi(id, scope).map(logApiAssembler::toDetailVO);
    }

}
