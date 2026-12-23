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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageQueryAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageQueryAssemblerImpl;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageRecordAssembler;
import cn.zclabs.panova.modules.log.application.assembler.LogStorageRecordAssemblerImpl;
import cn.zclabs.panova.modules.log.application.dto.api.LogApiQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.datachange.LogDataChangeQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionGroupQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.login.LogLoginQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.operation.LogOperationQueryDTO;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 五个仓储在未启用存储插件时抛业务不可用，而不是空指针等技术异常
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogRepositoryUnavailableTest {

    /**
     * 没有注册日志存储的来源，模拟未启用存储插件
     */
    private final ObjectProvider<LogStorage> noStorage =
        new StaticListableBeanFactory().getBeanProvider(LogStorage.class);

    /**
     * 生成实现，测试只走 {@link LogStorageRecordAssembler#require} 的默认方法
     */
    private final LogStorageRecordAssembler assembler = new LogStorageRecordAssemblerImpl();

    /**
     * 存储查询转换的生成实现
     */
    private final LogStorageQueryAssembler queryAssembler = new LogStorageQueryAssemblerImpl();

    @Test
    void operationReadsThrowBusinessUnavailable() {
        LogOperationRepositoryImpl repository =
            new LogOperationRepositoryImpl(noStorage, null, queryAssembler, assembler);
        assertBusinessUnavailable(() -> repository.findPageOperation(new LogOperationQueryDTO(),
            LogQueryScope.platform()));
        assertBusinessUnavailable(() -> repository.findOperation(UUID.randomUUID(), LogQueryScope.platform()));
    }

    @Test
    void dataChangeReadsThrowBusinessUnavailable() {
        LogDataChangeRepositoryImpl repository = new LogDataChangeRepositoryImpl(noStorage, queryAssembler, assembler);
        Instant now = Instant.parse("2026-09-16T00:00:00Z");
        assertBusinessUnavailable(() -> repository.findPageDataChange(new LogDataChangeQueryDTO(),
            LogQueryScope.tenant(1L)));
        assertBusinessUnavailable(() -> repository.findDataChange(UUID.randomUUID(), LogQueryScope.tenant(1L)));
        assertBusinessUnavailable(() -> repository.findDataChangeByRow("sys_user", 1L,
            List.of(now.minusSeconds(60), now), LogQueryScope.tenant(1L)));
    }

    @Test
    void apiReadsThrowBusinessUnavailable() {
        LogApiRepositoryImpl repository = new LogApiRepositoryImpl(noStorage, null, queryAssembler, assembler);
        assertBusinessUnavailable(() -> repository.findPageApi(new LogApiQueryDTO(), LogQueryScope.platform()));
        assertBusinessUnavailable(() -> repository.findApi(UUID.randomUUID(), LogQueryScope.platform()));
    }

    @Test
    void exceptionReadsThrowBusinessUnavailable() {
        LogExceptionRepositoryImpl repository =
            new LogExceptionRepositoryImpl(noStorage, null, queryAssembler, assembler);
        assertBusinessUnavailable(() -> repository.findPageExceptionVO(new LogExceptionQueryDTO(),
            LogQueryScope.platform()));
        assertBusinessUnavailable(() -> repository.findExceptionDetailVO(UUID.randomUUID(), LogQueryScope.platform()));
        assertBusinessUnavailable(() -> repository.findPageExceptionGroupVO(new LogExceptionGroupQueryDTO(),
            LogQueryScope.platform()));
    }

    @Test
    void loginReadsThrowBusinessUnavailable() {
        LogLoginRepositoryImpl repository = new LogLoginRepositoryImpl(noStorage, null, queryAssembler, assembler);
        assertBusinessUnavailable(() -> repository.findPageLoginVO(new LogLoginQueryDTO(), LogQueryScope.platform()));
    }

    /**
     * 必须是 {@link BizException} 且 key 为 log.storage.unavailable
     *
     * @param action 读操作
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static void assertBusinessUnavailable(Runnable action) {
        BizException exception = assertThrows(BizException.class, action::run);
        assertEquals("log.storage.unavailable", exception.getMessageKey());
        assertInstanceOf(BizException.class, exception);
    }
}
