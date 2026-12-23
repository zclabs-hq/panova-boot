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

package cn.zclabs.panova.modules.system.infrastructure.task;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.task.TaskCancelledException;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskOutcomeDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileOwnerDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTaskResultDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileZipDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileZipPayloadDTO;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.constants.SystemTaskTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 单据文件打包处理器测试：提交时检查权限和同时进行的上限并按请求顺序记下文件，执行时只在有文件写入时保存结果，
 * 期间切换到发起时的语言
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
class SysFileZipTaskHandlerTest {

    /** 文件服务替身 */
    private final SysFileService files = mock(SysFileService.class);

    /** 任务仓储替身 */
    private final SysTaskRepository tasks = mock(SysTaskRepository.class);

    /** 进度替身 */
    private final TaskProgress progress = mock(TaskProgress.class);

    /** 被测处理器 */
    private final SysFileZipTaskHandler handler = new SysFileZipTaskHandler(files, new SysFileAssemblerImpl(), tasks);

    /** 销售订单 7 */
    private final SysFileOwnerDTO owner = new SysFileOwnerDTO("sales", "order", 7L);

    /** 打包销售订单 7 的两个文件 */
    private final TaskSubmitCommandDTO request = TaskSubmitCommandDTO.builder().type(SystemTaskTypes.FILE_ZIP)
        .businessModule("sales").businessType("order").businessId(7L)
        .payload(new SysFileZipDTO("sales", "order", 7L, List.of(2L, 1L)))
        .build();

    @BeforeEach
    void setUp() {
        var messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        new I18nUtils(messages);
        LocaleContextHolder.setLocale(Locale.US);
        WorkspaceTestSupport.bindUser(UserContext.ofSystem());
        WorkspaceTestSupport.enter(10L);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
        UserContextHolder.clear();
    }

    @Test
    void zipNeedsReadAccessToTheRecord() {
        when(files.listZipFiles(owner, List.of(2L, 1L))).thenThrow(BizException.of(ResultCode.DATA_PERMISSION_DENIED));

        assertThatThrownBy(() -> handler.prepare(request)).isInstanceOfSatisfying(BizException.class,
            error -> assertThat(error.getResultCode()).isEqualTo(ResultCode.DATA_PERMISSION_DENIED));
        verifyNoInteractions(tasks);
    }

    @Test
    void zipIsRefusedWhileTwoOfTheUsersZipsAreRunning() {
        when(tasks.countActive(eq(10L), anyLong(), eq("system:file-zip"))).thenReturn(2L);

        assertThatThrownBy(() -> handler.prepare(request)).isInstanceOfSatisfying(BizException.class,
            error -> assertThat(error.getMessageKey()).isEqualTo("file.zip.busy"));
    }

    @Test
    void zipRecordsTheCheckedFilesInRequestOrderWithTheCurrentLocale() {
        when(tasks.countActive(eq(10L), anyLong(), eq("system:file-zip"))).thenReturn(1L);
        when(files.listZipFiles(owner, List.of(2L, 1L))).thenReturn(List.of(file(2L, "b.pdf"), file(1L, "a.pdf")));

        TaskSubmitCommandDTO prepared = handler.prepare(request);

        assertThat(prepared).isEqualTo(request.toBuilder().businessNo("SO-7").total(2)
            .payload(new SysFileZipPayloadDTO("en-US", List.of(new SysFileZipPayloadDTO.Item(2L, "b.pdf"),
                new SysFileZipPayloadDTO.Item(1L, "a.pdf"))))
            .build());
    }

    @Test
    void writtenZipIsStoredUnderTheTaskInTheSubmittersLanguage() throws IOException {
        var written = List.of(new SysFileTaskResultDTO.File(0, "a.pdf", 1L, null),
            new SysFileTaskResultDTO.File(1, "gone.pdf", 3L, "skipped"));
        when(files.writeZip(eq(owner), eq(10L), any(), any(), any(), any())).thenAnswer(call -> {
            assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
            Files.writeString(call.<Path>getArgument(3), "zip");
            call.<BiConsumer<Integer, Integer>>getArgument(4).accept(1, 1);
            return written;
        });
        when(files.createTaskResult(eq(5L), eq("SO-7.zip"), any())).thenReturn(SysFileVO.builder().id(900L).build());

        TaskOutcomeDTO outcome = handler.handle(execution("zh-CN", "SO-7"), progress);

        assertThat(outcome.resultFileId()).isEqualTo(900L);
        assertThat(outcome.retention()).isEqualTo(SysFileZipTaskHandler.RETENTION);
        assertThat(((SysFileTaskResultDTO) outcome.result()).files()).isEqualTo(written);
        verify(progress).update(1, 1);
        assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.US);
    }

    @Test
    void failsWithoutStoringWhenNothingCanBeZipped() throws IOException {
        when(files.writeZip(any(), any(), any(), any(), any(), any()))
            .thenReturn(List.of(new SysFileTaskResultDTO.File(0, "gone.pdf", 3L, "skipped")));

        assertThatThrownBy(() -> handler.handle(execution("zh-CN", "SO-7"), progress))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getMessageKey()).isEqualTo("file.zip.empty"));
        verify(files, never()).createTaskResult(any(), any(), any());
    }

    @Test
    void cancellationStopsBeforeTheResultIsStored() throws IOException {
        when(files.writeZip(any(), any(), any(), any(), any(), any())).thenThrow(new TaskCancelledException(5L));

        assertThatThrownBy(() -> handler.handle(execution("zh-CN", "SO-7"), progress))
            .isInstanceOf(TaskCancelledException.class);
        verify(files, never()).createTaskResult(any(), any(), any());
    }

    @Test
    void zipNameFallsBackToTheTaskIdAndDropsPathSeparators() {
        assertThat(SysFileZipTaskHandler.zipName(execution("zh-CN", "SO/7\\a"))).isEqualTo("SO_7_a.zip");
        assertThat(SysFileZipTaskHandler.zipName(execution("zh-CN", " "))).isEqualTo("attachments-5.zip");
    }

    /**
     * 关联在销售订单 7 上的文件
     *
     * @param id   文件 ID
     * @param name 文件名
     * @return {@link SysFile} 文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static SysFile file(Long id, String name) {
        SysFile file = SysFile.builder().originalName(name).businessNo("SO-7").build();
        file.setId(id);
        return file;
    }

    /**
     * 打包任务 5 的执行信息
     *
     * @param locale     发起时的语言
     * @param businessNo 单号
     * @return {@link TaskExecutionDTO} 执行信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static TaskExecutionDTO execution(String locale, String businessNo) {
        var payload = new SysFileZipPayloadDTO(locale, List.of(new SysFileZipPayloadDTO.Item(1L, "a.pdf")));
        return new TaskExecutionDTO(5L, SystemTaskTypes.FILE_ZIP, 10L, 1L, "sales", "order", 7L, businessNo, 1,
            JsonUtils.toJson(payload), null, null);
    }
}
