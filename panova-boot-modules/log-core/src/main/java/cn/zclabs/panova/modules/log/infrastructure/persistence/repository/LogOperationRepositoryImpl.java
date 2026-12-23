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
import cn.zclabs.panova.modules.log.application.assembler.LogOperationAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageQueryAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageRecordAssembler;
import cn.zclabs.panova.modules.log.application.dto.history.LogOperationHistoryQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.operation.LogOperationQueryDTO;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationVO;
import cn.zclabs.panova.modules.log.domain.entity.LogOperation;
import cn.zclabs.panova.modules.log.domain.entity.LogOperationTimelineEntry;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogOperationRepository;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 操作日志仓储：转存储入参再转领域对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Repository
@RequiredArgsConstructor
public class LogOperationRepositoryImpl implements LogOperationRepository {

    private final ObjectProvider<LogStorage> logStorageProvider;

    private final LogOperationAssembler logOperationAssembler;
    private final LogStorageQueryAssembler logStorageQueryAssembler;
    private final LogStorageRecordAssembler logStorageRecordAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Override
    public RPage<LogOperation> findPageOperation(LogOperationQueryDTO query, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findPageOperation(logStorageQueryAssembler.operation(query, scope))
            .map(logStorageRecordAssembler::toOperation);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Override
    public Optional<LogOperation> findOperation(UUID id, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findOperation(id, LogStorageQueryAssembler.tenantFilterOf(scope))
            .map(logStorageRecordAssembler::toOperation);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Override
    public RPage<LogOperationVO> findPageOperationVO(LogOperationQueryDTO query, LogQueryScope scope) {
        return findPageOperation(query, scope).map(logOperationAssembler::toVO);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Override
    public Optional<LogOperationDetailVO> findOperationDetailVO(UUID id, LogQueryScope scope) {
        return findOperation(id, scope).map(logOperationAssembler::toDetailVO);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Override
    public RPage<LogOperationTimelineEntry> findPageBizTimeline(LogOperationHistoryQueryDTO query, List<Instant> recordedAt,
                                                                LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findPageBizTimeline(logStorageQueryAssembler.timeline(query, recordedAt, scope))
            .map(logStorageRecordAssembler::toTimelineEntry);
    }

}
