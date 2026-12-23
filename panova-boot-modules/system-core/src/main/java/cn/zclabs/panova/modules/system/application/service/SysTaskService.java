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
import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeRanges;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.log.api.LogOperationTaskApi;
import cn.zclabs.panova.modules.log.api.dto.OperationTaskAccessDTO;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.TaskStatus;
import cn.zclabs.panova.modules.system.api.enums.TaskTypeSource;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.imports.ImportRejectedException;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportPurpose;
import cn.zclabs.panova.modules.system.api.task.TaskCancelledException;
import cn.zclabs.panova.modules.system.api.task.dto.*;
import cn.zclabs.panova.modules.system.api.task.spi.TaskHandler;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import cn.zclabs.panova.modules.system.application.assembler.SysTaskAssembler;
import cn.zclabs.panova.modules.system.application.dto.exports.ExportDataTaskPayloadDTO;
import cn.zclabs.panova.modules.system.application.dto.exports.ExportTaskPayloadDTO;
import cn.zclabs.panova.modules.system.application.dto.task.SysTaskMineQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.task.SysTaskVO;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysFileTemplate;
import cn.zclabs.panova.modules.system.domain.entity.SysTask;
import cn.zclabs.panova.modules.system.domain.event.SysTaskChangedEvent;
import cn.zclabs.panova.modules.system.domain.repository.SysFileTemplateRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.infrastructure.imports.ImporterRegistry;
import cn.zclabs.panova.modules.system.infrastructure.task.TaskHandlerRegistry;
import com.google.common.collect.Iterables;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.InputStream;
import java.io.Serial;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Supplier;

/**
 * 管理后台任务的登记、执行、进度和清理，类型逻辑交给 {@link TaskHandler}
 * 用户只能管理自己在当前工作区发起的任务，更新时须核对原状态
 * 从操作日志进入时，可按权限查看关联任务和下载文件
 * 任务变化在提交后推送，后台进度合并推送，断连时前端查询补齐
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
@Slf4j
@Service
public class SysTaskService {

    /**
     * 进行中的任务超过该时长没有心跳，或等待中的任务超过该时长仍未开始，判为中断
     */
    public static final Duration INTERRUPT_AFTER = Duration.ofMinutes(5);


    /**
     * 中断原因的 i18n 键
     */
    public static final String INTERRUPTED_ERROR = "task.interrupted";

    /**
     * 未归类的执行失败原因
     */
    private static final String FAILED_ERROR = "task.failed";

    /**
     * 后台执行时两次心跳写入的最短间隔，处理器调用得更频繁时合并
     */
    private static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(10);

    /**
     * 后台执行时两次进度推送的最短间隔，期间的进度只写库，最终计数随结束一起推送
     */
    private static final Duration PROGRESS_PUSH_INTERVAL = Duration.ofSeconds(1);

    /**
     * sys_task.business_module 列长度
     */
    private static final int MODULE_MAX_LENGTH = 32;

    /**
     * sys_task.business_type 列长度
     */
    private static final int TYPE_MAX_LENGTH = 64;

    /**
     * sys_task.business_no 列长度
     */
    private static final int BUSINESS_NO_MAX_LENGTH = 128;

    /**
     * 系统任务上下文中的任务名前缀，用于日志排查
     */
    private static final String JOB_NAME_PREFIX = "task:";

    /**
     * 导入任务类型键
     */
    private static final String IMPORT_TYPE = TaskType.of(TaskTypeSource.SYSTEM_IMPORT).key();

    /**
     * 单据导出任务类型键
     */
    private static final String EXPORT_TYPE = TaskType.of(TaskTypeSource.SYSTEM_EXPORT).key();

    /**
     * 数据导出任务类型键
     */
    private static final String EXPORT_DATA_TYPE = TaskType.of(TaskTypeSource.SYSTEM_EXPORT_DATA).key();

    /**
     * 附件上传任务类型键
     */
    private static final String FILE_UPLOAD_TYPE = TaskType.of(TaskTypeSource.SYSTEM_FILE_UPLOAD).key();

    /**
     * 附件打包任务类型键
     */
    private static final String FILE_ZIP_TYPE = TaskType.of(TaskTypeSource.SYSTEM_FILE_ZIP).key();

    /**
     * 全部分类筛选编码
     */
    private static final String CATEGORY_ALL = "ALL";

    /**
     * 导入分类编码
     */
    private static final String CATEGORY_IMPORT = "IMPORT";

    /**
     * 单据导出分类编码
     */
    private static final String CATEGORY_DOCUMENT = "DOCUMENT";

    /**
     * 数据导出分类编码
     */
    private static final String CATEGORY_DATASET = "DATASET";

    /**
     * 附件分类编码
     */
    private static final String CATEGORY_ATTACHMENT = "ATTACHMENT";

    /** 查询任务对应的导入用途 */
    private final ImporterRegistry importerRegistry;
    /** 按任务类型查找处理器 */
    private final TaskHandlerRegistry taskHandlerRegistry;

    /** 记录任务提交和结束时的操作 */
    private final OperationLogRecorder operationLog;

    /** 读取任务使用的文件模板 */
    private final SysFileTemplateRepository sysFileTemplateRepository;
    /** 保存任务状态、进度和结果 */
    private final SysTaskRepository sysTaskRepository;

    /** 转换任务执行参数和展示信息 */
    private final SysTaskAssembler sysTaskAssembler;

    /** 执行前核对发起人身份和权限 */
    private final SysAuthService sysAuthService;
    /** 读取任务文件并回收过期成品 */
    private final SysFileService sysFileService;
    /** 读取任务列表时间范围和并发上限 */
    private final SysSettingValueService sysSettingValueService;

    /** 从操作日志访问关联任务时校验权限 */
    private final ObjectProvider<LogOperationTaskApi> logOperationTaskApiProvider;

    /** 发布任务变化事件 */
    private final ApplicationEventPublisher eventPublisher;
    /** 事务提交后执行后台任务 */
    private final TaskExecutor applicationTaskExecutor;
    /** 在同一事务内发布成品并更新任务状态 */
    private final TransactionTemplate transactionTemplate;

    /**
     * 后台任务使用应用执行器，避免占用消息投递和日志写入的专用线程池
     *
     * @param importerRegistry            导入器注册表
     * @param taskHandlerRegistry         任务处理器注册表
     * @param operationLog                操作日志记录器
     * @param sysFileTemplateRepository   文件模板仓储
     * @param sysTaskRepository           任务仓储
     * @param sysTaskAssembler            任务转换器
     * @param sysAuthService              身份与权限服务
     * @param sysFileService              文件服务
     * @param sysSettingValueService      系统设置服务
     * @param logOperationTaskApiProvider 操作日志关联任务接口
     * @param eventPublisher              事件发布器
     * @param applicationTaskExecutor     应用任务执行器
     * @param transactionTemplate         事务模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public SysTaskService(
        ImporterRegistry importerRegistry,
        TaskHandlerRegistry taskHandlerRegistry,
        OperationLogRecorder operationLog,
        SysFileTemplateRepository sysFileTemplateRepository,
        SysTaskRepository sysTaskRepository,
        SysTaskAssembler sysTaskAssembler,
        SysAuthService sysAuthService,
        SysFileService sysFileService,
        SysSettingValueService sysSettingValueService,
        ObjectProvider<LogOperationTaskApi> logOperationTaskApiProvider,
        ApplicationEventPublisher eventPublisher,
        @Qualifier("applicationTaskExecutor") TaskExecutor applicationTaskExecutor,
        TransactionTemplate transactionTemplate) {
        this.importerRegistry = importerRegistry;
        this.taskHandlerRegistry = taskHandlerRegistry;
        this.operationLog = operationLog;
        this.sysFileTemplateRepository = sysFileTemplateRepository;
        this.sysTaskRepository = sysTaskRepository;
        this.sysTaskAssembler = sysTaskAssembler;
        this.sysAuthService = sysAuthService;
        this.sysFileService = sysFileService;
        this.sysSettingValueService = sysSettingValueService;
        this.logOperationTaskApiProvider = logOperationTaskApiProvider;
        this.eventPublisher = eventPublisher;
        this.applicationTaskExecutor = applicationTaskExecutor;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 以当前用户为发起人写入等待中的任务，所在事务提交后交给工作线程执行
     * <p>
     * 登记前由处理器检查发起人权限和本类型的上限，并补齐任务输入；处理器声明了提交日志时写一条操作日志
     *
     * @param request 任务类型、关联单据和请求内容
     * @return {@link Long} 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @BizTransactional
    public Long submit(TaskSubmitCommandDTO request) {
        return submitInTransaction(request);
    }

    /**
     * 在当前事务内登记任务，并在事务提交后投递给后台执行器
     *
     * @param request 任务类型、关联单据和请求内容
     * @return {@link Long} 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private Long submitInTransaction(TaskSubmitCommandDTO request) {
        // 1. 类型必须已登记处理器，由处理器做登记前的检查
        TaskHandler handler = taskHandlerRegistry.require(request.type());
        TaskSubmitCommandDTO dto = handler.prepare(request);

        // 2. 写入等待中的任务
        SysTask task = newTask(dto, TaskStatus.PENDING, null);
        sysTaskRepository.save(task);
        publishChanged(task);
        recordSubmitted(task, handler);

        // 3. 事务提交后再交给工作线程，回滚时任务不存在，也不会执行
        Long taskId = task.getId();
        AfterCommitAction.run(() -> applicationTaskExecutor.execute(() -> execute(taskId)));
        return taskId;
    }

    /**
     * 以当前用户为发起人登记由浏览器执行的任务，登记时即为进行中，返回处理器生成的响应
     * <p>
     * 处理器检查后没有需要浏览器执行的处理对象时，登记后立即按确认流程结束
     *
     * @param request      任务类型、关联单据和请求内容
     * @param responseType 响应类型
     * @param <T>          响应类型
     * @return {@code T} 交给浏览器的响应，如直传地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @BizTransactional
    public <T> T start(TaskSubmitCommandDTO request, Class<T> responseType) {
        // 1. 由处理器检查并准备处理对象
        TaskHandler handler = taskHandlerRegistry.require(request.type());
        TaskPreparationDTO preparation = handler.prepareBrowser(request);

        // 2. 登记进行中的任务
        SysTask task = newTask(preparation.task(), TaskStatus.RUNNING, preparation.expiresAt());
        sysTaskRepository.save(task);
        publishChanged(task);

        // 3. 没有需要浏览器执行的处理对象时直接结束
        if (!preparation.executable()) {
            finishBrowserTask(task, handler);
        }
        return responseType.cast(preparation.response().apply(task.getId()));
    }

    /**
     * 浏览器执行的任务交给后端一个处理对象的原件，由处理器登记后记入任务结果，成功数加一并刷新心跳
     * <p>
     * 任务已结束或该序号已记过时整体回滚，处理器登记的内容随之撤销
     *
     * @param type  任务类型，须与任务一致
     * @param id    当前用户自己的任务 ID
     * @param index 处理对象的批内序号
     * @param name  原始文件名
     * @param input 原件流，由调用方关闭
     * @return {@link SysTaskVO} 记入后的任务
     * @throws BizException 任务不属于当前用户、类型不符或已结束时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public SysTaskVO receive(TaskType type, Long id, int index, String name, InputStream input) {
        // 1. 本人的任务，类型一致且仍在进行
        // 与完成流程保持任务、租户的加锁顺序
        SysTask task = checkOwn(id, sysTaskRepository.findForUpdate(id));
        if (!type.key().equals(task.getType()) || task.getStatus() != TaskStatus.RUNNING) {
            log.warn("任务不能接收处理对象: taskId={}, type={}, status={}", id, task.getType(), task.getStatus());
            throw BizException.i18n("task.receive.rejected");
        }

        // 2. 由处理器登记，再记入任务；未写入说明任务已结束或重复提交，回滚本次登记
        Object item = taskHandlerRegistry.require(type).receive(sysTaskAssembler.toExecution(task), index, name, input);
        UserContext user = UserContextHolder.require();
        SysTask recorded = sysTaskRepository.recordItem(id, user.userId(), index, JsonUtils.toJson(item), Instant.now());
        if (recorded == null) {
            throw BizException.i18n("task.receive.rejected");
        }
        publishChanged(recorded);
        return toVO(recorded);
    }

    /**
     * 浏览器确认整批结束：锁定任务，由处理器核对并登记剩余的处理对象，按计数结束任务；重复确认返回同一结果
     *
     * @param type 任务类型，须与任务一致
     * @param id   当前用户自己的任务 ID
     * @return {@link SysTaskVO} 结束后的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public SysTaskVO complete(TaskType type, Long id) {
        // 1. 锁定本人的任务；已结束（含已取消、已中断）的直接返回
        SysTask task = checkOwn(id, sysTaskRepository.findForUpdate(id));
        if (!type.key().equals(task.getType())) {
            throw BizException.i18n("task.not-found");
        }
        if (task.getStatus() != TaskStatus.RUNNING) {
            return toVO(task);
        }

        // 2. 由处理器完成剩余的处理并结束任务
        finishBrowserTask(task, taskHandlerRegistry.require(type));
        return toVO(task);
    }

    /**
     * 调用处理器的确认流程，再按写入的计数结束浏览器执行的任务；有失败项时结束为失败
     *
     * @param task    进行中的任务，调用方已锁定或刚登记
     * @param handler 任务类型的处理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private void finishBrowserTask(SysTask task, TaskHandler handler) {
        RunningTaskProgress progress = new RunningTaskProgress(task, Instant.now());
        Object result = handler.complete(sysTaskAssembler.toExecution(task), progress);
        finish(task, progress, TaskOutcomeDTO.of(result), null);
    }

    /**
     * 读取当前用户自己在当前工作区的任务，包括已结束的
     *
     * @param id 任务 ID
     * @return {@link SysTask} 任务
     * @throws BizException 任务不存在、已清除或不是本人发起时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private SysTask getOwnTask(Long id) {
        return checkOwn(id, sysTaskRepository.findById(id));
    }

    /**
     * 核对任务属于当前用户和当前工作区
     *
     * @param id   请求的任务 ID
     * @param task 读到的任务，可为 null
     * @return {@link SysTask} 本人的任务
     * @throws BizException 任务不存在、已清除或不是本人发起时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static SysTask checkOwn(Long id, SysTask task) {
        UserContext user = UserContextHolder.require();
        if (task == null || !task.isOwnedBy(user.userId())
            || !Objects.equals(task.getTenantId(), UserContextHolder.tenantId())) {
            log.warn("任务不存在或不属于当前用户: taskId={}, userId={}, tenantId={}", id, user.userId(),
                UserContextHolder.tenantId());
            throw BizException.i18n("task.not-found");
        }
        return task;
    }

    /**
     * 分页读取当前用户在当前工作区未清除的任务，进行中的在前
     *
     * @param page 分页参数
     * @return {@link RPage} 任务分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public RPage<SysTaskVO> pageMine(PageQuery page) {
        if (page instanceof SysTaskMineQueryDTO query) {
            return pageMine(query);
        }
        UserContext user = UserContextHolder.require();
        Long tenantId = UserContextHolder.tenantId();
        int days = sysSettingValueService.getExcelSetting(tenantId).taskListDays();
        Instant since = Instant.now().minus(Duration.ofDays(days));
        return toPageVO(sysTaskRepository.findOwnerPage(tenantId, user.userId(), since, page));
    }

    /**
     * 按分类、状态、时间范围和关键词分页查询自己的任务
     *
     * @param query 筛选与分页参数
     * @return {@link RPage} 任务分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public RPage<SysTaskVO> pageMine(SysTaskMineQueryDTO query) {
        SysTaskMineQueryDTO effective = Objects.requireNonNullElseGet(query, SysTaskMineQueryDTO::new);
        TimeRanges.validateHalfOpen(effective.getCreatedAt());
        UserContext user = UserContextHolder.require();
        Long tenantId = UserContextHolder.tenantId();
        Instant since = effective.isIncludeHistory()
            ? null
            : Instant.now().minus(Duration.ofDays(sysSettingValueService.getExcelSetting(tenantId).taskListDays()));
        List<String> types = typesOfCategory(effective.getCategory());
        return toPageVO(sysTaskRepository.findOwnerPage(tenantId, user.userId(), since, effective, types));
    }

    /**
     * 读取自己的一个任务，不受任务面板时间范围限制，供操作日志里的任务链接打开
     *
     * @param id 任务 ID
     * @return {@link SysTaskVO} 任务
     * @throws BizException 任务不存在或不属于当前用户时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public SysTaskVO getMine(Long id) {
        return toVO(getOwnTask(id));
    }

    /**
     * 浏览器执行的任务每 30 秒调用一次；任务已被取消或已结束时不更新，返回当前状态供前端停止
     *
     * @param id 任务 ID
     * @return {@link SysTaskVO} 任务当前状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public SysTaskVO heartbeat(Long id) {
        SysTask task = getOwnTask(id);
        sysTaskRepository.touchHeartbeat(id, task.getCreatedBy(), Instant.now());
        return toVO(sysTaskRepository.findById(id));
    }

    /**
     * 取消自己进行中的任务；执行方在下次更新进度时停止
     *
     * @param id 任务 ID
     * @return {@link SysTaskVO} 取消后的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public SysTaskVO cancel(Long id) {
        SysTask task = getOwnTask(id);
        UserContext user = UserContextHolder.require();
        if (sysTaskRepository.cancel(task.getId(), user.userId(), user.realName(), Instant.now())) {
            task.setStatus(TaskStatus.CANCELLED);
            publishChanged(task);
        } else {
            log.info("任务已结束，忽略取消: taskId={}, status={}", id, task.getStatus());
        }
        return toVO(sysTaskRepository.findById(id));
    }

    /**
     * 按上次的模板和生成选项重试本人失败或取消的导出任务
     *
     * @param id 原任务 ID
     * @return {@link Long} 首次重试提交的任务 ID，重复请求返回同一个 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @BizTransactional
    public Long retryExport(Long id) {
        // 1. 锁定原任务，核对归属和状态，同一任务的重复请求共用首次提交的重试任务
        var task = checkOwn(id, sysTaskRepository.findForUpdate(id));
        TaskType type = TaskType.parse(task.getType());
        boolean isExport = EXPORT_TYPE.equals(type.key()) || EXPORT_DATA_TYPE.equals(type.key());
        boolean retryable = task.getStatus() == TaskStatus.FAILED || task.getStatus() == TaskStatus.CANCELLED;
        if (!isExport || !retryable) {
            throw BizException.i18n("task.result.unavailable");
        }
        var result = JsonUtils.toObjectMap(task.getResult());
        if (result.containsKey("retryId")) {
            return Long.valueOf(result.get("retryId").toString());
        }

        // 2. 沿用原任务的模板和导出参数，重试与首次提交共用同一把锁，按当前设置检查并发上限
        Object payload = EXPORT_TYPE.equals(type.key())
            ? JsonUtils.fromJson(task.getPayload(), ExportTaskPayloadDTO.class)
            : JsonUtils.fromJson(task.getPayload(), ExportDataTaskPayloadDTO.class);
        int maxConcurrent = sysSettingValueService.getExcelSetting(task.getTenantId()).maxConcurrent();
        sysTaskRepository.lockSubmissions(task.getTenantId(), task.getCreatedBy(), task.getType());
        if (sysTaskRepository.countActive(task.getTenantId(), task.getCreatedBy(), task.getType()) >= maxConcurrent) {
            throw BizException.i18n("task.concurrent.limit", String.valueOf(maxConcurrent));
        }

        // 3. 重试任务与关联在同一事务中写入，提交后才交给工作线程
        Long retry = submitInTransaction(TaskSubmitCommandDTO.builder()
            .type(type)
            .businessModule(task.getBusinessModule())
            .businessType(task.getBusinessType())
            .businessId(task.getBusinessId())
            .businessNo(task.getBusinessNo())
            .total(task.getTotal())
            .payload(payload)
            .build());
        sysTaskRepository.recordRetry(id, retry);
        return retry;
    }

    /**
     * 清除自己已结束的任务，进行中的任务和他人的任务不受影响
     *
     * @param ids 任务 ID
     * @return {@code int} 清除的任务数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public int clear(List<Long> ids) {
        UserContext user = UserContextHolder.require();
        List<Long> checked = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (checked.isEmpty()) {
            return 0;
        }
        return sysTaskRepository.clear(checked, user.userId(), user.realName(), Instant.now());
    }

    /**
     * 打开自己任务的结果文件，返回的流由调用方关闭
     *
     * @param id 任务 ID
     * @return {@link FileContentDTO} 结果文件流
     * @throws BizException 任务没有结果文件或结果已过期时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public FileContentDTO getResultContent(Long id) {
        // 1. 先核对任务归属和保留期，再按任务记录定位主结果文件或首个分包
        SysTask task = getOwnTask(id);
        ensureResultNotExpired(task);
        return openTaskFile(task, firstResultFileId(task));
    }

    /**
     * 按分包或成品下标打开自己任务的结果文件，返回的流由调用方关闭
     *
     * @param id    任务 ID
     * @param index 成品文件下标，从 0 开始
     * @return {@link FileContentDTO} 对应结果文件流
     * @throws BizException 任务不可见、下标无效或结果已过期时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public FileContentDTO getResultFileContent(Long id, int index) {
        SysTask task = getOwnTask(id);
        ensureResultNotExpired(task);
        return openTaskFile(task, resultFileIdAt(task, index));
    }

    /**
     * 打开当前用户发起的任务所保存的原件，例如导入时上传的工作簿，返回的流由调用方关闭
     *
     * @param id 任务 ID
     * @return {@link FileContentDTO} 原件
     * @throws BizException 任务不属于当前用户、没有原件或没有业务权限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public FileContentDTO getSourceContent(Long id) {
        SysTask task = getOwnTask(id);
        return openTaskFile(task, primarySourceFileId(task));
    }

    /**
     * 通过操作日志查看关联任务，先检查日志访问权限，再核对任务与日志是否属于同一工作区
     *
     * @param operationId 操作日志 ID
     * @return {@link SysTaskVO} 任务详情
     * @throws BizException 操作日志未关联任务或当前用户无权读取时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public SysTaskVO getOperationLogTask(UUID operationId) {
        return toVO(requireOperationTask(operationId));
    }

    /**
     * 通过操作日志下载任务主结果文件，检查日志访问权限、文件保留期和业务下载权限
     *
     * @param operationId 操作日志 ID
     * @return {@link FileContentDTO} 结果文件流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public FileContentDTO getOperationLogResultContent(UUID operationId) {
        SysTask task = requireOperationTask(operationId);
        ensureResultNotExpired(task);
        return openTaskFile(task, firstResultFileId(task));
    }

    /**
     * 通过操作日志按下标下载指定文件，复核下载权限和数据范围
     *
     * @param operationId 操作日志 ID
     * @param index       成品文件下标，从 0 开始
     * @return {@link FileContentDTO} 对应结果文件流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public FileContentDTO getOperationLogResultFileContent(UUID operationId, int index) {
        SysTask task = requireOperationTask(operationId);
        ensureResultNotExpired(task);
        return openTaskFile(task, resultFileIdAt(task, index));
    }

    /**
     * 按操作日志条目下载关联任务的原件，复核权限与数据范围
     *
     * @param operationId 操作日志 ID
     * @return {@link FileContentDTO} 原件文件流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public FileContentDTO getOperationLogSourceContent(UUID operationId) {
        SysTask task = requireOperationTask(operationId);
        return openTaskFile(task, primarySourceFileId(task));
    }

    /**
     * 任务处理器登记的原件，例如导入时上传的工作簿
     *
     * @param task 任务
     * @return {@link Long} 原件的文件 ID，没有处理器或没有原件时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private Long sourceFileIdOf(SysTask task) {
        return taskHandlerRegistry.find(task.getType())
            .map(handler -> handler.sourceFileId(sysTaskAssembler.toExecution(task)))
            .orElse(null);
    }

    /**
     * 打开归属任务的文件，以发起人权限执行的任务还要复核当前功能权限和数据范围，并记录下载
     *
     * @param task   任务
     * @param fileId 文件 ID，可为空
     * @return {@link FileContentDTO} 文件
     * @throws BizException 文件不可用或没有业务权限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private FileContentDTO openTaskFile(SysTask task, Long fileId) {
        // 1. 内部文件按工作区、文件类型和任务 ID 核对归属，业务权限在下一步单独检查
        var fileType = SystemFileTypes.TASK_RESULT;
        Long id = task.getId();
        SysFile file = Optional.ofNullable(fileId)
            .map(candidate -> DataScopeContextHolder.callUnscoped(
                () -> sysFileService.getInternalFile(candidate, task.getTenantId())))
            .filter(result -> result.isAttachedTo(fileType.module(), fileType.type(), id))
            .orElseThrow(() -> BizException.i18n("task.result.unavailable"));

        // 2. 以发起人权限执行的任务，下载时还需核对当前功能权限和原始业务数据的可见范围
        taskHandlerRegistry.find(task.getType()).filter(TaskHandler::runAsInitiator).ifPresent(handler -> {
            var execution = sysTaskAssembler.toExecution(task);
            StpUtil.checkPermission(handler.requiredPermission(execution));
            handler.checkResultAccess(execution);
        });

        // 3. 打开文件并记录下载，关联单据时在单据日志中附上任务 ID
        FileContentDTO content = sysFileService.openInternal(file);
        operationLog.export(Objects.requireNonNullElse(task.getBusinessId(), id), task.getBusinessNo())
            .extra("taskId", String.valueOf(id))
            .record("system.operation.task.download");
        return content;
    }

    /**
     * 在工作线程中执行等待中的任务：取得执行权后恢复任务所属工作区，调用处理器并写入结果
     *
     * @param id 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    void execute(Long id) {
        // 1. 按等待状态取得执行权，任务已取消或已由其他线程开始时直接返回
        Instant startedAt = Instant.now();
        if (!sysTaskRepository.start(id, startedAt)) {
            log.info("任务不在等待中，跳过执行: taskId={}", id);
            return;
        }
        SysTask task = sysTaskRepository.findById(id);
        if (task == null) {
            return;
        }
        publishChanged(task);

        // 2. 只恢复任务所属工作区，处理对象以任务输入中已校验的 ID 为准
        BackgroundIdentity.runInWorkspace(JOB_NAME_PREFIX + task.getType(), task.getTenantId(),
            () -> runHandler(task, startedAt));
    }

    /**
     * 调用处理器并写入结束状态，取消请求先完成时清理已生成的结果文件
     *
     * @param task      已开始的任务
     * @param startedAt 开始时刻，作为首次心跳
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private void runHandler(SysTask task, Instant startedAt) {
        // 1. 按任务声明选择执行身份，通过进度检查处理取消请求，并按发起人的语言翻译业务错误
        RunningTaskProgress progress = new RunningTaskProgress(task, startedAt);
        TaskOutcomeDTO outcome;
        try {
            TaskHandler handler = taskHandlerRegistry.require(TaskType.parse(task.getType()));
            var execution = sysTaskAssembler.toExecution(task);
            outcome = handler.runAsInitiator()
                ? executeAsInitiator(handler, execution, progress)
                : handler.handle(execution, progress);
        } catch (TaskCancelledException ex) {
            log.info("任务已取消或中断，处理器已停止: taskId={}", task.getId());
            return;
        } catch (TaskExecutionFailureException ex) {
            finish(task, progress, ex.outcome(), ex.errorCode());
            return;
        } catch (ImportRejectedException ex) {
            log.warn("任务导入被拒绝: taskId={}, type={}, reason={}", task.getId(), task.getType(), ex.getMessageKey());
            TaskExecutionFailureException failure = toTaskFailure(ex);
            finish(task, progress, failure.outcome(), failure.errorCode());
            return;
        } catch (BizException ex) {
            log.warn("任务执行失败: taskId={}, type={}, reason={}", task.getId(), task.getType(), ex.getMessageKey());
            TaskExecutionFailureException failure = toTaskFailure(ex);
            finish(task, progress, failure.outcome(), failure.errorCode());
            return;
        } catch (RuntimeException ex) {
            log.error("任务执行异常: taskId={}, type={}", task.getId(), task.getType(), ex);
            TaskExecutionFailureException failure = genericTaskFailure(ex);
            finish(task, progress, failure.outcome(), failure.errorCode());
            return;
        }

        // 2. 已随成品提交结束状态的任务直接返回，其余只允许从进行中写入结束状态
        if (progress.published || finish(task, progress, outcome, null) || task.getResultFileId() == null) {
            return;
        }

        // 3. 如果任务已取消或被判为中断，回收已登记的结果文件
        log.info("任务结束前已被取消，删除结果文件: taskId={}, fileId={}", task.getId(), task.getResultFileId());
        sysFileService.onBusinessRemoved(SystemFileTypes.TASK_RESULT, List.of(task.getId()));
    }

    /**
     * 绑定提交时的语言和时区，权限在执行前重新读取
     *
     * @param handler   业务处理器
     * @param execution 待执行任务
     * @param progress  进度与取消检查
     * @return {@link TaskOutcomeDTO} 按发起人身份得到的执行结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private TaskOutcomeDTO executeAsInitiator(TaskHandler handler, TaskExecutionDTO execution,
                                              RunningTaskProgress progress) {
        var payload = JsonUtils.toObjectMap(execution.payload());
        Locale initiatorLocale = LocaleUtils.parse(payload.get("locale") instanceof String text ? text : null);
        return I18nUtils.callWithLocale(initiatorLocale, () -> {
            try {
                progress.timeZone = Objects.toString(payload.get("timeZone"), null);
                progress.permission = handler.requiredPermission(execution);
                return progress.asInitiator(() -> handler.handle(execution, progress));
            } catch (TaskCancelledException ex) {
                throw ex;
            } catch (ImportRejectedException ex) {
                log.warn("任务导入被拒绝: taskId={}, type={}, reason={}", execution.id(), execution.type().key(),
                    ex.getMessageKey());
                throw toTaskFailure(ex);
            } catch (BizException ex) {
                log.warn("任务执行失败: taskId={}, type={}, reason={}", execution.id(), execution.type().key(),
                    ex.getMessageKey());
                throw toTaskFailure(ex);
            } catch (RuntimeException ex) {
                log.error("任务执行异常: taskId={}, type={}", execution.id(), execution.type().key(), ex);
                throw genericTaskFailure(ex);
            }
        });
    }

    /**
     * 写入结束状态、计数和结果，写入成功后推送变化，并按处理器声明写结束日志
     * <p>
     * 有失败原因或失败项时结束为失败，已成功的部分照常生效；结果带文件时从结束时刻起按保留时长计算到期时间
     *
     * @param task      进行中的任务
     * @param progress  已写入的进度
     * @param outcome   处理器返回的结果，失败时为空
     * @param errorCode 失败原因的 i18n 键，正常结束时为空
     * @return {@code boolean} 是否写入；任务已被取消或判为中断时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private boolean finish(SysTask task, RunningTaskProgress progress, TaskOutcomeDTO outcome, String errorCode) {
        // 1. 汇总任务结果，有失败原因或失败项时标为失败；只为指定保留时长的结果计算到期时间
        Instant now = Instant.now();
        task.setStatus(errorCode != null || progress.failed > 0 ? TaskStatus.FAILED : TaskStatus.SUCCEEDED);
        task.setSucceeded(progress.succeeded);
        task.setFailed(progress.failed);
        task.setResult(toJsonObject(outcome == null ? null : outcome.result()));
        task.setErrorCode(errorCode);
        task.setFinishedAt(now);
        if (outcome != null && outcome.resultFileId() != null) {
            task.setResultFileId(outcome.resultFileId());
        }
        if (outcome != null && outcome.retention() != null) {
            task.setExpiresAt(now.plus(outcome.retention()));
        }

        // 2. 只结束仍在进行中的任务，被取消或已结束时不覆盖
        if (!sysTaskRepository.finish(task)) {
            return false;
        }

        // 3. 写入成功后再推送状态并记录结束日志
        publishChanged(task);
        recordFinished(task);
        return true;
    }

    /**
     * 按处理器声明的内容写一条提交日志，关联任务的单据并附带任务 ID；处理器没有声明时不写
     *
     * @param task    已登记的任务
     * @param handler 任务类型的处理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private void recordSubmitted(SysTask task, TaskHandler handler) {
        recordOperationLog(task, handler.submitLogKey());
    }

    /**
     * 按处理器声明的内容写一条结束日志，关联任务的单据并附带任务 ID；处理器没有声明时不写
     *
     * @param task 已写入结束状态的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private void recordFinished(SysTask task) {
        recordOperationLog(task, taskHandlerRegistry.find(task.getType()).map(TaskHandler::finishLogKey).orElse(null));
    }

    /**
     * 写入关联任务单据并附带任务 ID 的操作日志，文案键为空时跳过
     *
     * @param task       后台任务
     * @param contentKey 操作日志文案键，为空时不写
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private void recordOperationLog(SysTask task, String contentKey) {
        if (contentKey == null) {
            return;
        }
        operationLog.execute(task.getBusinessId(), task.getBusinessNo())
            .extra(OperationLogRecorder.TASK_ID_KEY, String.valueOf(task.getId()))
            .record(contentKey);
    }

    /**
     * 把任务当前的状态和计数推送给发起人的在线会话，所在事务提交后才发出
     *
     * @param task 状态或计数已变化的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private void publishChanged(SysTask task) {
        eventPublisher.publishEvent(new SysTaskChangedEvent(task));
    }

    /**
     * 清理任务第一步：把没有心跳的进行中任务和迟迟未开始的等待任务改为失败
     *
     * @return {@code int} 判为中断的任务数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-30
     */
    public int failInterrupted() {
        Instant now = Instant.now();
        List<SysTask> interrupted = sysTaskRepository.failInterrupted(now.minus(INTERRUPT_AFTER), INTERRUPTED_ERROR, now);
        interrupted.forEach(this::publishChanged);
        return interrupted.size();
    }

    /**
     * 清理任务第二步：处理一批已到期的任务，单个任务失败不影响其他任务，下次执行时重试
     *
     * @param limit 本批最多处理的任务数
     * @return {@code int} 处理成功的任务数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-30
     */
    public int expireDue(int limit) {
        int expired = 0;
        for (SysTask task : sysTaskRepository.findExpired(Instant.now(), limit)) {
            try {
                BackgroundIdentity.runInWorkspace(JOB_NAME_PREFIX + task.getType(), task.getTenantId(),
                    () -> expire(task));
                expired++;
            } catch (RuntimeException ex) {
                log.error("任务到期处理失败，下次重试: taskId={}, type={}", task.getId(), task.getType(), ex);
            }
        }
        return expired;
    }

    /**
     * 处理一个到期任务：仍在进行的先改为失败，再执行类型自己的清理，删除结果文件，最后清空到期时间
     *
     * @param task 到期的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-30
     */
    private void expire(SysTask task) {
        Instant now = Instant.now();
        // 1. 到期仍未结束的任务不再等待，改为失败后再清理
        if (task.getStatus().isActive()) {
            sysTaskRepository.failActive(task.getId(), INTERRUPTED_ERROR, now);
        }

        // 2. 调用任务处理器执行到期清理，例如删除上传后未登记的对象
        taskHandlerRegistry.find(task.getType()).ifPresent(handler -> handler.expire(sysTaskAssembler.toExecution(task)));

        // 3. 结果文件逻辑删除，对象由文件清理任务删除
        if (task.getResultFileId() != null) {
            sysFileService.onBusinessRemoved(SystemFileTypes.TASK_RESULT, List.of(task.getId()));
        }
        sysTaskRepository.markExpired(task.getId(), now);

        // 4. 用户已清除的任务读不到，不用推送；其余按处理后的状态推送，任务入口随之收起下载按钮
        SysTask expired = sysTaskRepository.findById(task.getId());
        if (expired == null) {
            return;
        }

        publishChanged(expired);
    }


    /**
     * 组装任务详情，补齐类型、模板、用途、文件清单和错误明细
     *
     * @param task 任务
     * @return {@link SysTaskVO} 任务信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    SysTaskVO toVO(SysTask task) {
        if (task == null) {
            return null;
        }
        return toVOs(List.of(task)).getFirst();
    }

    /**
     * 按工作区批量读取本页任务的文件信息，同一批任务共用模板查询结果
     *
     * @param page 任务分页
     * @return {@link RPage} 补齐展示字段后的任务分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private RPage<SysTaskVO> toPageVO(RPage<SysTask> page) {
        if (ObjectUtils.isEmpty(page.data())) {
            return RPage.of(page.pageNo(), page.pageSize(), page.total(), List.of());
        }
        return RPage.of(page.pageNo(), page.pageSize(), page.total(), toVOs(page.data()));
    }

    /**
     * 先收集各工作区的文件 ID，批量读取文件后按任务原有顺序组装列表
     *
     * @param tasks 任务列表
     * @return {@link List} 任务展示对象清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private List<SysTaskVO> toVOs(List<SysTask> tasks) {
        if (ObjectUtils.isEmpty(tasks)) {
            return List.of();
        }
        // 1. 按租户汇总本页任务的源文件和结果文件 ID
        List<TaskViewInput> inputs = new ArrayList<>(tasks.size());
        Map<Long, Set<Long>> fileIdsByTenant = new HashMap<>();

        for (SysTask task : tasks) {
            SysTaskVO base = sysTaskAssembler.toVO(task, categoryOf(task.getType()));
            Map<String, Object> payload = JsonUtils.toObjectMap(task.getPayload());
            Long handlerSourceId = sourceFileIdOf(task);
            List<Long> sourceIds = extractSourceFileIds(payload, handlerSourceId);
            inputs.add(new TaskViewInput(task, base, payload, sourceIds, handlerSourceId != null));

            Set<Long> tenantFiles = fileIdsByTenant.computeIfAbsent(task.getTenantId(), _ -> new LinkedHashSet<>());
            if (task.getResultFileId() != null) {
                tenantFiles.add(task.getResultFileId());
            }
            tenantFiles.addAll(sourceIds);
            if (base.result() != null && supportsStructuredResultFiles(base.category())) {
                tenantFiles.addAll(extractResultFileIds(base.result()));
            }
        }

        // 2. 批量查询关联文件和模板，按原顺序组装任务列表
        Map<Long, SysFile> fileMap = loadTaskFiles(fileIdsByTenant);
        Map<TemplateCacheKey, Optional<SysFileTemplate>> templateCache = new HashMap<>();
        List<SysTaskVO> items = new ArrayList<>(tasks.size());
        for (TaskViewInput input : inputs) {
            items.add(buildTaskVO(input, fileMap, templateCache));
        }
        return items;
    }

    /**
     * 组装单条任务的详情
     *
     * @param input         已解析的任务及源文件信息
     * @param fileMap       预加载的关联文件映射
     * @param templateCache 模板本地缓存
     * @return {@link SysTaskVO} 补齐后的展示对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private SysTaskVO buildTaskVO(TaskViewInput input, Map<Long, SysFile> fileMap,
                                  Map<TemplateCacheKey, Optional<SysFileTemplate>> templateCache) {
        // 1. 从任务参数和结果快照中读取模板和语言信息
        SysTask task = input.task();
        SysTaskVO base = input.base();
        Map<String, Object> payload = input.payload();
        // 仅在提取显示字段时用空映射代替 null，接口仍返回 null
        Map<String, Object> result = Objects.requireNonNullElse(base.result(), Map.of());
        Map<String, Object> templatePayload = nestedMap(payload);

        String templateName = StringUtils.firstNonBlank(asString(payload.get("templateName")),
            asString(templatePayload.get("name")), asString(result.get("templateName")));
        String locale = StringUtils.firstNonBlank(asString(payload.get("locale")), asString(templatePayload.get("locale")));

        // 2. 缺少模板名称或语言时，按租户和模板 ID 查询模板
        SysFileTemplate template = null;
        if (StringUtils.isBlank(templateName) || StringUtils.isBlank(locale)) {
            Long templateId = ObjectUtils.getIfNull(asLong(payload.get("templateId")),
                () -> asLong(templatePayload.get("id")));
            template = findTemplate(task.getTenantId(), templateId, templateCache);
        }
        if (template != null) {
            templateName = StringUtils.firstNonBlank(templateName, template.getName());
            locale = StringUtils.firstNonBlank(locale, template.getLocale(),
                asString(JsonUtils.toObjectMap(template.getConfig()).get("locale")));
        }

        // 3. 整理导入用途、源文件、成品文件、错误明细和下载权限
        String purposeName = StringUtils.firstNonBlank(asString(result.get("purposeName")), asString(payload.get("purposeName")),
            translatePurpose(task, payload));
        String remark = StringUtils.firstNonBlank(asString(payload.get("remark")), asString(result.get("remark")));
        List<FileFormat> formats = extractFormats(payload, result);
        String title = StringUtils.firstNonBlank(templateName, asString(payload.get("title")), asString(result.get("title")),
            base.typeName());

        List<TaskSourceFileDTO> sourceFiles = buildSourceFiles(task, input.sourceIds(), fileMap);
        List<TaskResultFileDTO> resultFiles = buildResultFiles(task, base.category(), result, fileMap);
        String errorMessage = asString(result.get("errorMessage"));
        // 中断等只有错误码的记录没有执行时的文案
        if (StringUtils.isBlank(errorMessage) && task.getErrorCode() != null) {
            errorMessage = I18nUtils.getMessageOrDefault(task.getErrorCode(), task.getErrorCode());
        }
        List<TaskErrorDTO> errors = buildErrors(result, errorMessage);

        boolean hasSourceFile = input.handlerHasSource() || !sourceFiles.isEmpty();
        boolean hasResultFile = task.getStatus() != TaskStatus.EXPIRED
            && (task.getResultFileId() != null || !resultFiles.isEmpty());
        Instant expiresAt = task.getExpiresAt();
        boolean notExpired = task.getStatus() != TaskStatus.EXPIRED
            && (expiresAt == null || expiresAt.isAfter(Instant.now()));
        boolean downloadAccess = hasDownloadAccess(task);
        boolean canDownloadResult = hasResultFile && notExpired && downloadAccess;
        boolean canDownloadSource = hasSourceFile && !sourceFiles.isEmpty() && downloadAccess;

        return base.toBuilder()
            .title(title)
            .templateName(templateName)
            .purposeName(purposeName)
            .remark(remark)
            .locale(locale)
            .formats(formats)
            .sourceFiles(sourceFiles)
            .resultFiles(resultFiles)
            .errors(errors)
            .hasResultFile(hasResultFile)
            .hasSourceFile(hasSourceFile)
            .canDownloadResult(canDownloadResult)
            .canDownloadSource(canDownloadSource)
            .errorMessage(errorMessage)
            .build();
    }

    /**
     * 校验操作日志的访问权限，并确认关联任务和日志属于同一工作区
     *
     * @param operationId 操作日志 ID
     * @return {@link SysTask} 对应的后台任务
     * @throws BizException 未关联任务或当前用户无权读取时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private SysTask requireOperationTask(UUID operationId) {
        if (operationId == null) {
            throw BizException.i18n("task.not-found");
        }
        LogOperationTaskApi api = logOperationTaskApiProvider.getIfAvailable();
        if (api == null) {
            throw BizException.i18n("task.not-found");
        }
        OperationTaskAccessDTO access = api.getTaskAccess(operationId)
            .orElseThrow(() -> BizException.i18n("task.not-found"));
        if (!access.accessible()) {
            throw BizException.i18n("task.not-found");
        }
        SysTask task = sysTaskRepository.findById(access.taskId());
        if (task == null || !Objects.equals(task.getTenantId(), access.tenantId())) {
            throw BizException.i18n("task.not-found");
        }
        return task;
    }

    /**
     * 校验任务结果文件是否仍在保留期内
     *
     * @param task 任务实体
     * @throws BizException 结果文件已过期时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void ensureResultNotExpired(SysTask task) {
        Instant expiresAt = task.getExpiresAt();
        boolean expired = task.getStatus() == TaskStatus.EXPIRED
            || (expiresAt != null && !expiresAt.isAfter(Instant.now()));
        if (expired) {
            throw BizException.i18n("task.result.expired");
        }
    }

    /**
     * 优先下载主结果文件，没有主文件时取第一个分包
     *
     * @param task 任务实体
     * @return {@link Long} 文件 ID
     * @throws BizException 任务尚无可下载的结果时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Long firstResultFileId(SysTask task) {
        return Objects.requireNonNullElseGet(task.getResultFileId(), () -> resultFileIdAt(task, 0));
    }

    /**
     * 按下标查找结果文件，单个成品或附件打包任务可用下标 0 读取主结果文件
     *
     * @param task  任务实体
     * @param index 下标，从 0 开始
     * @return {@link Long} 对应的结果文件 ID
     * @throws BizException 下标越界或无对应成品文件时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Long resultFileIdAt(SysTask task, int index) {
        if (index < 0) {
            throw BizException.i18n("task.result.unavailable");
        }
        if (supportsStructuredResultFiles(categoryOf(task.getType()))) {
            List<Long> ids = extractResultFileIds(JsonUtils.toObjectMap(task.getResult()));
            if (!ids.isEmpty()) {
                if (index >= ids.size()) {
                    throw BizException.i18n("task.result.unavailable");
                }
                return ids.get(index);
            }
        }
        if (index == 0 && task.getResultFileId() != null) {
            return task.getResultFileId();
        }
        throw BizException.i18n("task.result.unavailable");
    }

    /**
     * 优先使用处理器登记的原件 ID，否则取任务参数中的第一个源文件 ID
     *
     * @param task 任务实体
     * @return {@link Long} 源文件 ID，无原件时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private Long primarySourceFileId(SysTask task) {
        Long handlerSourceId = sourceFileIdOf(task);
        if (handlerSourceId != null) {
            return handlerSourceId;
        }
        List<Long> sourceIds = extractSourceFileIds(JsonUtils.toObjectMap(task.getPayload()), null);
        return Iterables.getFirst(sourceIds, null);
    }

    /**
     * 检查当前用户是否满足任务处理器要求的下载权限与数据范围，不满足时返回 false
     *
     * @param task 任务实体
     * @return {@code boolean} 有权下载时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private boolean hasDownloadAccess(SysTask task) {
        Optional<TaskHandler> handlerOpt = taskHandlerRegistry.find(task.getType())
            .filter(TaskHandler::runAsInitiator);
        if (handlerOpt.isEmpty()) {
            return true;
        }
        TaskHandler handler = handlerOpt.get();
        var execution = sysTaskAssembler.toExecution(task);
        try {
            String permission = handler.requiredPermission(execution);
            if (StringUtils.isNotBlank(permission) && !StpUtil.hasPermission(permission)) {
                return false;
            }
            handler.checkResultAccess(execution);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /**
     * 按工作区批量读取任务文件，不应用单据的数据范围过滤，组装时再核对每个文件的归属
     *
     * @param fileIdsByTenant 按租户分组的文件 ID 集合
     * @return {@link Map} 文件 ID 到文件实体的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private Map<Long, SysFile> loadTaskFiles(Map<Long, Set<Long>> fileIdsByTenant) {
        Map<Long, SysFile> result = new HashMap<>();
        for (Map.Entry<Long, Set<Long>> entry : fileIdsByTenant.entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }
            Long tenantId = entry.getKey();
            List<Long> ids = List.copyOf(entry.getValue());
            Map<Long, SysFile> loaded = DataScopeContextHolder.callUnscoped(
                () -> sysFileService.getInternalFileMap(ids, tenantId));
            if (ObjectUtils.isNotEmpty(loaded)) {
                result.putAll(loaded);
            }
        }
        return result;
    }

    /**
     * 同一批任务按工作区和模板 ID 缓存查询结果，租户找不到模板时再查平台
     *
     * @param tenantId      工作区租户，平台为空
     * @param templateId    模板 ID
     * @param templateCache 批次缓存
     * @return {@link SysFileTemplate} 模板实体，未找到时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private SysFileTemplate findTemplate(Long tenantId, Long templateId,
                                         Map<TemplateCacheKey, Optional<SysFileTemplate>> templateCache) {
        if (templateId == null) {
            return null;
        }
        TemplateCacheKey key = new TemplateCacheKey(tenantId, templateId);
        Optional<SysFileTemplate> cached = templateCache.computeIfAbsent(key, cacheKey -> {
            SysFileTemplate found = sysFileTemplateRepository.findById(cacheKey.tenantId(), cacheKey.templateId());
            if (found == null && cacheKey.tenantId() != null) {
                found = sysFileTemplateRepository.findById(null, cacheKey.templateId());
            }
            return Optional.ofNullable(found);
        });
        return cached.orElse(null);
    }

    /**
     * 翻译导入任务的用途名称
     *
     * @param task    任务实体
     * @param payload 任务输入映射
     * @return {@link String} 翻译后的用途名称，无用途配置时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private String translatePurpose(SysTask task, Map<String, Object> payload) {
        String purposeCode = asString(payload.get("purpose"));
        if (StringUtils.isBlank(purposeCode)) {
            return null;
        }
        String module = StringUtils.firstNonBlank(asString(payload.get("businessModule")), task.getBusinessModule());
        String type = StringUtils.firstNonBlank(asString(payload.get("businessType")), task.getBusinessType());
        if (StringUtils.isBlank(module) || StringUtils.isBlank(type)) {
            return null;
        }
        Optional<ImportPurpose> purpose = importerRegistry.findPurpose(module, type, purposeCode);
        return purpose.map(item -> I18nUtils.getMessageOrDefault(item.nameKey(), item.nameKey())).orElse(null);
    }

    /**
     * 汇总任务源文件，兼容多文件任务的 sourceIds 和旧版单文件任务的 sourceId
     *
     * @param task    任务实体
     * @param ids     与任务关联的源文件 ID
     * @param fileMap 预加载文件映射
     * @return {@link List} 源文件清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private List<TaskSourceFileDTO> buildSourceFiles(SysTask task, List<Long> ids, Map<Long, SysFile> fileMap) {
        if (ids.isEmpty()) {
            return List.of();
        }
        List<TaskSourceFileDTO> files = new ArrayList<>();
        for (Long fileId : ids) {
            SysFile file = fileMap.get(fileId);
            if (isOwnedTaskFile(file, task)) {
                files.add(sysTaskAssembler.toSourceFile(file));
            }
        }
        return List.copyOf(files);
    }

    /**
     * 优先使用 {@code result.files}，旧任务只有主结果文件时将其作为唯一一项
     *
     * @param task     任务实体
     * @param category 任务分类
     * @param result   任务结果映射
     * @param fileMap  预加载文件映射
     * @return {@link List} 成品文件清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private List<TaskResultFileDTO> buildResultFiles(SysTask task, String category, Map<String, Object> result,
                                                     Map<Long, SysFile> fileMap) {
        if (task.getStatus() == TaskStatus.EXPIRED) {
            return List.of();
        }
        // 1. 从 result.files 中筛选属于本任务的成品文件
        List<TaskResultFileDTO> items = new ArrayList<>();
        if (supportsStructuredResultFiles(category) && result.get("files") instanceof Collection<?> rawFiles) {
            for (Object entry : rawFiles) {
                if (!(entry instanceof Map<?, ?> map)) {
                    continue;
                }
                Long fileId = asLong(map.get("fileId"));
                if (fileId == null) {
                    continue;
                }
                SysFile file = fileMap.get(fileId);
                if (file != null && !isOwnedTaskFile(file, task)) {
                    continue;
                }
                String name = StringUtils.firstNonBlank(asString(map.get("name")), file != null ? file.getOriginalName() : null);
                Long size = firstPositiveLong(asLong(map.get("size")), file != null ? file.getSizeBytes() : null);
                String range = asString(map.get("range"));
                items.add(TaskResultFileDTO.builder()
                    .fileId(fileId)
                    .name(name)
                    .size(Objects.requireNonNullElse(size, 0L))
                    .range(range)
                    .build());
            }
        }
        if (!items.isEmpty()) {
            return List.copyOf(items);
        }
        // 2. 文件列表为空时读取主结果文件，并补齐文件名和大小
        if (task.getResultFileId() == null) {
            return List.of();
        }
        SysFile primary = fileMap.get(task.getResultFileId());
        if (primary != null && !isOwnedTaskFile(primary, task)) {
            return List.of();
        }
        String name = StringUtils.firstNonBlank(asString(result.get("fileName")), asString(result.get("name")),
            primary != null ? primary.getOriginalName() : null);
        Long size = firstPositiveLong(asLong(result.get("fileSize")), primary != null ? primary.getSizeBytes() : null);
        String range = asString(result.get("range"));
        return List.of(TaskResultFileDTO.builder()
            .fileId(task.getResultFileId())
            .name(name)
            .size(Objects.requireNonNullElse(size, 0L))
            .range(range)
            .build());
    }

    /**
     * 先收集行级错误和文件错误，二者都为空时才显示整个任务的失败原因
     *
     * @param result       任务结果映射
     * @param errorMessage 翻译后的整体失败原因
     * @return {@link List} 归并后的错误列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<TaskErrorDTO> buildErrors(Map<String, Object> result, String errorMessage) {
        List<TaskErrorDTO> errors = new ArrayList<>();
        collectErrors(result.get("errors"), false, errors);
        collectErrors(result.get("files"), true, errors);
        if (errors.isEmpty() && StringUtils.isNotBlank(errorMessage)) {
            errors.add(TaskErrorDTO.builder().reason(errorMessage).build());
        }
        return List.copyOf(errors);
    }

    /**
     * 将任务结果中的错误明细追加到列表
     *
     * @param rawEntries   原始错误或文件集合节点
     * @param fallbackName 缺少 file 字段时是否读取 name 字段
     * @param target       目标错误列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void collectErrors(Object rawEntries, boolean fallbackName, List<TaskErrorDTO> target) {
        if (!(rawEntries instanceof Collection<?> entries)) {
            return;
        }
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> map)) {
                continue;
            }
            String reason = asString(map.get("reason"));
            if (StringUtils.isBlank(reason)) {
                continue;
            }
            String file = asString(map.get("file"));
            if (fallbackName) {
                file = StringUtils.firstNonBlank(file, asString(map.get("name")));
            }
            target.add(TaskErrorDTO.builder()
                .row(asInteger(map.get("row")))
                .page(asInteger(map.get("page")))
                .file(file)
                .reason(reason)
                .build());
        }
    }

    /**
     * 核对文件所属的任务和工作区，防止误读其他任务的文件
     *
     * @param file 文件实体
     * @param task 任务实体
     * @return {@code boolean} 属于该任务时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean isOwnedTaskFile(SysFile file, SysTask task) {
        if (file == null || !Objects.equals(file.getTenantId(), task.getTenantId())) {
            return false;
        }
        var fileType = SystemFileTypes.TASK_RESULT;
        return file.isAttachedTo(fileType.module(), fileType.type(), task.getId());
    }

    /**
     * 从任务输入或结果中提取导出格式清单
     *
     * @param payload 任务输入映射
     * @param result  任务结果映射
     * @return {@link List} 格式枚举清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<FileFormat> extractFormats(Map<String, Object> payload, Map<String, Object> result) {
        Set<FileFormat> formats = new LinkedHashSet<>();
        if (payload.get("formats") instanceof Collection<?> rawFormats) {
            for (Object item : rawFormats) {
                FileFormat parsed = parseFileFormat(item);
                if (parsed != null) {
                    formats.add(parsed);
                }
            }
        }
        if (formats.isEmpty()) {
            FileFormat single = ObjectUtils.getIfNull(parseFileFormat(payload.get("fileFormat")),
                () -> ObjectUtils.getIfNull(parseFileFormat(payload.get("format")),
                    () -> parseFileFormat(result.get("format"))));
            if (single != null) {
                formats.add(single);
            }
        }
        return List.copyOf(formats);
    }

    /**
     * 解析单个文件格式枚举，未知字符串返回 null
     *
     * @param value 原始格式值
     * @return {@link FileFormat} 格式枚举或 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static FileFormat parseFileFormat(Object value) {
        String text = asString(value);
        if (StringUtils.isBlank(text)) {
            return null;
        }
        try {
            return FileFormat.valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * 按原顺序提取任务的源文件 ID 并去重
     *
     * @param payload         任务输入映射
     * @param handlerSourceId 处理器登记的原件 ID
     * @return {@link List} 去重后的文件 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<Long> extractSourceFileIds(Map<String, Object> payload, Long handlerSourceId) {
        Set<Long> ids = new LinkedHashSet<>();
        if (payload.get("sourceIds") instanceof Collection<?> rawIds) {
            for (Object item : rawIds) {
                Long id = asLong(item);
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        Long single = asLong(payload.get("sourceId"));
        if (single != null) {
            ids.add(single);
        }
        if (handlerSourceId != null) {
            ids.add(handlerSourceId);
        }
        return List.copyOf(ids);
    }

    /**
     * 从结构化结果 files 数组中提取成品文件 ID 列表
     *
     * @param result 任务结果映射
     * @return {@link List} 成品文件 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<Long> extractResultFileIds(Map<String, Object> result) {
        if (!(result.get("files") instanceof Collection<?> rawFiles)) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (Object entry : rawFiles) {
            if (entry instanceof Map<?, ?> map) {
                Long fileId = asLong(map.get("fileId"));
                if (fileId != null) {
                    ids.add(fileId);
                }
            }
        }
        return List.copyOf(ids);
    }

    /**
     * 根据任务类型确定列表中显示和筛选的分类
     *
     * @param type 任务类型键
     * @return {@link String} 分类编码，未纳入四类时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static String categoryOf(String type) {
        if (StringUtils.isBlank(type)) {
            return null;
        }
        if (IMPORT_TYPE.equals(type)) {
            return CATEGORY_IMPORT;
        }
        if (EXPORT_TYPE.equals(type)) {
            return CATEGORY_DOCUMENT;
        }
        if (EXPORT_DATA_TYPE.equals(type)) {
            return CATEGORY_DATASET;
        }
        if (FILE_UPLOAD_TYPE.equals(type) || FILE_ZIP_TYPE.equals(type)) {
            return CATEGORY_ATTACHMENT;
        }
        return null;
    }

    /**
     * 将分类编码展开为对应的任务类型键列表，ALL 或空白时不限制类型
     *
     * @param category 分类筛选条件
     * @return {@link List} 任务类型键列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<String> typesOfCategory(String category) {
        if (StringUtils.isBlank(category) || CATEGORY_ALL.equalsIgnoreCase(category)) {
            return List.of();
        }
        return switch (category.toUpperCase(Locale.ROOT)) {
            case CATEGORY_IMPORT -> List.of(IMPORT_TYPE);
            case CATEGORY_DOCUMENT -> List.of(EXPORT_TYPE);
            case CATEGORY_DATASET -> List.of(EXPORT_DATA_TYPE);
            case CATEGORY_ATTACHMENT -> List.of(FILE_UPLOAD_TYPE, FILE_ZIP_TYPE);
            default -> List.of();
        };
    }

    /**
     * 判断该任务分类是否在 result.files 中记录可下载成品清单
     *
     * @param category 分类编码
     * @return {@code boolean} 导入和导出分类返回 true，附件或未分类返回 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean supportsStructuredResultFiles(String category) {
        return CATEGORY_IMPORT.equals(category)
            || CATEGORY_DOCUMENT.equals(category)
            || CATEGORY_DATASET.equals(category);
    }

    /**
     * 按当前线程的语言翻译业务异常，保存任务失败原因
     *
     * @param ex 业务异常
     * @return {@link TaskExecutionFailureException} 包含失败码和本地化文案的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static TaskExecutionFailureException toTaskFailure(BizException ex) {
        String errorCode = StringUtils.defaultIfBlank(ex.getMessageKey(), FAILED_ERROR);
        String message = I18nUtils.getMessage(ex);
        Map<String, Object> result = StringUtils.isNotBlank(message) ? Map.of("errorMessage", message) : Map.of();
        return new TaskExecutionFailureException(errorCode, TaskOutcomeDTO.builder().result(result).build(), ex);
    }

    /**
     * 按当前线程的语言翻译导入被拒的原因，保留错误明细
     *
     * @param ex 导入拒绝异常
     * @return {@link TaskExecutionFailureException} 包含失败码、文案与明细的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private TaskExecutionFailureException toTaskFailure(ImportRejectedException ex) {
        String errorCode = StringUtils.defaultIfBlank(ex.getMessageKey(), FAILED_ERROR);
        String message = I18nUtils.getMessageOrDefault(
            errorCode, ex.getMessageArgs(), errorCode, LocaleContextHolder.getLocale());
        Map<String, Object> result = new LinkedHashMap<>();
        if (StringUtils.isNotBlank(message)) {
            result.put("errorMessage", message);
        }
        if (ObjectUtils.isNotEmpty(ex.getErrors())) {
            result.put("errors", ex.getErrors().stream().map(sysTaskAssembler::toTaskError).toList());
        }
        return new TaskExecutionFailureException(errorCode, TaskOutcomeDTO.builder().result(result).build(), ex);
    }

    /**
     * 未知异常只返回通用失败原因，避免向用户暴露堆栈或原始异常消息
     *
     * @param ex 原始运行时异常
     * @return {@link TaskExecutionFailureException} 仅含通用提示的失败快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static TaskExecutionFailureException genericTaskFailure(RuntimeException ex) {
        String message = I18nUtils.getMessageOrDefault(FAILED_ERROR, FAILED_ERROR);
        Map<String, Object> result = StringUtils.isNotBlank(message) ? Map.of("errorMessage", message) : Map.of();
        return new TaskExecutionFailureException(FAILED_ERROR, TaskOutcomeDTO.builder().result(result).build(), ex);
    }

    /**
     * 读取嵌套映射节点，非映射或空时返回空映射
     *
     * @param parent 外层映射
     * @return {@link Map} 嵌套映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> nestedMap(Map<String, Object> parent) {
        Object value = parent.get("template");
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return Map.of();
    }

    /**
     * 将值转成字符串并去掉首尾空白，结果为空时返回 null
     *
     * @param value 动态值
     * @return {@link String} 非空白文本或 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static String asString(Object value) {
        if (value == null) {
            return null;
        }
        String text = Objects.toString(value, null);
        return StringUtils.isBlank(text) ? null : text.trim();
    }

    /**
     * 将值转为长整数，格式无效时返回 null
     *
     * @param value 动态值
     * @return {@link Long} 长整数或 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        String text = asString(value);
        if (text == null) {
            return null;
        }
        try {
            return Long.valueOf(text);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 将值转为整数，格式无效时返回 null
     *
     * @param value 动态值
     * @return {@link Integer} 整数或 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Integer asInteger(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        String text = asString(value);
        if (text == null) {
            return null;
        }
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 优先使用大于 0 的文件大小，否则尝试备选值
     *
     * @param preferred 首选文件大小
     * @param fallback  备选文件大小
     * @return {@link Long} 文件大小或 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Long firstPositiveLong(Long preferred, Long fallback) {
        if (preferred != null && preferred > 0) {
            return preferred;
        }
        return ObjectUtils.getIfNull(fallback, preferred);
    }

    /**
     * 保存批量查询文件前已解析的任务信息，便于按原顺序补齐文件和模板信息
     *
     * @param task             任务实体
     * @param base             任务基本信息，已解析任务结果并翻译类型和失败原因
     * @param payload          任务输入
     * @param sourceIds        去重后的源文件 ID
     * @param handlerHasSource 处理器是否登记了原件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record TaskViewInput(SysTask task, SysTaskVO base, Map<String, Object> payload,
                                 List<Long> sourceIds, boolean handlerHasSource) {
    }

    /**
     * 同一批任务按工作区和模板 ID 缓存模板查询结果
     *
     * @param tenantId   工作区租户，平台为空
     * @param templateId 模板 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record TemplateCacheKey(Long tenantId, Long templateId) {
    }

    /**
     * 在发起人的语言环境下翻译失败原因，退出该上下文后仍可使用译文
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static final class TaskExecutionFailureException extends RuntimeException {

        @Serial
        private static final long serialVersionUID = 8192736450192837465L;

        /**
         * 失败原因键
         */
        private final String errorCode;

        /**
         * 包含本地化错误信息的任务结果
         */
        private final transient TaskOutcomeDTO outcome;

        /**
         * 保存任务失败原因、错误明细和原始异常
         *
         * @param errorCode 失败原因键
         * @param outcome   失败输出
         * @param cause     原始异常
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        private TaskExecutionFailureException(String errorCode, TaskOutcomeDTO outcome, Throwable cause) {
            super(errorCode, cause);
            this.errorCode = errorCode;
            this.outcome = outcome;
        }

        /**
         * 读取失败原因键
         *
         * @return {@link String} 失败原因键
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        private String errorCode() {
            return errorCode;
        }

        /**
         * 读取任务结果，其中的错误信息已按当前语言翻译
         *
         * @return {@link TaskOutcomeDTO} 任务结果输出
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        private TaskOutcomeDTO outcome() {
            return outcome;
        }
    }

    /**
     * 组装待登记的任务，发起人和租户取当前上下文，业务字段检查列长度
     *
     * @param dto       任务类型、关联单据、总数和输入
     * @param status    初始状态
     * @param expiresAt 到期时间，可为空
     * @return {@link SysTask} 待登记的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static SysTask newTask(TaskSubmitCommandDTO dto, TaskStatus status, Instant expiresAt) {
        UserContext user = UserContextHolder.require();
        Instant now = Instant.now();
        boolean running = status == TaskStatus.RUNNING;
        Instant runningSince = running ? now : null;
        return SysTask.builder()
            .type(dto.type().key())
            .status(status)
            .businessModule(checkLength(dto.businessModule(), MODULE_MAX_LENGTH))
            .businessType(checkLength(dto.businessType(), TYPE_MAX_LENGTH))
            .businessId(dto.businessId())
            .businessNo(StringUtils.truncate(StringUtils.trimToNull(dto.businessNo()), BUSINESS_NO_MAX_LENGTH))
            .total(Math.max(dto.total(), 0))
            .succeeded(0)
            .failed(0)
            .payload(toJsonObject(dto.payload()))
            .result(toJsonObject(null))
            .expiresAt(expiresAt)
            .startedAt(runningSince)
            .heartbeatAt(runningSince)
            .tenantId(UserContextHolder.tenantId())
            .createdAt(now)
            .createdBy(user.userId())
            .createdByName(user.realName())
            .version(0)
            .deleted(FlagUtils.toValue(false))
            .build();
    }

    /**
     * 去掉业务字段的首尾空白并检查列长度，超长属于调用方的编码错误，直接抛出
     *
     * @param value     字段值，可为空
     * @param maxLength 列长度
     * @return {@link String} 去掉首尾空白后的值，空白时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static String checkLength(String value, int maxLength) {
        String trimmed = StringUtils.trimToNull(value);
        if (StringUtils.length(trimmed) > maxLength) {
            throw new IllegalArgumentException("任务业务字段超过列长度");
        }
        return trimmed;
    }

    /**
     * 序列化为 JSON 对象文本，空值写成空对象
     *
     * @param value 待序列化的值
     * @return {@link String} JSON 对象文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static String toJsonObject(Object value) {
        return (value == null ? JsonUtils.newObjectNode() : JsonUtils.requireObjectNode(value)).toString();
    }

    /**
     * 后台执行的进度入口：每次写入带进行中条件，未更新任何记录时抛出取消异常；心跳和进度推送都按最短间隔合并
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private final class RunningTaskProgress implements TaskProgress {

        /**
         * 执行中的任务，推送进度时带上最新计数
         */
        private final SysTask task;

        /**
         * 任务 ID
         */
        private final Long taskId;

        /**
         * 最近一次写入心跳的时刻
         */
        private Instant lastHeartbeat;

        /**
         * 最近一次推送进度的时刻
         */
        private Instant lastPushed;

        /**
         * 最近写入的成功数
         */
        private int succeeded;

        /**
         * 最近写入的失败数
         */
        private int failed;

        /**
         * 此次业务执行所需权限
         */
        private String permission;

        /**
         * 发起任务时选用的工作区时区
         */
        private String timeZone;

        /**
         * 处理器已提交文件登记和任务结束状态
         */
        private boolean published;

        /**
         * 绑定任务
         *
         * @param task      执行中的任务
         * @param startedAt 开始时刻，作为首次心跳和首次推送
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-23
         */
        private RunningTaskProgress(SysTask task, Instant startedAt) {
            this.task = task;
            this.taskId = task.getId();
            this.lastHeartbeat = startedAt;
            this.lastPushed = startedAt;
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-23
         */
        @Override
        public <T> T asInitiator(Supplier<T> action) {
            var initiator = DataScopeContextHolder.callUnscoped(
                () -> sysAuthService.getTaskInitiator(task.getCreatedBy(), permission));
            var user = initiator.user();
            var effectiveUser = user.withTimeZone(Objects.requireNonNullElse(timeZone, user.timeZone()));
            return BackgroundIdentity.callAsInitiator(effectiveUser, initiator.permissions(), action);
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-23
         */
        @Override
        public TaskOutcomeDTO publish(Supplier<TaskOutcomeDTO> product) {
            var outcome = transactionTemplate.execute(_ -> {
                // 1. 锁定任务记录后检查是否仍在进行，避免与取消操作同时修改同一条任务
                var current = sysTaskRepository.findForUpdate(taskId);
                if (current == null || current.getStatus() != TaskStatus.RUNNING) {
                    throw new TaskCancelledException(taskId);
                }

                // 2. 按当前权限登记文件并结束任务，任一步失败都会回滚本次数据库写入
                var ready = asInitiator(product);
                if (!finish(task, this, ready, null)) {
                    throw new TaskCancelledException(taskId);
                }
                return ready;
            });

            // 3. 提交后记住结果，处理器返回时无需再次写入结束状态
            published = true;
            return outcome;
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-23
         */
        @Override
        public void update(int succeededCount, int failedCount) {
            // 1. 只更新仍在进行中的任务，未写入时停止当前处理
            Instant now = Instant.now();
            if (!sysTaskRepository.updateProgress(taskId, succeededCount, failedCount, now)) {
                throw new TaskCancelledException(taskId);
            }

            // 2. 写入成功后同步本地计数和心跳时间
            succeeded = succeededCount;
            failed = failedCount;
            lastHeartbeat = now;

            // 3. 达到最短间隔后再推送，避免频繁发送进度通知
            if (Duration.between(lastPushed, now).compareTo(PROGRESS_PUSH_INTERVAL) >= 0) {
                task.setSucceeded(succeededCount);
                task.setFailed(failedCount);
                publishChanged(task);
                lastPushed = now;
            }
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-23
         */
        @Override
        public void heartbeat() {
            Instant now = Instant.now();
            if (Duration.between(lastHeartbeat, now).compareTo(HEARTBEAT_INTERVAL) < 0) {
                return;
            }
            if (!sysTaskRepository.touchHeartbeat(taskId, null, now)) {
                throw new TaskCancelledException(taskId);
            }
            lastHeartbeat = now;
        }
    }
}
