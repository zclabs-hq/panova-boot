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

package cn.zclabs.panova.modules.system.controller.vo.task;

import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.task.dto.TaskErrorDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskResultFileDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSourceFileDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 任务入口显示的任务信息，不返回任务输入
 *
 * @param id                任务 ID
 * @param type              任务类型键，模块:编码
 * @param typeName          按当前语言翻译的类型名称
 * @param category          任务分类，IMPORT、DOCUMENT、DATASET 或 ATTACHMENT
 * @param title             任务标题，优先展示模板名或业务标题
 * @param templateName      模板名称
 * @param purposeName       导入用途名称
 * @param remark            任务备注
 * @param locale            发起时的语言区域
 * @param formats           导出任务所选格式清单
 * @param status            状态
 * @param businessModule    关联单据的业务模块
 * @param businessType      关联单据的业务类型
 * @param businessId        关联单据的记录 ID
 * @param businessNo        关联单据的单号
 * @param createdByName     发起人姓名
 * @param total             处理对象总数
 * @param succeeded         成功数
 * @param failed            失败数
 * @param result            结构化结果
 * @param sourceFiles       源文件清单
 * @param resultFiles       结果文件或分包清单
 * @param errors            汇总后的错误明细
 * @param hasResultFile     是否有结果文件
 * @param hasSourceFile     是否有随任务保存的原件，例如导入时上传的工作簿
 * @param canDownloadResult 当前用户是否可下载结果文件
 * @param canDownloadSource 当前用户是否可下载源文件
 * @param errorCode         整体失败原因的 i18n 键
 * @param errorMessage      任务执行时保存的失败原因
 * @param expiresAt         结果到期时间
 * @param startedAt         开始时间
 * @param heartbeatAt       最近心跳时间
 * @param finishedAt        结束时间
 * @param createdAt         创建时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Builder(toBuilder = true)
@Schema(name = "SysTaskVO", description = "后台任务")
public record SysTaskVO(
    @Schema(title = "任务 ID") Long id,
    @Schema(title = "任务类型", description = "模块:编码，如 system:file-upload。") String type,
    @Schema(title = "类型名称", description = "按当前语言翻译后的名称。") String typeName,
    @Schema(title = "任务分类", description = "IMPORT、DOCUMENT、DATASET、ATTACHMENT。") String category,
    @Schema(title = "任务标题") String title,
    @Schema(title = "模板名称") String templateName,
    @Schema(title = "导入用途") String purposeName,
    @Schema(title = "备注") String remark,
    @Schema(title = "语言区域") String locale,
    @Schema(title = "导出格式") List<FileFormat> formats,
    @Schema(title = "状态", description = "PENDING、RUNNING、SUCCEEDED、FAILED、CANCELLED、EXPIRED。") String status,
    @Schema(title = "业务模块") String businessModule,
    @Schema(title = "业务类型") String businessType,
    @Schema(title = "单据 ID") Long businessId,
    @Schema(title = "单号") String businessNo,
    @Schema(title = "发起人姓名") String createdByName,
    @Schema(title = "总数") int total,
    @Schema(title = "成功数") int succeeded,
    @Schema(title = "失败数") int failed,
    @Schema(title = "结果", description = "结构按任务类型区分，如逐个文件的结果；其中的 ID 以字符串返回。") Map<String, Object> result,
    @Schema(title = "源文件清单") List<TaskSourceFileDTO> sourceFiles,
    @Schema(title = "结果文件清单") List<TaskResultFileDTO> resultFiles,
    @Schema(title = "错误明细") List<TaskErrorDTO> errors,
    @Schema(title = "有结果文件", description = "为 true 时可以通过结果下载接口下载。") boolean hasResultFile,
    @Schema(title = "有原件", description = "为 true 时可以通过原件下载接口下载，例如导入时上传的工作簿。") boolean hasSourceFile,
    @Schema(title = "可下载结果") boolean canDownloadResult,
    @Schema(title = "可下载源文件") boolean canDownloadSource,
    @Schema(title = "失败原因编码") String errorCode,
    @Schema(title = "失败原因", description = "优先显示执行时保存的文案，只有错误码时按当前语言显示。") String errorMessage,
    @Schema(title = "结果到期时间") Instant expiresAt,
    @Schema(title = "开始时间") Instant startedAt,
    @Schema(title = "最近心跳时间") Instant heartbeatAt,
    @Schema(title = "结束时间") Instant finishedAt,
    @Schema(title = "创建时间") Instant createdAt
) {

    /**
     * 集合字段为空时返回空集合，避免调用方处理 null
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public SysTaskVO {
        formats = Objects.requireNonNullElse(formats, List.of());
        sourceFiles = Objects.requireNonNullElse(sourceFiles, List.of());
        resultFiles = Objects.requireNonNullElse(resultFiles, List.of());
        errors = Objects.requireNonNullElse(errors, List.of());
    }
}
