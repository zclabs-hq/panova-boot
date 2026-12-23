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

package cn.zclabs.panova.modules.system.application.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.modules.log.api.LogOperationTaskApi;
import cn.zclabs.panova.modules.log.api.dto.OperationTaskAccessDTO;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import cn.zclabs.panova.modules.system.api.enums.TaskStatus;
import cn.zclabs.panova.modules.system.api.enums.TaskTypeSource;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.imports.ImportRejectedException;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportErrorDTO;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportPurpose;
import cn.zclabs.panova.modules.system.api.task.dto.TaskErrorDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskOutcomeDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskPreparationDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskResultFileDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSourceFileDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskHandler;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import cn.zclabs.panova.modules.system.application.assembler.SysTaskAssembler;
import cn.zclabs.panova.modules.system.application.dto.task.SysTaskMineQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.task.SysTaskVO;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysFileTemplate;
import cn.zclabs.panova.modules.system.domain.entity.SysTask;
import cn.zclabs.panova.modules.system.domain.event.SysTaskChangedEvent;
import cn.zclabs.panova.modules.system.domain.repository.SysFileTemplateRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.domain.setting.ExcelSetting;
import cn.zclabs.panova.modules.system.infrastructure.imports.ImporterRegistry;
import cn.zclabs.panova.modules.system.infrastructure.task.TaskHandlerRegistry;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.task.TaskExecutor;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.InstanceOfAssertFactories.LIST;
import static org.assertj.core.api.InstanceOfAssertFactories.MAP;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任务的提交、执行、取消、所有权和到期处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
class SysTaskServiceTest {

    /** 测试使用的任务类型 */
    private static final TaskType ZIP = new TaskType("demo", "zip");

    /** 当前租户 */
    private static final long TENANT_ID = 88L;

    /** 当前用户 */
    private static final long OWNER_ID = 7L;

    /** 仓储 */
    private SysTaskRepository repository;

    /** 文件服务 */
    private SysFileService fileService;

    /** 模板仓储 */
    private SysFileTemplateRepository fileTemplateRepository;

    /** 导入器注册表 */
    private ImporterRegistry importerRegistry;

    /** 通过操作日志访问关联任务的权限校验接口 */
    private LogOperationTaskApi logOperationTaskApi;

    /** 查询发起人身份和权限的服务 */
    private SysAuthService authService;

    /** 基础任务处理器 */
    private TaskHandler zipHandler;

    /** 任务变化事件 */
    private ApplicationEventPublisher eventPublisher;

    /** 系统设置，任务面板的时间范围 */
    private final SysSettingValueService settings = mock(SysSettingValueService.class);

    /** 处理器实际执行的逻辑，各用例自行替换 */
    private final AtomicReference<HandlerBody> body = new AtomicReference<>();

    /** 到期清理收到的任务 */
    private final List<TaskExecutionDTO> expiredByHandler = new ArrayList<>();

    /** 浏览器执行和提交日志的处理器逻辑，处理器把这几步转给它 */
    private final TaskHandler browser = mock(TaskHandler.class);

    /**
     * 接收操作日志的分发器，测试从中读取写入的日志
     */
    private final LogDispatcher logDispatcher = mock(LogDispatcher.class);

    /** 操作日志 */
    private final OperationLogRecorder recorder = OperationLogTestSupport.recorder(logDispatcher);

    /** 被测服务，工作线程用同步执行代替 */
    private SysTaskService service;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        new I18nUtils(messages);
        repository = mock(SysTaskRepository.class);
        fileService = mock(SysFileService.class);
        fileTemplateRepository = mock(SysFileTemplateRepository.class);
        importerRegistry = mock(ImporterRegistry.class);
        logOperationTaskApi = mock(LogOperationTaskApi.class);
        authService = mock(SysAuthService.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        zipHandler = new TaskHandler() {
            @Override
            public TaskType type() {
                return ZIP;
            }

            @Override
            public TaskOutcomeDTO handle(TaskExecutionDTO task, TaskProgress progress) {
                return body.get().run(task, progress);
            }

            @Override
            public void expire(TaskExecutionDTO task) {
                expiredByHandler.add(task);
            }

            @Override
            public TaskPreparationDTO prepareBrowser(TaskSubmitCommandDTO request) {
                return browser.prepareBrowser(request);
            }

            @Override
            public Object receive(TaskExecutionDTO task, int index, String name, InputStream input) {
                return browser.receive(task, index, name, input);
            }

            @Override
            public Object complete(TaskExecutionDTO task, TaskProgress progress) {
                return browser.complete(task, progress);
            }

            @Override
            public String submitLogKey() {
                return browser.submitLogKey();
            }

            @Override
            public Long sourceFileId(TaskExecutionDTO task) {
                return browser.sourceFileId(task);
            }
        };
        service = createService(List.of(zipHandler));
        WorkspaceTestSupport.bindUser(user(OWNER_ID));
        WorkspaceTestSupport.enter(TENANT_ID);
    }

    /**
     * 使用指定处理器清单构建被测服务
     *
     * @param handlers 任务处理器集合
     * @return {@link SysTaskService} 服务实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @SuppressWarnings("unchecked")
    private SysTaskService createService(List<TaskHandler> handlers) {
        ObjectProvider<LogOperationTaskApi> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(logOperationTaskApi);
        return new SysTaskService(
            importerRegistry, new TaskHandlerRegistry(handlers),
            recorder,
            fileTemplateRepository, repository,
            Mappers.getMapper(SysTaskAssembler.class),
            authService, fileService, settings,
            provider,
            eventPublisher, Runnable::run, mock(TransactionTemplate.class));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void submitsToApplicationExecutorEvenWhenAnotherExecutorIsPrimary() {
        TaskExecutor application = mock(TaskExecutor.class);
        TaskExecutor other = mock(TaskExecutor.class);
        doAnswer(invocation -> {
            invocation.<SysTask>getArgument(0).setId(1L);
            return null;
        }).when(repository).save(any());

        new ApplicationContextRunner()
            .withBean("applicationTaskExecutor", TaskExecutor.class, () -> application)
            .withBean("otherExecutor", TaskExecutor.class, () -> other, bean -> bean.setPrimary(true))
            .withBean(ImporterRegistry.class, () -> importerRegistry)
            .withBean(TaskHandlerRegistry.class, () -> new TaskHandlerRegistry(List.of(zipHandler)))
            .withBean(OperationLogRecorder.class, () -> recorder)
            .withBean(SysFileTemplateRepository.class, () -> fileTemplateRepository)
            .withBean(SysTaskRepository.class, () -> repository)
            .withBean(SysTaskAssembler.class, () -> Mappers.getMapper(SysTaskAssembler.class))
            .withBean(SysAuthService.class, () -> authService)
            .withBean(SysFileService.class, () -> fileService)
            .withBean(SysSettingValueService.class, () -> settings)
            .withBean(TransactionTemplate.class, () -> mock(TransactionTemplate.class))
            .withUserConfiguration(SysTaskService.class)
            .run(context -> {
                assertThat(context).hasNotFailed();
                context.getBean(SysTaskService.class).submit(TaskSubmitCommandDTO.builder()
                    .type(ZIP).businessModule("sales").businessType("order").businessId(5L).total(1).build());
                verify(application).execute(any(Runnable.class));
                verify(other, never()).execute(any(Runnable.class));
            });
    }

    @Test
    void submitSavesPendingTaskAndExecutesAfterCommit() {
        doAnswer(invocation -> {
            invocation.<SysTask>getArgument(0).setId(1L);
            return null;
        }).when(repository).save(any());
        when(repository.start(eq(1L), any())).thenReturn(true);
        when(repository.findById(1L)).thenReturn(task(1L, TaskStatus.RUNNING));
        when(repository.updateProgress(eq(1L), anyInt(), anyInt(), any())).thenReturn(true);
        when(repository.finish(any())).thenReturn(true);
        body.set((task, progress) -> {
            progress.update(3, 0);
            return TaskOutcomeDTO.of(Map.of("files", 3));
        });

        Long id = service.submit(TaskSubmitCommandDTO.builder().type(ZIP).businessModule("sales").businessType("order")
            .businessId(5L).businessNo("SO-1").total(3).payload(Map.of("fileIds", List.of(1, 2, 3))).build());

        assertThat(id).isEqualTo(1L);
        ArgumentCaptor<SysTask> saved = ArgumentCaptor.forClass(SysTask.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(TaskStatus.PENDING);
        assertThat(saved.getValue().getCreatedBy()).isEqualTo(OWNER_ID);
        assertThat(saved.getValue().getTenantId()).isEqualTo(TENANT_ID);
        assertThat(saved.getValue().getPayload()).contains("fileIds");
        ArgumentCaptor<SysTask> finished = ArgumentCaptor.forClass(SysTask.class);
        verify(repository).finish(finished.capture());
        assertThat(finished.getValue().getStatus()).isEqualTo(TaskStatus.SUCCEEDED);
        assertThat(finished.getValue().getSucceeded()).isEqualTo(3);
        assertThat(finished.getValue().getResult()).contains("\"files\":3");
        // 执行结束后恢复发起人的上下文
        assertThat(UserContextHolder.require().userId()).isEqualTo(OWNER_ID);
        // 登记、开始和结束各推送一次，开始后一秒内的进度只写库
        ArgumentCaptor<SysTaskChangedEvent> events = ArgumentCaptor.forClass(SysTaskChangedEvent.class);
        verify(eventPublisher, times(3)).publishEvent(events.capture());
        assertThat(events.getAllValues()).allSatisfy(event -> {
            assertThat(event.getTaskId()).isEqualTo(1L);
            assertThat(event.getUserId()).isEqualTo(OWNER_ID);
            assertThat(event.getTenantId()).isEqualTo(TENANT_ID);
        });
        assertThat(events.getAllValues()).extracting(SysTaskChangedEvent::getStatus)
            .containsExactly(TaskStatus.PENDING, TaskStatus.RUNNING, TaskStatus.SUCCEEDED);
        assertThat(events.getValue().getSucceeded()).isEqualTo(3);
    }

    @Test
    void rapidProgressIsMergedAndFinalCountsArriveWithTheFinish() {
        when(repository.start(eq(8L), any())).thenReturn(true);
        when(repository.findById(8L)).thenReturn(task(8L, TaskStatus.RUNNING));
        when(repository.updateProgress(eq(8L), anyInt(), anyInt(), any())).thenReturn(true);
        when(repository.finish(any())).thenReturn(true);
        body.set((task, progress) -> {
            for (int i = 1; i <= 100; i++) {
                progress.update(i, 0);
            }
            return TaskOutcomeDTO.of(null);
        });

        service.execute(8L);

        verify(repository, times(100)).updateProgress(eq(8L), anyInt(), anyInt(), any());
        ArgumentCaptor<SysTaskChangedEvent> events = ArgumentCaptor.forClass(SysTaskChangedEvent.class);
        verify(eventPublisher, times(2)).publishEvent(events.capture());
        assertThat(events.getAllValues()).extracting(SysTaskChangedEvent::getStatus)
            .containsExactly(TaskStatus.RUNNING, TaskStatus.SUCCEEDED);
        assertThat(events.getValue().getSucceeded()).isEqualTo(100);
    }

    @Test
    void submitRejectsTypeWithoutHandler() {
        TaskSubmitCommandDTO dto = TaskSubmitCommandDTO.builder().type(new TaskType("demo", "missing")).build();

        assertThatThrownBy(() -> service.submit(dto)).isInstanceOf(IllegalStateException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void taskNotPendingIsNotExecuted() {
        when(repository.start(eq(2L), any())).thenReturn(false);
        body.set((task, progress) -> {
            throw new AssertionError("不应执行");
        });

        service.execute(2L);

        verify(repository, never()).finish(any());
    }

    @Test
    void failedItemsFinishTaskAsFailedAndResultFileGetsRetention() {
        when(repository.start(eq(3L), any())).thenReturn(true);
        when(repository.findById(3L)).thenReturn(task(3L, TaskStatus.RUNNING));
        when(repository.updateProgress(eq(3L), anyInt(), anyInt(), any())).thenReturn(true);
        when(repository.finish(any())).thenReturn(true);
        body.set((task, progress) -> {
            progress.update(8, 2);
            return new TaskOutcomeDTO(null, 99L, Duration.ofHours(24));
        });

        service.execute(3L);

        ArgumentCaptor<SysTask> finished = ArgumentCaptor.forClass(SysTask.class);
        verify(repository).finish(finished.capture());
        assertThat(finished.getValue().getStatus()).isEqualTo(TaskStatus.FAILED);
        assertThat(finished.getValue().getFailed()).isEqualTo(2);
        assertThat(finished.getValue().getResultFileId()).isEqualTo(99L);
        assertThat(finished.getValue().getExpiresAt()).isAfter(Instant.now().plus(Duration.ofHours(23)));
    }

    @Test
    void cancelledTaskStopsHandlerAtNextProgressUpdate() {
        when(repository.start(eq(4L), any())).thenReturn(true);
        when(repository.findById(4L)).thenReturn(task(4L, TaskStatus.RUNNING));
        when(repository.updateProgress(eq(4L), anyInt(), anyInt(), any())).thenReturn(true, false);
        List<Integer> processed = new ArrayList<>();
        body.set((task, progress) -> {
            for (int i = 1; i <= 5; i++) {
                progress.update(i, 0);
                processed.add(i);
            }
            return TaskOutcomeDTO.of(null);
        });

        service.execute(4L);

        assertThat(processed).containsExactly(1);
        verify(repository, never()).finish(any());
    }

    @Test
    void resultFileIsRemovedWhenTaskWasCancelledBeforeFinishing() {
        when(repository.start(eq(5L), any())).thenReturn(true);
        when(repository.findById(5L)).thenReturn(task(5L, TaskStatus.RUNNING));
        when(repository.finish(any())).thenReturn(false);
        body.set((task, progress) -> new TaskOutcomeDTO(null, 55L, Duration.ofHours(24)));

        service.execute(5L);

        verify(fileService).onBusinessRemoved(SystemFileTypes.TASK_RESULT, List.of(5L));
        // 只推送过开始，取消时已推送过取消，没结束成功不再推送
        ArgumentCaptor<SysTaskChangedEvent> event = ArgumentCaptor.forClass(SysTaskChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().getStatus()).isEqualTo(TaskStatus.RUNNING);
    }

    @Test
    void cancelNotifiesOwnerOnlyWhenTaskWasStillActive() {
        when(repository.findById(9L)).thenReturn(task(9L, TaskStatus.RUNNING));
        when(repository.cancel(eq(9L), eq(OWNER_ID), any(), any())).thenReturn(true, false);

        service.cancel(9L);
        service.cancel(9L);

        ArgumentCaptor<SysTaskChangedEvent> event = ArgumentCaptor.forClass(SysTaskChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().getTaskId()).isEqualTo(9L);
        assertThat(event.getValue().getStatus()).isEqualTo(TaskStatus.CANCELLED);
    }

    @Test
    void receivedItemsAreRecordedOnlyInTheOwnRunningTaskOfThatType() {
        when(repository.findForUpdate(12L)).thenReturn(task(12L, TaskStatus.RUNNING));
        when(browser.receive(any(), eq(0), eq("a.pdf"), isNull())).thenReturn(Map.of("index", 0));
        SysTask recorded = task(12L, TaskStatus.RUNNING);
        recorded.setSucceeded(1);
        when(repository.recordItem(eq(12L), eq(OWNER_ID), eq(0), eq("{\"index\":0}"), any())).thenReturn(recorded);

        assertThat(service.receive(ZIP, 12L, 0, "a.pdf", null).succeeded()).isEqualTo(1);
        assertRejected(() -> service.receive(ZIP, 12L, 1, "b.pdf", null), "task.receive.rejected");
        assertRejected(() -> service.receive(new TaskType("demo", "other"), 12L, 0, "a.pdf", null),
            "task.receive.rejected");
        when(repository.findForUpdate(12L)).thenReturn(task(12L, TaskStatus.CANCELLED));
        assertRejected(() -> service.receive(ZIP, 12L, 0, "a.pdf", null), "task.receive.rejected");

        ArgumentCaptor<SysTaskChangedEvent> event = ArgumentCaptor.forClass(SysTaskChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().getSucceeded()).isEqualTo(1);
        verify(browser, times(2)).receive(any(), anyInt(), any(), any());
    }

    @Test
    void businessFailureKeepsItsMessageKey() {
        when(repository.start(eq(6L), any())).thenReturn(true);
        when(repository.findById(6L)).thenReturn(task(6L, TaskStatus.RUNNING));
        body.set((task, progress) -> {
            throw BizException.i18n("file.content.missing");
        });

        service.execute(6L);

        ArgumentCaptor<SysTask> finished = ArgumentCaptor.forClass(SysTask.class);
        verify(repository).finish(finished.capture());
        assertThat(finished.getValue().getStatus()).isEqualTo(TaskStatus.FAILED);
        assertThat(finished.getValue().getErrorCode()).isEqualTo("file.content.missing");
    }

    @Test
    void otherUsersAndOtherWorkspacesCannotSeeTheTask() {
        SysTask others = task(10L, TaskStatus.RUNNING);
        others.setCreatedBy(OWNER_ID + 1);
        SysTask otherTenant = task(11L, TaskStatus.RUNNING);
        otherTenant.setTenantId(TENANT_ID + 1);
        when(repository.findById(10L)).thenReturn(others);
        when(repository.findById(11L)).thenReturn(otherTenant);

        for (Long id : List.of(10L, 11L, 12L)) {
            assertThatThrownBy(() -> service.heartbeat(id)).isInstanceOf(BizException.class)
                .extracting("messageKey").isEqualTo("task.not-found");
            assertThatThrownBy(() -> service.cancel(id)).isInstanceOf(BizException.class);
            assertThatThrownBy(() -> service.getResultContent(id)).isInstanceOf(BizException.class);
        }
        verify(repository, never()).cancel(anyLong(), anyLong(), any(), any());
        verify(repository, never()).touchHeartbeat(anyLong(), any(), any());
    }

    @Test
    void clearOnlyPassesCurrentUserAsOwner() {
        when(repository.clear(eq(List.of(1L, 2L)), eq(OWNER_ID), any(), any())).thenReturn(1);

        assertThat(service.clear(List.of(1L, 2L, 1L))).isEqualTo(1);
    }

    @Test
    void runningExportHasNoDownloadableResult() {
        SysTask task = task(22L, TaskStatus.RUNNING);
        task.setType("system:export-data");
        when(repository.findById(22L)).thenReturn(task);
        UUID operationId = UUID.randomUUID();
        when(logOperationTaskApi.getTaskAccess(operationId)).thenReturn(Optional.of(OperationTaskAccessDTO.builder()
            .operationId(operationId).taskId(22L).tenantId(TENANT_ID).accessible(true).build()));

        assertRejected(() -> service.getResultContent(22L), "task.result.unavailable");
        assertRejected(() -> service.getOperationLogResultContent(operationId), "task.result.unavailable");
    }

    @Test
    void ownTaskVoTranslatesTypeNameAndHidesExpiredResult() {
        SysTask task = task(20L, TaskStatus.EXPIRED);
        task.setResultFileId(9L);
        task.setErrorCode("task.interrupted");
        when(repository.findById(20L)).thenReturn(task);

        var vo = service.heartbeat(20L);

        assertThat(vo.typeName()).isEqualTo("demo:zip");
        assertThat(vo.hasResultFile()).isFalse();
        assertThat(vo.errorMessage()).isEqualTo("任务已中断，请重新发起");
        assertThatThrownBy(() -> service.getResultContent(20L)).isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("task.result.expired");
    }

    @Test
    void voMarksSourceFileOnlyWhenTheHandlerKeepsOne() {
        SysTask task = task(23L, TaskStatus.SUCCEEDED);
        when(repository.findById(23L)).thenReturn(task);
        // Mockito 对 Long 返回值默认给 0，这里显式表示处理器没有原件
        when(browser.sourceFileId(any())).thenReturn(null);

        assertThat(service.getMine(23L).hasSourceFile()).isFalse();

        when(browser.sourceFileId(any())).thenReturn(5L);

        assertThat(service.getMine(23L).hasSourceFile()).isTrue();
    }

    @Test
    void voResultKeepsLongIdsSoTheyAreWrittenAsStrings() {
        SysTask task = task(22L, TaskStatus.SUCCEEDED);
        task.setResult("{\"files\":[{\"index\":0,\"name\":\"a.pdf\",\"fileId\":373730548061011968,\"reason\":null}]}");
        when(repository.findById(22L)).thenReturn(task);

        var vo = service.heartbeat(22L);

        assertThat(vo.result().get("files")).asInstanceOf(LIST).singleElement()
            .asInstanceOf(MAP).containsEntry("fileId", 373730548061011968L);
    }

    @Test
    void voHandlesMissingResultMetadataAndPreservesNullResult() {
        SysTask single = task(24L, TaskStatus.SUCCEEDED);
        single.setResult(null);
        single.setResultFileId(600L);

        SysTaskVO singleView = service.toVO(single);
        assertThat(singleView.result()).isNull();
        assertThat(singleView.resultFiles()).containsExactly(new TaskResultFileDTO(600L, null, 0L, null));

        SysTask multi = task(25L, TaskStatus.FAILED);
        multi.setType(TaskType.of(TaskTypeSource.SYSTEM_IMPORT).key());
        multi.setResult("""
            {"files":[{"fileId":"601","name":"errors.xlsx"}],"errorMessage":"import rejected"}
            """);
        multi.setErrorCode(SysTaskService.INTERRUPTED_ERROR);
        SysTaskVO multiView = service.toVO(multi);
        assertThat(multiView.resultFiles()).containsExactly(new TaskResultFileDTO(601L, "errors.xlsx", 0L, null));
        assertThat(multiView.errorMessage()).isEqualTo("import rejected");
    }

    @Test
    void resultContentOpensTheOwnResultFile() {
        SysTask task = task(21L, TaskStatus.SUCCEEDED);
        task.setResultFileId(9L);
        task.setExpiresAt(Instant.now().plus(Duration.ofHours(1)));
        SysFile file = SysFile.builder().id(9L).tenantId(TENANT_ID).businessModule(SystemFileTypes.TASK_RESULT.module())
            .businessType(SystemFileTypes.TASK_RESULT.type()).businessId(21L).build();
        when(repository.findById(21L)).thenReturn(task);
        when(fileService.getInternalFile(9L, TENANT_ID)).thenReturn(file);

        service.getResultContent(21L);

        verify(fileService).openInternal(file);
    }

    @Test
    void expireFailsActiveTaskRunsHandlerCleanupAndRemovesResultFile() {
        SysTask running = task(30L, TaskStatus.RUNNING);
        SysTask succeeded = task(31L, TaskStatus.SUCCEEDED);
        succeeded.setResultFileId(77L);
        when(repository.findExpired(any(), eq(50))).thenReturn(List.of(running, succeeded));

        assertThat(service.expireDue(50)).isEqualTo(2);

        verify(repository).failActive(eq(30L), eq(SysTaskService.INTERRUPTED_ERROR), any());
        verify(repository, never()).failActive(eq(31L), any(), any());
        assertThat(expiredByHandler).extracting(TaskExecutionDTO::id).containsExactly(30L, 31L);
        verify(fileService).onBusinessRemoved(SystemFileTypes.TASK_RESULT, List.of(31L));
        verify(fileService, never()).onBusinessRemoved(SystemFileTypes.TASK_RESULT, List.of(30L));
        verify(repository).markExpired(eq(30L), any());
        verify(repository).markExpired(eq(31L), any());
    }

    @Test
    void expiredTaskIsPushedUnlessTheOwnerClearedIt() {
        SysTask succeeded = task(32L, TaskStatus.SUCCEEDED);
        SysTask cleared = task(33L, TaskStatus.SUCCEEDED);
        when(repository.findExpired(any(), eq(50))).thenReturn(List.of(succeeded, cleared));
        when(repository.findById(32L)).thenReturn(task(32L, TaskStatus.EXPIRED));

        service.expireDue(50);

        ArgumentCaptor<SysTaskChangedEvent> event = ArgumentCaptor.forClass(SysTaskChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().getTaskId()).isEqualTo(32L);
        assertThat(event.getValue().getStatus()).isEqualTo(TaskStatus.EXPIRED);
    }

    @Test
    void oneFailedExpiryDoesNotBlockOthers() {
        SysTask broken = task(40L, TaskStatus.SUCCEEDED);
        broken.setResultFileId(1L);
        SysTask next = task(41L, TaskStatus.FAILED);
        when(repository.findExpired(any(), anyInt())).thenReturn(List.of(broken, next));
        doAnswer(invocation -> {
            throw new IllegalStateException("存储不可用");
        }).when(fileService).onBusinessRemoved(SystemFileTypes.TASK_RESULT, List.of(40L));

        assertThat(service.expireDue(10)).isEqualTo(1);

        verify(repository, never()).markExpired(eq(40L), any());
        verify(repository).markExpired(eq(41L), any());
    }

    @Test
    void panelListsActiveTasksAndFinishedOnesWithinTheConfiguredDays() {
        when(settings.getExcelSetting(TENANT_ID)).thenReturn(ExcelSetting.builder().maxExportDocuments(1)
            .maxConcurrent(1).taskListDays(7).build());
        when(repository.findOwnerPage(eq(TENANT_ID), eq(OWNER_ID), any(), any()))
            .thenReturn(RPage.of(1, 20, 0, List.of()));

        service.pageMine(new PageQuery());

        ArgumentCaptor<Instant> since = ArgumentCaptor.forClass(Instant.class);
        verify(repository).findOwnerPage(eq(TENANT_ID), eq(OWNER_ID), since.capture(), any());
        assertThat(since.getValue()).isBetween(Instant.now().minus(Duration.ofDays(7)).minusSeconds(5),
            Instant.now().minus(Duration.ofDays(7)).plusSeconds(5));
    }

    @Test
    void interruptUsesTheDocumentedWindow() {
        when(repository.failInterrupted(any(), any(), any()))
            .thenReturn(List.of(task(20L, TaskStatus.FAILED), task(21L, TaskStatus.FAILED)));

        assertThat(service.failInterrupted()).isEqualTo(2);

        verify(eventPublisher, times(2)).publishEvent(any(SysTaskChangedEvent.class));

        ArgumentCaptor<Instant> threshold = ArgumentCaptor.forClass(Instant.class);
        verify(repository).failInterrupted(threshold.capture(), eq("task.interrupted"), any());
        assertThat(threshold.getValue()).isBetween(Instant.now().minus(Duration.ofMinutes(6)),
            Instant.now().minus(Duration.ofMinutes(4)));
    }

    @Test
    void startedTaskRunsInTheBrowserAndAnswersWithItsId() {
        doAnswer(invocation -> {
            invocation.<SysTask>getArgument(0).setId(5L);
            return null;
        }).when(repository).save(any());
        TaskSubmitCommandDTO request = TaskSubmitCommandDTO.builder().type(ZIP).businessModule("sales")
            .businessType("order").businessId(5L).businessNo("SO-1").build();
        Instant expiresAt = Instant.now().plus(Duration.ofHours(2));
        when(browser.prepareBrowser(request)).thenReturn(TaskPreparationDTO.builder()
            .task(request.toBuilder().total(2).build()).expiresAt(expiresAt).executable(true)
            .response(taskId -> "task-" + taskId).build());

        assertThat(service.start(request, String.class)).isEqualTo("task-5");

        ArgumentCaptor<SysTask> saved = ArgumentCaptor.forClass(SysTask.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(TaskStatus.RUNNING);
        assertThat(saved.getValue().getTotal()).isEqualTo(2);
        assertThat(saved.getValue().getHeartbeatAt()).isNotNull();
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(expiresAt);
        assertThat(saved.getValue().getPayload()).isEqualTo("{}");
        verify(eventPublisher).publishEvent(any(SysTaskChangedEvent.class));
        verify(browser, never()).complete(any(), any());
    }

    @Test
    void startedTaskWithNothingToRunFinishesAtOnce() {
        doAnswer(invocation -> {
            invocation.<SysTask>getArgument(0).setId(6L);
            return null;
        }).when(repository).save(any());
        TaskSubmitCommandDTO request = TaskSubmitCommandDTO.builder().type(ZIP).total(2).build();
        when(browser.prepareBrowser(request)).thenReturn(TaskPreparationDTO.builder().task(request)
            .expiresAt(Instant.now()).executable(false).response(taskId -> "done").build());
        when(repository.updateProgress(any(), anyInt(), anyInt(), any())).thenReturn(true);
        when(repository.finish(any())).thenReturn(true);
        when(browser.complete(any(), any())).thenAnswer(call -> {
            call.<TaskProgress>getArgument(1).update(0, 2);
            return Map.of("files", 2);
        });

        assertThat(service.start(request, String.class)).isEqualTo("done");

        ArgumentCaptor<SysTask> finished = ArgumentCaptor.forClass(SysTask.class);
        verify(repository).finish(finished.capture());
        assertThat(finished.getValue().getStatus()).isEqualTo(TaskStatus.FAILED);
        assertThat(finished.getValue().getFailed()).isEqualTo(2);
        assertThat(finished.getValue().getResult()).contains("\"files\":2");
    }

    @Test
    void completingFinishesRunningTasksOnceAndNotifiesOnlyWhenSaved() {
        when(repository.findForUpdate(10L)).thenReturn(task(10L, TaskStatus.RUNNING), task(10L, TaskStatus.RUNNING));
        when(repository.updateProgress(any(), anyInt(), anyInt(), any())).thenReturn(true);
        when(repository.finish(any())).thenReturn(false, true);
        when(browser.complete(any(), any())).thenAnswer(call -> {
            call.<TaskProgress>getArgument(1).update(2, 0);
            return null;
        });

        assertThat(service.complete(ZIP, 10L).status()).isEqualTo(TaskStatus.SUCCEEDED.name());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
        service.complete(ZIP, 10L);
        verify(eventPublisher).publishEvent(any(SysTaskChangedEvent.class));

        when(repository.findForUpdate(10L)).thenReturn(task(10L, TaskStatus.SUCCEEDED));
        service.complete(ZIP, 10L);
        verify(browser, times(2)).complete(any(), any());
        assertRejected(() -> service.complete(new TaskType("demo", "other"), 10L), "task.not-found");
    }

    @Test
    void submitIsRecordedOnTheRecordWhenTheHandlerAsksForOne() {
        when(browser.submitLogKey()).thenReturn("task.interrupted");
        doAnswer(invocation -> {
            invocation.<SysTask>getArgument(0).setId(1L);
            return null;
        }).when(repository).save(any());

        service.submit(TaskSubmitCommandDTO.builder().type(ZIP).businessId(5L).businessNo("SO-1").total(3).build());

        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).singleElement().satisfies(event -> {
            assertThat(event.operationType()).isEqualTo(OperationType.EXECUTE);
            assertThat(event.bizId()).isEqualTo("5");
            assertThat(event.bizNo()).isEqualTo("SO-1");
            assertThat(event.content()).isEqualTo("任务已中断，请重新发起");
            assertThat(event.extra()).containsEntry("taskId", "1");
        });
    }

    @Test
    void pageMineFiltersByCategoryHistoryAndPassesQueryCriteria() {
        when(settings.getExcelSetting(TENANT_ID)).thenReturn(ExcelSetting.builder()
            .maxExportDocuments(100).maxConcurrent(2).taskListDays(14).build());
        when(repository.findOwnerPage(eq(TENANT_ID), eq(OWNER_ID), any(), any(SysTaskMineQueryDTO.class), any()))
            .thenReturn(RPage.of(1, 20, 0, List.of()));

        SysTaskMineQueryDTO recentQuery = new SysTaskMineQueryDTO();
        recentQuery.setCategory("ATTACHMENT");
        recentQuery.setStatus("FAILED");
        recentQuery.setKeyword("order");
        recentQuery.setIncludeHistory(false);
        service.pageMine(recentQuery);

        ArgumentCaptor<Instant> sinceCaptor = ArgumentCaptor.forClass(Instant.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> typesCaptor = ArgumentCaptor.forClass(List.class);
        verify(repository).findOwnerPage(eq(TENANT_ID), eq(OWNER_ID), sinceCaptor.capture(), eq(recentQuery),
            typesCaptor.capture());
        assertThat(sinceCaptor.getValue()).isBetween(Instant.now().minus(Duration.ofDays(14)).minusSeconds(5),
            Instant.now().minus(Duration.ofDays(14)).plusSeconds(5));
        assertThat(typesCaptor.getValue()).containsExactly("system:file-upload", "system:file-zip");

        SysTaskMineQueryDTO historyQuery = new SysTaskMineQueryDTO();
        historyQuery.setCategory("DATASET");
        historyQuery.setIncludeHistory(true);
        List<Instant> createdRange = List.of(
            Instant.parse("2026-12-01T00:00:00Z"),
            Instant.parse("2026-12-10T00:00:00Z"));
        historyQuery.setCreatedAt(createdRange);
        service.pageMine(historyQuery);

        verify(repository).findOwnerPage(eq(TENANT_ID), eq(OWNER_ID), isNull(), eq(historyQuery),
            eq(List.of("system:export-data")));

        SysTaskMineQueryDTO invalidRangeQuery = new SysTaskMineQueryDTO();
        invalidRangeQuery.setCreatedAt(List.of(
            Instant.parse("2026-12-10T00:00:00Z"),
            Instant.parse("2026-12-01T00:00:00Z")));
        assertThatThrownBy(() -> service.pageMine(invalidRangeQuery))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("common.time-range.invalid"));
    }

    @Test
    void voEnrichesMetadataFilesAndUnifiedErrorsAcrossCategories() {
        TaskType importType = TaskType.of(TaskTypeSource.SYSTEM_IMPORT);
        TaskHandler importHandler = mockInitiatorHandler(importType, "sls:order:import", null);
        SysTaskService multiService = createService(List.of(zipHandler, importHandler));

        SysTask importTask = task(101L, TaskStatus.FAILED);
        importTask.setType(importType.key());
        importTask.setBusinessModule("sales");
        importTask.setBusinessType("order");
        importTask.setCreatedByName("张三");
        importTask.setExpiresAt(Instant.now().plus(Duration.ofHours(2)));
        importTask.setPayload("{\"templateId\":801,\"purpose\":\"order.create\",\"remark\":\"三月补录\","
            + "\"locale\":\"zh-CN\",\"sourceIds\":[301,302]}");
        importTask.setResult("{\"errors\":[{\"row\":3,\"file\":\"a.xlsx\",\"reason\":\"单号重复\"}],"
            + "\"files\":[{\"fileId\":401,\"name\":\"a-errors.xlsx\",\"size\":2048,\"range\":\"第1-3行\"}]}");

        when(repository.findById(101L)).thenReturn(importTask);
        when(fileTemplateRepository.findById(TENANT_ID, 801L)).thenReturn(null);
        when(fileTemplateRepository.findById(null, 801L)).thenReturn(
            SysFileTemplate.builder().id(801L).name("销售订单模板").locale("zh-CN").build());
        when(importerRegistry.findPurpose("sales", "order", "order.create"))
            .thenReturn(Optional.of(new ImportPurpose("order.create", "task.type.system.import", ImportScope.LIST,
                List.of(FileFormat.XLSX), null)));

        SysFile src1 = taskFile(301L, 101L, "part1.xlsx", 1024L);
        SysFile src2 = taskFile(302L, 101L, "part2.xlsx", 2048L);
        SysFile errFile = taskFile(401L, 101L, "a-errors.xlsx", 4096L);
        when(fileService.getInternalFileMap(any(), eq(TENANT_ID)))
            .thenReturn(Map.of(301L, src1, 302L, src2, 401L, errFile));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("sls:order:import")).thenReturn(true);

            SysTaskVO vo = multiService.getMine(101L);

            assertThat(vo.category()).isEqualTo("IMPORT");
            assertThat(vo.title()).isEqualTo("销售订单模板");
            assertThat(vo.templateName()).isEqualTo("销售订单模板");
            assertThat(vo.purposeName()).isEqualTo("导入数据");
            assertThat(vo.remark()).isEqualTo("三月补录");
            assertThat(vo.locale()).isEqualTo("zh-CN");
            assertThat(vo.createdByName()).isEqualTo("张三");
            assertThat(vo.formats()).isEmpty();
            assertThat(vo.sourceFiles()).containsExactly(
                new TaskSourceFileDTO(301L, "part1.xlsx", 1024L),
                new TaskSourceFileDTO(302L, "part2.xlsx", 2048L));
            assertThat(vo.resultFiles()).containsExactly(
                new TaskResultFileDTO(401L, "a-errors.xlsx", 2048L, "第1-3行"));
            assertThat(vo.errors()).containsExactly(new TaskErrorDTO(3, null, "a.xlsx", "单号重复"));
            assertThat(vo.hasSourceFile()).isTrue();
            assertThat(vo.hasResultFile()).isTrue();
            assertThat(vo.canDownloadSource()).isTrue();
            assertThat(vo.canDownloadResult()).isTrue();
        }

        SysTask zipTask = task(102L, TaskStatus.FAILED);
        zipTask.setType(TaskType.of(TaskTypeSource.SYSTEM_FILE_ZIP).key());
        zipTask.setResultFileId(501L);
        zipTask.setExpiresAt(Instant.now().plus(Duration.ofHours(1)));
        zipTask.setPayload("{\"remark\":\"附件导出\"}");
        zipTask.setResult("{\"files\":[{\"index\":0,\"name\":\"bad.pdf\",\"reason\":\"对象存储文件缺失\"}]}");
        when(repository.findById(102L)).thenReturn(zipTask);
        when(fileService.getInternalFileMap(any(), eq(TENANT_ID)))
            .thenReturn(Map.of(501L, taskFile(501L, 102L, "attachments.zip", 8192L)));

        SysTaskVO zipVo = multiService.getMine(102L);
        assertThat(zipVo.category()).isEqualTo("ATTACHMENT");
        assertThat(zipVo.resultFiles()).containsExactly(
            new TaskResultFileDTO(501L, "attachments.zip", 8192L, null));
        assertThat(zipVo.errors()).containsExactly(new TaskErrorDTO(null, null, "bad.pdf", "对象存储文件缺失"));

        SysTask datasetTask = task(103L, TaskStatus.FAILED);
        datasetTask.setType(TaskType.of(TaskTypeSource.SYSTEM_EXPORT_DATA).key());
        datasetTask.setErrorCode(SysTaskService.INTERRUPTED_ERROR);
        datasetTask.setPayload("{\"fileFormat\":\"CSV\"}");
        when(repository.findById(103L)).thenReturn(datasetTask);

        SysTaskVO datasetVo = multiService.getMine(103L);
        assertThat(datasetVo.category()).isEqualTo("DATASET");
        assertThat(datasetVo.formats()).containsExactly(FileFormat.CSV);
        assertThat(datasetVo.errorMessage()).isEqualTo("任务已中断，请重新发起");
        assertThat(datasetVo.errors()).containsExactly(new TaskErrorDTO(null, null, null, "任务已中断，请重新发起"));
    }

    @Test
    void executeAsInitiatorTranslatesErrorsInInitiatorLocaleAndHidesRuntimeDetails() {
        TaskType exportType = TaskType.of(TaskTypeSource.SYSTEM_EXPORT);
        AtomicReference<HandlerBody> initiatorBody = new AtomicReference<>();
        TaskHandler initiatorHandler = new TaskHandler() {
            @Override
            public TaskType type() {
                return exportType;
            }

            @Override
            public boolean runAsInitiator() {
                return true;
            }

            @Override
            public String requiredPermission(TaskExecutionDTO task) {
                return "sls:order:export";
            }

            @Override
            public TaskOutcomeDTO handle(TaskExecutionDTO task, TaskProgress progress) {
                return initiatorBody.get().run(task, progress);
            }
        };
        SysTaskService customService = createService(List.of(initiatorHandler));
        when(authService.getTaskInitiator(OWNER_ID, "sls:order:export"))
            .thenReturn(new SysAuthService.TaskInitiator(user(OWNER_ID), List.of("sls:order:export")));

        SysTask bizFailTask = task(201L, TaskStatus.RUNNING);
        bizFailTask.setType(exportType.key());
        bizFailTask.setPayload("{\"locale\":\"en-US\"}");
        when(repository.start(eq(201L), any())).thenReturn(true);
        when(repository.findById(201L)).thenReturn(bizFailTask);
        initiatorBody.set((t, p) -> {
            throw BizException.i18n("task.concurrent.limit", "3");
        });

        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        customService.execute(201L);
        assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.SIMPLIFIED_CHINESE);

        ArgumentCaptor<SysTask> bizCaptor = ArgumentCaptor.forClass(SysTask.class);
        verify(repository).finish(bizCaptor.capture());
        assertThat(bizCaptor.getValue().getErrorCode()).isEqualTo("task.concurrent.limit");
        assertThat(JsonUtils.toObjectMap(bizCaptor.getValue().getResult()))
            .containsEntry("errorMessage", "You can run up to 3 tasks of this type at once. Please try again later");

        SysTaskVO history = customService.toVO(bizCaptor.getValue());
        assertThat(history.errorMessage()).isEqualTo("You can run up to 3 tasks of this type at once. Please try again later");
        assertThat(history.result()).containsOnlyKeys("errorMessage");
        assertThat(history.errors()).extracting(TaskErrorDTO::reason).containsExactly(history.errorMessage());

        SysTask runtimeFailTask = task(202L, TaskStatus.RUNNING);
        runtimeFailTask.setType(exportType.key());
        runtimeFailTask.setPayload("{\"locale\":\"en-US\"}");
        when(repository.start(eq(202L), any())).thenReturn(true);
        when(repository.findById(202L)).thenReturn(runtimeFailTask);
        initiatorBody.set((t, p) -> {
            throw new IllegalStateException("jdbc://secret-db-connection-error");
        });

        customService.execute(202L);
        ArgumentCaptor<SysTask> rtCaptor = ArgumentCaptor.forClass(SysTask.class);
        verify(repository, org.mockito.Mockito.times(2)).finish(rtCaptor.capture());
        SysTask capturedRuntime = rtCaptor.getAllValues().get(1);
        assertThat(capturedRuntime.getErrorCode()).isEqualTo("task.failed");
        assertThat(capturedRuntime.getResult()).doesNotContain("secret-db-connection-error");
        assertThat(JsonUtils.toObjectMap(capturedRuntime.getResult()))
            .containsEntry("errorMessage", "The task failed. Try again later");

        SysTask rejectedTask = task(203L, TaskStatus.RUNNING);
        rejectedTask.setType(exportType.key());
        rejectedTask.setPayload("{\"locale\":\"en-US\"}");
        when(repository.start(eq(203L), any())).thenReturn(true);
        when(repository.findById(203L)).thenReturn(rejectedTask);
        initiatorBody.set((t, p) -> {
            throw ImportRejectedException.of("task.concurrent.limit",
                List.of(ImportErrorDTO.builder().row(2).page(3).file("orders.xlsx").reason("invalid order").build()), "5");
        });

        customService.execute(203L);
        ArgumentCaptor<SysTask> rejectedCaptor = ArgumentCaptor.forClass(SysTask.class);
        verify(repository, org.mockito.Mockito.times(3)).finish(rejectedCaptor.capture());
        SysTask capturedRejected = rejectedCaptor.getAllValues().get(2);
        assertThat(capturedRejected.getErrorCode()).isEqualTo("task.concurrent.limit");
        assertThat(JsonUtils.toObjectMap(capturedRejected.getResult()))
            .containsEntry("errorMessage", "You can run up to 5 tasks of this type at once. Please try again later")
            .extractingByKey("errors", LIST).singleElement().asInstanceOf(MAP)
            .containsEntry("row", 2).containsEntry("page", 3)
            .containsEntry("file", "orders.xlsx").containsEntry("reason", "invalid order");
    }

    @Test
    void retryExportSupportsBothExportTypesAndRespectsExcelSettingConcurrency() {
        TaskType exportType = TaskType.of(TaskTypeSource.SYSTEM_EXPORT);
        TaskType datasetType = TaskType.of(TaskTypeSource.SYSTEM_EXPORT_DATA);
        TaskHandler docHandler = mockInitiatorHandler(exportType, "sls:order:export", null);
        TaskHandler datasetHandler = mockInitiatorHandler(datasetType, "sls:order:export-data", null);
        SysTaskService retryService = createService(List.of(docHandler, datasetHandler));

        when(settings.getExcelSetting(TENANT_ID)).thenReturn(ExcelSetting.builder()
            .maxExportDocuments(1000).maxConcurrent(3).taskListDays(30).build());

        SysTask docOriginal = task(300L, TaskStatus.FAILED);
        docOriginal.setType(exportType.key());
        docOriginal.setBusinessNo("SO-98");
        docOriginal.setTotal(10);
        docOriginal.setPayload("{\"recordIds\":[1,2],\"formats\":[\"PDF\"],\"locale\":\"en-US\"}");
        when(repository.findForUpdate(300L)).thenReturn(docOriginal);
        when(repository.countActive(TENANT_ID, OWNER_ID, exportType.key())).thenReturn(0L);
        doAnswer(invocation -> {
            invocation.<SysTask>getArgument(0).setId(305L);
            return null;
        }).when(repository).save(any());

        assertThat(retryService.retryExport(300L)).isEqualTo(305L);
        verify(repository).recordRetry(300L, 305L);

        SysTask original = task(301L, TaskStatus.CANCELLED);
        original.setType(datasetType.key());
        original.setBusinessModule("sales");
        original.setBusinessType("order");
        original.setBusinessId(99L);
        original.setBusinessNo("SO-99");
        original.setTotal(500);
        original.setPayload("{\"templateId\":1,\"templateCode\":\"orders\",\"fileFormat\":\"CSV\","
            + "\"formats\":[\"CSV\"],\"locale\":\"zh-CN\"}");
        when(repository.findForUpdate(301L)).thenReturn(original);
        when(repository.countActive(TENANT_ID, OWNER_ID, datasetType.key())).thenReturn(2L, 3L);
        doAnswer(invocation -> {
            invocation.<SysTask>getArgument(0).setId(302L);
            return null;
        }).when(repository).save(any());

        Long retryId = retryService.retryExport(301L);
        assertThat(retryId).isEqualTo(302L);
        verify(repository).recordRetry(301L, 302L);

        assertRejected(() -> retryService.retryExport(301L), "task.concurrent.limit");
    }

    @Test
    void resultFileByIndexAndOperationLogReadOnlyAccessVerifyPermissionsAndExpiry() {
        TaskType exportDataType = TaskType.parse("system:export-data");
        TaskHandler exportDataHandler = mockInitiatorHandler(exportDataType, "sls:order:export-data", null);
        SysTaskService opService = createService(List.of(zipHandler, exportDataHandler));

        SysTask task = task(401L, TaskStatus.SUCCEEDED);
        task.setType("system:export-data");
        task.setCreatedBy(OWNER_ID + 1);
        task.setExpiresAt(Instant.now().plus(Duration.ofHours(1)));
        task.setPayload("{\"sourceId\":700}");
        task.setResult("{\"files\":[{\"fileId\":701,\"name\":\"part1.xlsx\",\"size\":100},"
            + "{\"fileId\":702,\"name\":\"part2.xlsx\",\"size\":200}]}");
        SysFile file701 = taskFile(701L, 401L, "part1.xlsx", 100L);
        SysFile file702 = taskFile(702L, 401L, "part2.xlsx", 200L);
        SysFile file700 = taskFile(700L, 401L, "src.xlsx", 50L);
        FileContentDTO content701 = FileContentDTO.ofBytes("part1.xlsx", "application/octet-stream", new byte[]{1});
        FileContentDTO content702 = FileContentDTO.ofBytes("part2.xlsx", "application/octet-stream",
            new byte[]{1, 2});
        FileContentDTO content700 = FileContentDTO.ofBytes("src.xlsx", "application/octet-stream", new byte[]{3});

        UUID opId = UUID.randomUUID();
        when(logOperationTaskApi.getTaskAccess(opId)).thenReturn(Optional.of(OperationTaskAccessDTO.builder()
            .operationId(opId).taskId(401L).bizId(88L).bizNo("SO-88").tenantId(TENANT_ID).accessible(true).build()));
        when(repository.findById(401L)).thenReturn(task);
        when(fileService.getInternalFileMap(any(), eq(TENANT_ID)))
            .thenReturn(Map.of(700L, file700, 701L, file701, 702L, file702));
        when(fileService.getInternalFile(701L, TENANT_ID)).thenReturn(file701);
        when(fileService.getInternalFile(702L, TENANT_ID)).thenReturn(file702);
        when(fileService.getInternalFile(700L, TENANT_ID)).thenReturn(file700);
        when(fileService.openInternal(file701)).thenReturn(content701);
        when(fileService.openInternal(file702)).thenReturn(content702);
        when(fileService.openInternal(file700)).thenReturn(content700);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("sls:order:export-data")).thenReturn(false);

            SysTaskVO deniedVo = opService.getOperationLogTask(opId);
            assertThat(deniedVo.canDownloadResult()).isFalse();
            assertThat(deniedVo.canDownloadSource()).isFalse();

            stp.when(() -> StpUtil.hasPermission("sls:order:export-data")).thenReturn(true);
            SysTaskVO allowedVo = opService.getOperationLogTask(opId);
            assertThat(allowedVo.canDownloadResult()).isTrue();
            assertThat(allowedVo.canDownloadSource()).isTrue();

            assertThat(opService.getOperationLogResultContent(opId)).isSameAs(content701);
            assertThat(opService.getOperationLogResultFileContent(opId, 1)).isSameAs(content702);
            assertThat(opService.getOperationLogSourceContent(opId)).isSameAs(content700);
            verify(exportDataHandler, org.mockito.Mockito.atLeastOnce()).checkResultAccess(any());
        }

        when(logOperationTaskApi.getTaskAccess(opId)).thenReturn(Optional.of(OperationTaskAccessDTO.builder()
            .operationId(opId).taskId(401L).tenantId(TENANT_ID + 1).accessible(true).build()));
        assertRejected(() -> opService.getOperationLogTask(opId), "task.not-found");

        task.setCreatedBy(OWNER_ID);
        when(repository.findById(401L)).thenReturn(task);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            assertThat(opService.getResultFileContent(401L, 1)).isSameAs(content702);
            assertRejected(() -> opService.getResultFileContent(401L, 2), "task.result.unavailable");
        }
    }

    /**
     * 构造按发起人身份执行的测试任务处理器
     *
     * @param type         任务类型
     * @param permission   所需的权限码
     * @param sourceFileId 固定原件 ID，可为空
     * @return {@link TaskHandler} 测试处理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static TaskHandler mockInitiatorHandler(TaskType type, String permission, Long sourceFileId) {
        TaskHandler handler = org.mockito.Mockito.mock(TaskHandler.class);
        when(handler.type()).thenReturn(type);
        when(handler.runAsInitiator()).thenReturn(true);
        when(handler.requiredPermission(any())).thenReturn(permission);
        when(handler.sourceFileId(any())).thenReturn(sourceFileId);
        when(handler.prepare(any())).thenAnswer(invocation -> invocation.getArgument(0));
        return handler;
    }

    /**
     * 构造关联指定任务的测试文件信息
     *
     * @param fileId 文件 ID
     * @param taskId 任务 ID
     * @param name   文件名
     * @param size   字节数
     * @return {@link SysFile} 测试文件对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static SysFile taskFile(Long fileId, Long taskId, String name, Long size) {
        return SysFile.builder()
            .id(fileId)
            .tenantId(TENANT_ID)
            .originalName(name)
            .sizeBytes(size)
            .businessModule(SystemFileTypes.TASK_RESULT.module())
            .businessType(SystemFileTypes.TASK_RESULT.type())
            .businessId(taskId)
            .build();
    }

    /**
     * 断言以指定原因拒绝
     *
     * @param call       调用
     * @param messageKey 期望的 i18n 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static void assertRejected(ThrowingCallable call, String messageKey) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BizException.class,
            error -> assertThat(error.getMessageKey()).isEqualTo(messageKey));
    }

    /**
     * 构造当前用户在当前租户的任务
     *
     * @param id     任务 ID
     * @param status 状态
     * @return {@link SysTask} 任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static SysTask task(Long id, TaskStatus status) {
        return SysTask.builder().id(id).type(ZIP.key()).status(status).tenantId(TENANT_ID).createdBy(OWNER_ID)
            .total(3).succeeded(0).failed(0).payload("{}").result("{}").deleted(FlagUtils.toValue(false)).build();
    }

    /**
     * 构造登录用户
     *
     * @param userId 用户 ID
     * @return {@link UserContext} 用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static UserContext user(Long userId) {
        return new UserContext(userId, "u" + userId, "用户" + userId, null, null, List.of(), List.of(), List.of(),
            null, null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), "Asia/Shanghai", null, null);
    }

    /**
     * 用例替换的处理器逻辑
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @FunctionalInterface
    private interface HandlerBody {

        /**
         * 执行一次处理
         *
         * @param task     任务快照
         * @param progress 进度入口
         * @return {@link TaskOutcomeDTO} 执行结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-23
         */
        TaskOutcomeDTO run(TaskExecutionDTO task, TaskProgress progress);
    }
}
