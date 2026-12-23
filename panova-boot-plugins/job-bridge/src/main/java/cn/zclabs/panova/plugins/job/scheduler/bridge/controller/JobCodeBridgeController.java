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

package cn.zclabs.panova.plugins.job.scheduler.bridge.controller;

import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.plugins.job.scheduler.bridge.client.JobBridgeClient;
import cn.zclabs.panova.plugins.job.scheduler.bridge.constants.JobDataResources;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobCodeSaveDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.vo.JobCodeHistoryVO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.vo.JobCodeVO;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

/**
 * 任务代码与历史版本桥接入口，保存代码后在主应用写入操作审计
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Validated
@ResponseBody
@ApiLog(ApiLogMode.NO_BODY)
@RequiredArgsConstructor
public class JobCodeBridgeController {

    /**
     * 内网代理客户端
     */
    private final JobBridgeClient jobBridgeClient;

    /**
     * Panova 操作审计记录器
     */
    private final OperationLogRecorder operationLog;

    /**
     * 读取当前任务代码
     *
     * @param id 任务 ID
     * @return {@link ResponseEntity} 当前 GLUE 源码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/jobs/{id}/glue")
    @SaCheckPermission("job:glue:read")
    @Operation(summary = "读取任务代码", description = "返回当前任务的 GLUE 源码")
    public ResponseEntity<R<JobCodeVO>> glue(@PathVariable @Min(1) int id) {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForObject("/job/management/jobs/%d/glue".formatted(id), null, null, JobCodeVO.class)));
    }

    /**
     * 读取任务代码历史
     *
     * @param id 任务 ID
     * @return {@link ResponseEntity} GLUE 历史版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/jobs/{id}/glue/history")
    @SaCheckPermission("job:glue:history")
    @Operation(summary = "查询任务代码历史", description = "返回当前任务保存的 GLUE 源码历史版本及备注")
    public ResponseEntity<R<List<JobCodeHistoryVO>>> glueHistory(@PathVariable @Min(1) int id) {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForList("/job/management/jobs/%d/glue/history".formatted(id), null,
                JobCodeHistoryVO.class)));
    }

    /**
     * 保存任务代码并生成历史版本，成功后记录代码修改审计
     *
     * @param id   任务 ID
     * @param body 已校验的请求数据
     * @return {@link ResponseEntity} 源码保存结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/jobs/{id}/glue/save")
    @SaCheckPermission("job:glue:save")
    @Operation(summary = "保存任务代码", description = "更新 GLUE 源码并生成历史版本")
    public ResponseEntity<R<Void>> saveGlue(@PathVariable @Min(1) int id, @Valid @RequestBody JobCodeSaveDTO body) {
        return JobBridgeControllerSupport.execute(() -> {
            jobBridgeClient.postVoid("/job/management/jobs/%d/glue/save".formatted(id), body, JobDataResources.TASK);
            operationLog.update(id, null).record("job.operation.code.update");
            return R.ok();
        });
    }
}
