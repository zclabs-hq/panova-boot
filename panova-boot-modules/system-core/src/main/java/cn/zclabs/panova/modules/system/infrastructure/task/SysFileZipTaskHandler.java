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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskOutcomeDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskHandler;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTaskResultDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileZipDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileZipPayloadDTO;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.constants.SystemTaskTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 按已校验且仍属于单据的文件生成任务 zip，已删除、移出或无法打开的文件逐项记为失败
 * 复制途中读写失败时终止任务，不保存残缺结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SysFileZipTaskHandler implements TaskHandler {

    /**
     * 结果文件的保留时长，到期后文件删除、任务改为已过期
     */
    static final Duration RETENTION = Duration.ofHours(24);

    /**
     * 每个用户同时进行的打包下载上限
     */
    static final int MAX_ACTIVE = 2;

    /**
     * 结果文件的扩展名
     */
    private static final String ZIP_EXTENSION = "zip";

    private final SysFileService sysFileService;

    private final SysFileAssembler sysFileAssembler;

    private final SysTaskRepository sysTaskRepository;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public TaskType type() {
        return SystemTaskTypes.FILE_ZIP;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public String submitLogKey() {
        return "system.operation.attachment.zip-submit";
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public String finishLogKey() {
        return "system.operation.attachment.zip-finish";
    }

    /**
     * 提交前检查：单据读取权限、整批文件属于该单据且不超过打包上限、本人同时进行的打包数；任务输入只记已校验的文件 ID
     *
     * @param request 关联单据，请求内容为 {@link SysFileZipDTO}
     * @return {@link TaskSubmitCommandDTO} 补齐单号、总数和输入后的任务
     * @throws BizException 检查不通过时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public TaskSubmitCommandDTO prepare(TaskSubmitCommandDTO request) {
        SysFileZipDTO dto = (SysFileZipDTO) request.payload();

        // 1. 检查单据读取权限、整批文件归属，以及数量和总大小是否超过打包上限
        List<SysFile> files = sysFileService.listZipFiles(sysFileAssembler.toOwner(request), dto.ids());

        // 2. 本人同时进行的打包不超过上限
        UserContext user = UserContextHolder.require();
        if (sysTaskRepository.countActive(UserContextHolder.tenantId(), user.userId(), type().key()) >= MAX_ACTIVE) {
            throw BizException.i18n("file.zip.busy", String.valueOf(MAX_ACTIVE));
        }

        // 3. 任务输入记下发起时的语言和已校验的文件
        String businessNo = files.stream().map(SysFile::getBusinessNo).filter(Objects::nonNull).findFirst()
            .orElse(request.businessNo());
        SysFileZipPayloadDTO payload = SysFileZipPayloadDTO.builder()
            .locale(LocaleContextHolder.getLocale().toLanguageTag())
            .files(files.stream().map(sysFileAssembler::toZipItem).toList())
            .build();
        return request.toBuilder().businessNo(businessNo).total(files.size()).payload(payload).build();
    }

    /**
     * 交给文件服务逐个写入 zip，再保存为结果文件；没有一个文件可打包时任务失败
     *
     * @param task     任务快照
     * @param progress 进度与心跳
     * @return {@link TaskOutcomeDTO} 逐个文件的结果和结果文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public TaskOutcomeDTO handle(TaskExecutionDTO task, TaskProgress progress) {
        SysFileZipPayloadDTO payload = task.payloadAs(SysFileZipPayloadDTO.class);
        LocaleContext previousLocale = LocaleContextHolder.getLocaleContext();
        LocaleContextHolder.setLocale(StringUtils.isBlank(payload.locale()) ? null
            : Locale.forLanguageTag(payload.locale()));
        Path temporary = null;
        try {
            // 1. 在临时文件中逐个写入，每个文件结束后更新进度
            temporary = Files.createTempFile("panova-zip-", Chars.DOT + ZIP_EXTENSION);
            List<SysFileTaskResultDTO.File> files = sysFileService.writeZip(sysFileAssembler.toOwner(task),
                task.tenantId(), payload.files(), temporary, progress::update, progress::heartbeat);
            if (files.stream().allMatch(file -> file.reason() != null)) {
                throw BizException.i18n("file.zip.empty");
            }

            // 2. 存为归属本任务的结果文件
            SysFileVO result;
            try (InputStream input = Files.newInputStream(temporary)) {
                result = sysFileService.createTaskResult(task.id(), zipName(task), input);
            }
            return TaskOutcomeDTO.builder()
                .result(SysFileTaskResultDTO.builder().files(files).build())
                .resultFileId(result.getId())
                .retention(RETENTION)
                .build();
        } catch (IOException ex) {
            throw new UncheckedIOException("生成打包文件失败, taskId=%s".formatted(task.id()), ex);
        } finally {
            deleteQuietly(temporary, task.id());
            LocaleContextHolder.setLocaleContext(previousLocale);
        }
    }

    /**
     * 结果文件名，按单号命名，没有单号时用任务 ID
     *
     * @param task 任务快照
     * @return {@link String} 结果文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    static String zipName(TaskExecutionDTO task) {
        String base = StringUtils.defaultIfBlank(task.businessNo(), "attachments-%d".formatted(task.id()));
        return base.replace(Chars.SLASH, Chars.UNDERSCORE).replace(Chars.BACKSLASH, Chars.UNDERSCORE)
            + Chars.DOT + ZIP_EXTENSION;
    }

    /**
     * 删除临时文件；删除失败时记录日志，不影响原有的任务处理结果
     *
     * @param temporary 临时文件，可为空
     * @param taskId    任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static void deleteQuietly(Path temporary, Long taskId) {
        if (temporary == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporary);
        } catch (IOException ex) {
            log.warn("打包临时文件删除失败: taskId={}, path={}", taskId, temporary, ex);
        }
    }
}
