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

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportSubmitCommandDTO;
import cn.zclabs.panova.modules.system.application.service.SysImportApiService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link SysImportController} 单元测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@DisplayName("统一导入控制器测试")
class SysImportControllerTest {

    /**
     * 模拟统一导入服务
     */
    private SysImportApiService sysImportApiService;

    /**
     * MockMvc 客户端
     */
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        sysImportApiService = mock(SysImportApiService.class);
        SysImportController controller = new SysImportController(sysImportApiService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("POST /sys/import 接收 JSON 参数 command 和多个文件，并交给服务层处理")
    @SuppressWarnings("unchecked")
    void shouldBindMultipartCommandAndFiles() throws Exception {
        when(sysImportApiService.submitMultipart(any(), anyList())).thenReturn(987654321L);

        ImportSubmitCommandDTO command = ImportSubmitCommandDTO.builder()
            .templateId(55L)
            .businessId(66L)
            .remark("批量导入")
            .extra(Map.of("channel", "web"))
            .build();
        MockMultipartFile commandPart = new MockMultipartFile(
            "command",
            "",
            MediaType.APPLICATION_JSON_VALUE,
            JsonUtils.toJson(command).getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile fileOne = new MockMultipartFile(
            "files",
            "orders-1.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            new byte[]{1, 2, 3}
        );
        MockMultipartFile fileTwo = new MockMultipartFile(
            "files",
            "orders-2.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            new byte[]{4, 5, 6}
        );

        mockMvc.perform(multipart("/sys/import")
                .file(commandPart)
                .file(fileOne)
                .file(fileTwo)
                .contentType(MediaType.MULTIPART_FORM_DATA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(ResultCode.SUCCESS.getCode()))
            .andExpect(jsonPath("$.data").value(987654321L));

        ArgumentCaptor<ImportSubmitCommandDTO> commandCaptor = ArgumentCaptor.forClass(ImportSubmitCommandDTO.class);
        ArgumentCaptor<List<MultipartFile>> filesCaptor = ArgumentCaptor.forClass(List.class);
        verify(sysImportApiService).submitMultipart(commandCaptor.capture(), filesCaptor.capture());
        assertThat(commandCaptor.getValue().templateId()).isEqualTo(55L);
        assertThat(commandCaptor.getValue().businessId()).isEqualTo(66L);
        assertThat(commandCaptor.getValue().remark()).isEqualTo("批量导入");
        assertThat(commandCaptor.getValue().extra()).containsEntry("channel", "web");
        assertThat(filesCaptor.getValue()).hasSize(2);
    }

    @Test
    @DisplayName("接口方法声明了登录校验与 multipart/form-data 媒体类型")
    void shouldDeclareLoginCheckAndMultipartMapping() throws NoSuchMethodException {
        Method method = SysImportController.class.getMethod(
            "submit",
            ImportSubmitCommandDTO.class,
            List.class
        );
        assertThat(method.isAnnotationPresent(SaCheckLogin.class)).isTrue();
        PostMapping mapping = method.getAnnotation(PostMapping.class);
        assertThat(mapping).isNotNull();
        assertThat(mapping.consumes()).containsExactly(MediaType.MULTIPART_FORM_DATA_VALUE);
    }
}
