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

package cn.zclabs.panova.infrastructure.log.capture;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 接口名称与权限列表直接来自既有接口声明
 * @since 1.0.0 - 2026-05-04
 */
class ApiOperationMetadataTest {
    @Test
    void capturesNameAndAllPermissionCodes() throws Exception {
        var metadata = ApiOperationMetadata.read(Endpoints.class.getDeclaredMethod("approve"), Endpoints.class);
        assertEquals("审核订单", metadata.actionName());
        assertEquals(List.of("sls:order:approve", "sls:order:update"), metadata.permissionCodes());
    }

    @Test
    void missingDeclarationsRemainEmpty() throws Exception {
        var metadata = ApiOperationMetadata.read(Endpoints.class.getDeclaredMethod("health"), Endpoints.class);
        assertNull(metadata.actionName());
        assertTrue(metadata.permissionCodes().isEmpty());
        assertEquals(ApiLogMode.FULL, metadata.logMode());
    }

    @Test
    void methodLogModeOverridesControllerLogMode() throws Exception {
        var inherited = ApiOperationMetadata.read(QuietEndpoints.class.getDeclaredMethod("context"), QuietEndpoints.class);
        var overridden = ApiOperationMetadata.read(QuietEndpoints.class.getDeclaredMethod("heartbeat"), QuietEndpoints.class);
        assertEquals(ApiLogMode.NO_BODY, inherited.logMode());
        assertEquals(ApiLogMode.FAILURE_ONLY, overridden.logMode());
    }

    @Test
    void draftWithoutMetadataLogsInFull() {
        var metadata = ApiLogDraft.start(new MockHttpServletRequest(), null).getOperation();
        assertSame(ApiOperationMetadata.EMPTY, metadata);
        assertEquals(ApiLogMode.FULL, metadata.logMode());
    }

    private static class Endpoints {
        @SaCheckPermission({"sls:order:approve", "sls:order:update"})
        @Operation(summary = "审核订单")
        void approve() {
        }

        @SuppressWarnings("unused")
        void health() {
        }
    }

    @ApiLog(ApiLogMode.NO_BODY)
    private static class QuietEndpoints {
        @SuppressWarnings("unused")
        void context() {
        }

        @ApiLog(ApiLogMode.FAILURE_ONLY)
        void heartbeat() {
        }
    }
}
