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

package cn.zclabs.panova.modules.log.controller;

import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogOperationRepository;
import cn.zclabs.panova.modules.log.application.assembler.LogDataChangeAssemblerImpl;
import cn.zclabs.panova.modules.log.application.service.LogApiService;
import cn.zclabs.panova.modules.log.application.service.LogDataChangeService;
import cn.zclabs.panova.modules.log.application.service.LogExceptionService;
import cn.zclabs.panova.modules.log.application.service.LogOperationService;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChange;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 验证日志查询的 POST 正文绑定及必填参数校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogPostContractTest {

    /**
     * 各详情端点从 JSON 正文读取主键，敏感内容保持独立入口
     *
     * @throws Exception MVC 请求失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void detailsReadIdsFromPostBodies() throws Exception {
        LogOperationService operation = mock(LogOperationService.class);
        LogDataChangeService changes = mock(LogDataChangeService.class);
        LogApiService api = mock(LogApiService.class);
        LogExceptionService exception = mock(LogExceptionService.class);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new LogOperationController(operation),
            new LogDataChangeController(changes), new LogApiController(api),
            new LogExceptionController(exception)).build();
        UUID id = UuidUtils.generateV7();
        String body = "{\"id\":\"%s\"}".formatted(id);

        for (String path : new String[]{"/log/operation/detail", "/log/data-change/detail", "/log/api/detail",
            "/log/api/body", "/log/exception/detail", "/log/exception/stack"}) {
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
            mvc.perform(get(path)).andExpect(status().isMethodNotAllowed());
        }
        verify(operation).getDetail(id);
        verify(changes).getDetail(id);
        verify(api).getDetail(id, false);
        verify(api).getDetail(id, true);
        verify(exception).getDetail(id, false);
        verify(exception).getDetail(id, true);
    }

    /**
     * 空主键、格式错误或非 UUIDv7 在进入服务之前被拒绝
     *
     * @throws Exception MVC 请求失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void invalidIdNeverReachesService() throws Exception {
        LogOperationService service = mock(LogOperationService.class);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new LogOperationController(service)).build();
        for (String body : new String[]{"{}", "{\"id\":\"invalid\"}",
            "{\"id\":\"550e8400-e29b-41d4-a716-446655440000\"}"}) {
            mvc.perform(post("/log/operation/detail").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    /**
     * 记录主键以字符串返回，列表、详情与履历查询使用同一标识
     *
     * @throws Exception MVC 请求失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void dataChangeResponseExposesRecordIdWithoutNumericPrecisionLoss() throws Exception {
        UUID id = UuidUtils.generateV7();
        Instant now = Instant.now();
        LogDataChange entity = new LogDataChange(id, now, now, "trace-visible", 1L, 2L, "张三", "WEB", null, null, "sls_order", "1888888888888888888", "UPDATE", new String[]{"status"}, "[]", "{}");
        LogDataChangeService service = mock(LogDataChangeService.class);
        when(service.getDetail(id)).thenReturn(new LogDataChangeAssemblerImpl().toVO(entity));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new LogDataChangeController(service)).build();

        mvc.perform(post("/log/data-change/detail").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"%s\"}".formatted(id)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.rowId").value("1888888888888888888"))
            .andExpect(jsonPath("$.data.tableName").value("sls_order"))
            .andExpect(jsonPath("$.data.traceId").value("trace-visible"))
            .andExpect(jsonPath("$.data.id").value(id.toString()));
    }

    @Test
    void validV7MissingRecordKeepsBusinessNotFoundBehavior() {
        UUID id = UuidUtils.generateV7();
        LogOperationRepository repository = mock(LogOperationRepository.class);
        LogQueryGuard guard = mock(LogQueryGuard.class);
        LogQueryScope scope = LogQueryScope.tenant(10L);
        when(guard.currentScope()).thenReturn(scope);
        when(repository.findOperationDetailVO(id, scope)).thenReturn(Optional.empty());
        LogOperationService service = new LogOperationService(repository, guard);
        BizException error = assertThrows(BizException.class, () -> service.getDetail(id));
        assertEquals("log.query.not-found", error.getMessageKey());
        verify(repository).findOperationDetailVO(id, scope);
    }

}
