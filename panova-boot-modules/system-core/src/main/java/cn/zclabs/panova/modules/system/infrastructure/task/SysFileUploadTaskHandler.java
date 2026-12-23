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

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.FileUploadMode;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskPreparationDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskHandler;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.*;
import cn.zclabs.panova.modules.system.application.guard.FileAccessGuard;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileUploadPrepareVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.constants.SystemTaskTypes;
import cn.zclabs.panova.plugins.file.storage.api.dto.StoredFileObjectDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 浏览器文件上传处理器，登记前校验单据写权限、附件类型及文件
 * 到期清理直传未登记对象，已登记文件不受影响
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SysFileUploadTaskHandler implements TaskHandler {

    /**
     * 上传任务的有效期，到期后由清理任务删除未登记的对象
     */
    private static final Duration UPLOAD_TASK_TTL = Duration.ofHours(2);

    /**
     * 核对登记时间的余量，覆盖多节点之间的时钟偏差
     */
    private static final Duration CLOCK_SKEW = Duration.ofMinutes(10);

    private final SysFileService sysFileService;

    private final SysFileAssembler sysFileAssembler;

    private final FileAccessGuard fileAccessGuard;

    private final OperationLogRecorder operationLog;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public TaskType type() {
        return SystemTaskTypes.FILE_UPLOAD;
    }

    /**
     * 准备一批上传：检查单据写权限和附件类型，逐个检查文件；直传时生成对象键和预签名地址，地址只返回浏览器
     *
     * @param request 关联单据，请求内容为 {@link SysFileUploadPrepareDTO}
     * @return {@link TaskPreparationDTO} 要登记的任务和返回浏览器的 {@link SysFileUploadPrepareVO}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public TaskPreparationDTO prepareBrowser(TaskSubmitCommandDTO request) {
        SysFileUploadPrepareDTO dto = (SysFileUploadPrepareDTO) request.payload();

        // 1. 检查单据写权限和附件类型
        SysFileOwnerDTO owner = sysFileAssembler.toOwner(request);
        String category = fileAccessGuard.checkCategory(fileAccessGuard.checkWrite(owner), dto.getCategory());

        // 2. 逐个检查文件，直传时生成对象键和预签名地址
        SysFileUploadPreparationDTO preparation = DataScopeContextHolder.callUnscoped(
            () -> sysFileService.prepareUploads(dto.getFiles(), request.businessNo(), category));
        SysFileUploadPayloadDTO payload = preparation.payload();

        // 3. 任务输入只记对象键；没有合格文件时由任务服务登记后直接结束
        return TaskPreparationDTO.builder()
            .task(request.toBuilder().total(payload.items().size()).payload(payload).build())
            .expiresAt(Instant.now().plus(UPLOAD_TASK_TTL))
            .executable(preparation.hasAccepted())
            .response(taskId -> SysFileUploadPrepareVO.builder()
                .taskId(taskId)
                .mode(payload.mode())
                .expiresAt(preparation.expiresAt())
                .files(preparation.files())
                .build())
            .build();
    }

    /**
     * 后端接收方式登记一个文件：序号须在准备阶段合格，按任务关联的单据和附件类型上传，并写附件上传日志
     *
     * @param task  进行中的上传任务
     * @param index 文件的批内序号
     * @param name  原始文件名
     * @param input 原件流，由调用方关闭
     * @return {@link SysFileTaskResultDTO.File} 记入任务的文件结果
     * @throws BizException 序号不在准备阶段的合格文件中时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public Object receive(TaskExecutionDTO task, int index, String name, InputStream input) {
        SysFileUploadPayloadDTO payload = task.payloadAs(SysFileUploadPayloadDTO.class);
        if (payload.items().stream().noneMatch(item -> item.index() == index && item.accepted())) {
            log.warn("上传任务不能接收该文件: taskId={}, index={}", task.id(), index);
            throw BizException.i18n("file.upload.task-invalid");
        }
        SysFileUploadDTO dto = sysFileAssembler.toUploadOwner(task, payload.category()).toBuilder().name(name).build();
        SysFileVO file = sysFileService.upload(dto, input);
        return sysFileAssembler.toUploadedFile(index, file);
    }

    /**
     * 确认一批上传：直传的文件逐个核对对象后登记，不通过的尝试删除对象，登记成功的写一条附件上传日志；
     * 后端接收的文件已在上传时登记并写日志，这里只汇总
     *
     * @param task     已锁定的上传任务
     * @param progress 写入最终计数
     * @return {@link SysFileTaskResultDTO} 逐个文件的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public Object complete(TaskExecutionDTO task, TaskProgress progress) {
        // 1. 按任务关联的单据重新检查写权限
        fileAccessGuard.checkWrite(sysFileAssembler.toOwner(task));
        SysFileUploadPayloadDTO payload = task.payloadAs(SysFileUploadPayloadDTO.class);

        // 2. 逐个确定结果，直传的核对后登记，后端接收的取上传时记下的结果
        List<SysFileTaskResultDTO.File> files = payload.mode() == FileUploadMode.PRESIGNED_PUT
            ? registerDirectUploads(task, payload)
            : collectServerUploads(task, payload);

        // 3. 整批处理完后写入计数，有失败项时任务结束为失败；确认在锁定任务行的事务中执行，逐个写入的进度提交前看不到，所以只写一次
        int succeeded = (int) files.stream().filter(file -> file.fileId() != null).count();
        progress.update(succeeded, files.size() - succeeded);
        return SysFileTaskResultDTO.builder().files(files).build();
    }

    /**
     * 登记一批直传的文件，单个文件核对失败不影响其他文件
     *
     * @param task    已锁定的上传任务
     * @param payload 任务输入
     * @return {@link List} 逐个文件的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private List<SysFileTaskResultDTO.File> registerDirectUploads(TaskExecutionDTO task,
                                                                  SysFileUploadPayloadDTO payload) {
        // 1. 文件归属取自已登记的任务，同时准备逐项结果和成功文件清单
        SysFileUploadDTO owner = sysFileAssembler.toUploadOwner(task, payload.category());
        List<SysFileTaskResultDTO.File> files = new ArrayList<>(payload.items().size());
        Map<Long, String> registered = new LinkedHashMap<>();

        // 2. 逐个核对并登记合格文件，业务校验失败时记入结果后继续
        for (SysFileUploadPayloadDTO.Item item : payload.items()) {
            if (!item.accepted()) {
                files.add(sysFileAssembler.toTaskFile(item, null, item.reason()));
                continue;
            }
            // 核对失败时文件服务会尝试删除对象，本批继续处理其他文件
            StoredFileObjectDTO object;
            try {
                object = sysFileService.verifyUploaded(payload.storageCode(), item);
            } catch (BizException ex) {
                files.add(sysFileAssembler.toTaskFile(item, null, I18nUtils.getMessage(ex)));
                continue;
            }
            SysFileVO file = DataScopeContextHolder.callUnscoped(
                () -> sysFileService.registerUploaded(object, owner.toBuilder().name(item.name()).build()));
            registered.put(file.getId(), file.getOriginalName());
            files.add(sysFileAssembler.toTaskFile(item, file.getId(), null));
        }

        // 3. 将本批登记成功的文件合并为一条附件上传日志，一个也没有登记成功时不写
        if (!registered.isEmpty()) {
            operationLog.fileUpload(task.businessId(), task.businessNo(), registered)
                .record("system.operation.attachment.upload", registered.size());
        }
        return files;
    }

    /**
     * 汇总后端接收方式的结果：已在上传时记下的文件为成功，其余合格文件为未上传完成
     *
     * @param task    已锁定的上传任务
     * @param payload 任务输入
     * @return {@link List} 逐个文件的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private List<SysFileTaskResultDTO.File> collectServerUploads(TaskExecutionDTO task,
                                                                 SysFileUploadPayloadDTO payload) {
        SysFileTaskResultDTO recorded = task.resultAs(SysFileTaskResultDTO.class);
        Map<Integer, SysFileTaskResultDTO.File> uploaded = recorded == null || recorded.files() == null ? Map.of()
            : recorded.files().stream().collect(Collectors.toMap(SysFileTaskResultDTO.File::index,
            Function.identity(), (first, _) -> first));
        String notReceived = I18nUtils.getMessage("file.upload.not-received");
        return payload.items().stream()
            .map(item -> uploaded.getOrDefault(item.index(),
                sysFileAssembler.toTaskFile(item, null, item.accepted() ? notReceived : item.reason())))
            .toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-30
     */
    @Override
    public void expire(TaskExecutionDTO task) {
        SysFileUploadPayloadDTO payload = task.payloadAs(SysFileUploadPayloadDTO.class);
        if (payload == null || payload.mode() != FileUploadMode.PRESIGNED_PUT || payload.items() == null) {
            return;
        }
        List<String> keys = payload.items().stream().map(SysFileUploadPayloadDTO.Item::objectKey)
            .filter(Objects::nonNull).toList();
        if (keys.isEmpty()) {
            return;
        }
        int removed = sysFileService.removeUnregisteredObjects(payload.storageCode(), keys,
            payload.preparedAt().minus(CLOCK_SKEW));
        log.info("上传任务到期，已删除未登记的对象: taskId={}, objects={}, removed={}", task.id(), keys.size(), removed);
    }
}
