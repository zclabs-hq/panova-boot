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

package cn.zclabs.panova.common.enums;

import cn.zclabs.panova.common.context.UserContext;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 工作区合并后保留存储格式，并拒绝把资源范围 ALL 用作运行身份
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
class WorkspaceTypeTest {

    @Test
    void preservesStorageValuesAndResourceCoverage() {
        assertEquals(1, WorkspaceType.PLATFORM.getCode());
        assertEquals(2, WorkspaceType.TENANT.getCode());
        assertEquals(3, WorkspaceType.ALL.getCode());
        assertTrue(WorkspaceType.ALL.covers(WorkspaceType.PLATFORM));
        assertTrue(WorkspaceType.ALL.covers(WorkspaceType.TENANT));
        assertFalse(WorkspaceType.PLATFORM.covers(WorkspaceType.TENANT));
        assertFalse(WorkspaceType.TENANT.covers(WorkspaceType.PLATFORM));
        assertFalse(WorkspaceType.ALL.covers(WorkspaceType.ALL));
        assertFalse(WorkspaceType.ALL.covers(null));
    }

    @Test
    void rejectsAllInRuntimeContexts() {
        assertThrows(IllegalArgumentException.class, () ->
            new UserContext.Session(WorkspaceType.ALL, null, null, null, null, null, null));
    }

    @Test
    void keepsNullWorkspaceFallbackForExistingContexts() {
        assertTrue(new UserContext.Session(null, null, null, null, null, null, null).isPlatform());
    }

    @Test
    void readsExistingSessionJsonAndWritesSameEnumNames() {
        JsonMapper mapper = JsonMapper.builder().build();
        String existingJson = """
            {"contextType":"TENANT","tenantId":7,"tenantUserId":8,
             "currentOrgId":null,"currentDeptId":null,"currentPositionId":null}
            """;
        UserContext.Session session = mapper.readValue(existingJson, UserContext.Session.class);
        assertEquals(WorkspaceType.TENANT, session.contextType());
        assertEquals(7L, session.tenantId());
        assertNull(session.deviceType());
        assertTrue(mapper.writeValueAsString(session).contains("\"contextType\":\"TENANT\""));
        assertTrue(mapper.writeValueAsString(UserContext.Session.platform()).contains("\"contextType\":\"PLATFORM\""));
        RuntimeException invalidWorkspace = assertThrows(RuntimeException.class, () ->
            mapper.readValue(existingJson.replace("TENANT", "ALL"), UserContext.Session.class));
        assertInstanceOf(IllegalArgumentException.class, invalidWorkspace.getCause());
    }
}
