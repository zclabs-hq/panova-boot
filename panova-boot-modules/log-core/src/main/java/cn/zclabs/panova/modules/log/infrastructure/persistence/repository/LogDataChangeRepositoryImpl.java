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
import cn.zclabs.panova.modules.log.application.assembler.LogStorageQueryAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageRecordAssembler;
import cn.zclabs.panova.modules.log.application.dto.datachange.LogDataChangeQueryDTO;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChange;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChangeTableCount;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogDataChangeRepository;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 数据变更日志仓储：转存储入参再转领域对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@Repository
@RequiredArgsConstructor
public class LogDataChangeRepositoryImpl implements LogDataChangeRepository {

    private final ObjectProvider<LogStorage> logStorageProvider;

    private final LogStorageQueryAssembler logStorageQueryAssembler;
    private final LogStorageRecordAssembler logStorageRecordAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Override
    public RPage<LogDataChange> findPageDataChange(LogDataChangeQueryDTO query, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findPageDataChange(logStorageQueryAssembler.dataChange(query, scope))
            .map(logStorageRecordAssembler::toDataChange);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Override
    public Optional<LogDataChange> findDataChange(UUID id, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findDataChange(id, LogStorageQueryAssembler.tenantFilterOf(scope))
            .map(logStorageRecordAssembler::toDataChange);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Override
    public List<LogDataChange> findDataChangeByRow(String tableName, Long rowId, List<Instant> recordedAt, LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findDataChangeByRow(logStorageQueryAssembler.dataChangeRow(tableName, rowId, recordedAt, scope))
            .stream()
            .map(logStorageRecordAssembler::toDataChange)
            .toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Override
    public List<LogDataChange> findDataChangeByTraces(List<String> traceIds, String rowId, List<Instant> recordedAt,
                                                      LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .findDataChangeByTraces(logStorageQueryAssembler.dataChangeTraces(traceIds, rowId, recordedAt, scope))
            .stream()
            .map(logStorageRecordAssembler::toDataChange)
            .toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Override
    public List<LogDataChangeTableCount> countOtherRowsByTraces(List<String> traceIds, String rowId, List<Instant> recordedAt,
                                                                LogQueryScope scope) {
        return logStorageRecordAssembler.require(logStorageProvider)
            .countOtherRowsByTraces(logStorageQueryAssembler.dataChangeTraces(traceIds, rowId, recordedAt, scope))
            .stream()
            .map(logStorageRecordAssembler::toTableCount)
            .toList();
    }

}
