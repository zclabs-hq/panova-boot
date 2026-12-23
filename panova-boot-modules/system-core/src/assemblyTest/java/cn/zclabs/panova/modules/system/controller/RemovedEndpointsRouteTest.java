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

package cn.zclabs.panova.modules.system.controller;

import cn.zclabs.panova.modules.system.application.service.SysCustomFieldDefService;
import cn.zclabs.panova.modules.system.application.service.SysRoleFieldRuleService;
import cn.zclabs.panova.modules.system.application.service.SysTableInitService;
import cn.zclabs.panova.modules.system.controller.vo.table.SysTableFieldPermissionsVO;
import cn.zclabs.panova.modules.system.controller.vo.table.SysTableInitVO;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 校验统一表格初始化路由可用且三个已下线旧接口返回 404
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
class RemovedEndpointsRouteTest {

    @Test
    void deletedEndpointsReturnNotFoundAndUnifiedEndpointMatches() throws Exception {
        SysTableInitService tableInitService = mock(SysTableInitService.class);
        SysRoleFieldRuleService roleFieldRuleService = mock(SysRoleFieldRuleService.class);
        SysCustomFieldDefService customFieldDefService = mock(SysCustomFieldDefService.class);
        when(tableInitService.initialize(any())).thenReturn(SysTableInitVO.builder()
            .fieldPermissions(SysTableFieldPermissionsVO.empty())
            .customFields(List.of())
            .createRestricted(false)
            .importRestricted(false)
            .build());

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
            new SysTableController(tableInitService),
            new SysRoleFieldRuleController(roleFieldRuleService),
            new SysCustomFieldDefController(customFieldDefService)).build();

        mockMvc.perform(post("/sys/table-filter/initialize")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tableKey\":\"workspace.sales.order\"}"))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/sys/role-field-rule/effective"))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/sys/custom-field-def/enabled"))
            .andExpect(status().isNotFound());

        verifyNoInteractions(roleFieldRuleService, customFieldDefService);

        mockMvc.perform(post("/sys/table/initialize")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tableKey\":\"workspace.sales.order\"}"))
            .andExpect(status().isOk());
        verify(tableInitService).initialize(any());
    }
}
