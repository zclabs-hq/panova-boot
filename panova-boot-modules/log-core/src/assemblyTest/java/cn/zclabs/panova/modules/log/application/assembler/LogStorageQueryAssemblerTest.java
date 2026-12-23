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

package cn.zclabs.panova.modules.log.application.assembler;

import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.login.LogLoginQueryDTO;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogExceptionStorageQueryDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogLoginStorageQueryDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogTenantFilterDTO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * 平台/租户分支在转换器完成，平台不限租户、租户固定为当前租户，分页沿用业务 PageQuery
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogStorageQueryAssemblerTest {

    /**
     * 存储查询转换的生成实现
     */
    private final LogStorageQueryAssembler assembler = new LogStorageQueryAssemblerImpl();

    @Test
    void platformSeesAllTenantsAndOmitsVisibility() {
        LogTenantFilterDTO filter = LogStorageQueryAssembler.tenantFilterOf(LogQueryScope.platform());
        assertNull(filter.tenantId());
        assertEquals(false, filter.tenantWorkspace());
    }

    @Test
    void tenantFixesVisibilityAndCurrentTenant() {
        LogTenantFilterDTO filter = LogStorageQueryAssembler.tenantFilterOf(LogQueryScope.tenant(88L));
        assertEquals(88L, filter.tenantId());
        assertEquals(true, filter.tenantWorkspace());
    }

    @Test
    void exceptionQueryKeepsPageQueryAndOmitsOrderingFlag() {
        LogExceptionQueryDTO query = new LogExceptionQueryDTO();
        query.setPageNo(2);
        query.setPageSize(15);
        query.setExceptionType("BUSINESS");
        LogExceptionStorageQueryDTO storage = assembler.exception(query, LogQueryScope.platform());
        assertSame(query, storage.page());
        assertEquals(2L, storage.page().normalizedPageNo());
        assertEquals(15L, storage.page().normalizedPageSize());
        assertEquals("BUSINESS", storage.exceptionType());
    }

    @Test
    void loginQueryWithoutFiltersKeepsPlatformScope() {
        assertNull(assembler.login(null, null));

        LogLoginStorageQueryDTO storage = assembler.login(null, LogQueryScope.platform());

        assertNull(storage.page());
        assertNull(storage.account());
        assertNull(storage.result());
        assertNull(storage.action());
        assertFalse(storage.exactAccount());
        assertFalse(storage.common().tenantFilter().tenantWorkspace());
        assertNull(storage.common().tenantFilter().tenantId());
    }

    @Test
    void loginQueryDefaultsExactAccountToFalse() {
        LogLoginQueryDTO query = new LogLoginQueryDTO();
        query.setAccount("adm");
        query.setResult("SUCCESS");
        query.setAction("REFRESH");

        LogLoginStorageQueryDTO storage = assembler.login(query, LogQueryScope.tenant(88L));

        assertSame(query, storage.page());
        assertEquals("adm", storage.account());
        assertEquals("SUCCESS", storage.result());
        assertEquals("REFRESH", storage.action());
        assertFalse(storage.exactAccount());
        assertEquals(88L, storage.common().tenantFilter().tenantId());
    }
}
