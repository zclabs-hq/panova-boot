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
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.plugins.job.scheduler.bridge.client.JobBridgeClient;
import cn.zclabs.panova.plugins.job.scheduler.bridge.constants.JobDataResources;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobSchedulePreviewDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobTaskQueryDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobTaskSaveDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobTaskTriggerDTO;
import cn.zclabs.panova.common.dto.VersionDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.enums.JobGlueType;
import cn.zclabs.panova.plugins.job.scheduler.bridge.vo.JobTaskVO;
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
import java.util.Objects;

/**
 * 任务配置与调度操作桥接入口，保持原管理契约并完成 GLUE 新建权限校验与操作审计
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Validated
@ResponseBody
@RequiredArgsConstructor
public class JobTaskBridgeController {

    /**
     * 管理端新建非 BEAN 任务所需的 GLUE 源码保存权限
     */
    private static final String GLUE_SAVE_PERMISSION = "job:glue:save";

    /**
     * 内网代理客户端
     */
    private final JobBridgeClient jobBridgeClient;

    /**
     * Panova 操作审计记录器
     */
    private final OperationLogRecorder operationLog;

    /**
     * 按执行器分组分页查询任务
     *
     * @param query 分页与任务筛选条件
     * @return {@link ResponseEntity} 任务分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/jobs/page")
    @SaCheckPermission("job:task:page")
    @Operation(summary = "分页查询任务", description = "按执行器分组和筛选条件分页返回任务")
    public ResponseEntity<R<RPage<JobTaskVO>>> jobs(@Valid @RequestBody JobTaskQueryDTO query) {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForPage("/job/management/jobs/page", query, JobTaskVO.class)));
    }

    /**
     * 查询任务详情
     *
     * @param id 任务 ID
     * @return {@link ResponseEntity} 任务配置，不含 GLUE 源码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/jobs/{id}")
    @SaCheckPermission("job:task:page")
    @Operation(summary = "查询任务详情", description = "返回任务配置，不含 GLUE 源码")
    public ResponseEntity<R<JobTaskVO>> job(@PathVariable @Min(1) int id) {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForObject("/job/management/jobs/%d".formatted(id), null, null, JobTaskVO.class)));
    }

    /**
     * 预览调度表达式的下次触发时间
     *
     * @param query 调度类型与原生配置
     * @return {@link ResponseEntity} 最多五个下次触发时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/jobs/next-time")
    @SaCheckPermission("job:task:next-time")
    @Operation(summary = "预览调度时间", description = "根据调度类型和配置返回后续最多五次触发时间")
    public ResponseEntity<R<List<String>>> nextTime(@Valid @RequestBody JobSchedulePreviewDTO query) {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForList("/job/management/jobs/next-time", query, String.class)));
    }

    /**
     * 新增任务；创建非 BEAN 脚本任务前需额外校验 {@code job:glue:save} 权限
     *
     * @param body 已校验的请求数据
     * @return {@link ResponseEntity} 新建任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @ApiLog(ApiLogMode.NO_BODY)
    @PostMapping("/job/management/jobs/create")
    @SaCheckPermission("job:task:create")
    @Operation(summary = "新增任务", description = "保存任务配置并返回任务 ID")
    public ResponseEntity<R<String>> createJob(@Valid @RequestBody JobTaskSaveDTO body) {
        return JobBridgeControllerSupport.execute(() -> {
            JobGlueType glue = JobGlueType.match(body.glueType());
            if (glue == null) {
                throw BizException.i18n("job.management.glue-type-invalid");
            }
            if (glue != JobGlueType.BEAN && StpUtil.isLogin() && !StpUtil.hasPermission(GLUE_SAVE_PERMISSION)) {
                throw BizException.i18n("job.management.glue-create-denied");
            }
            String taskId = jobBridgeClient.postForObject(
                "/job/management/jobs/create", body, JobDataResources.TASK, String.class);
            operationLog.create(taskId, null).record("job.operation.task.create");
            return R.ok(taskId);
        });
    }

    /**
     * 修改任务配置
     *
     * @param id   任务 ID
     * @param body 已校验的请求数据
     * @return {@link ResponseEntity} 配置保存结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @ApiLog(ApiLogMode.NO_BODY)
    @PostMapping("/job/management/jobs/{id}/update")
    @SaCheckPermission("job:task:update")
    @Operation(summary = "修改任务配置", description = "按任务 ID 更新调度配置和执行参数")
    public ResponseEntity<R<Void>> updateJob(@PathVariable @Min(1) int id, @Valid @RequestBody JobTaskSaveDTO body) {
        return JobBridgeControllerSupport.execute(() -> {
            jobBridgeClient.postVoid("/job/management/jobs/%d/update".formatted(id), body, JobDataResources.TASK);
            operationLog.update(id, null).record("job.operation.task.update");
            return R.ok();
        });
    }

    /**
     * 删除任务
     *
     * @param id   任务 ID
     * @param body 记录当前的版本号
     * @return {@link ResponseEntity} 删除结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/jobs/{id}/delete")
    @SaCheckPermission("job:task:delete")
    @Operation(summary = "删除任务", description = "删除任务、代码历史及有权删除的关联执行记录")
    public ResponseEntity<R<Void>> removeJob(@PathVariable @Min(1) int id,
                                             @Valid @RequestBody VersionDTO body) {
        return JobBridgeControllerSupport.execute(() -> {
            jobBridgeClient.postVoid("/job/management/jobs/%d/delete".formatted(id), body, JobDataResources.TASK);
            operationLog.delete(id, null).record("job.operation.task.remove");
            return R.ok();
        });
    }

    /**
     * 启用任务调度
     *
     * @param id 任务 ID
     * @return {@link ResponseEntity} 启用调度结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/jobs/{id}/start")
    @SaCheckPermission("job:task:start")
    @Operation(summary = "启用任务调度", description = "按任务配置计算下次触发时间并启用自动调度")
    public ResponseEntity<R<Void>> start(@PathVariable @Min(1) int id) {
        return JobBridgeControllerSupport.execute(() -> {
            jobBridgeClient.postVoid("/job/management/jobs/%d/start".formatted(id), null, JobDataResources.TASK);
            operationLog.update(id, null).record("job.operation.task.start");
            return R.ok();
        });
    }

    /**
     * 停止任务调度
     *
     * @param id 任务 ID
     * @return {@link ResponseEntity} 停止调度结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/jobs/{id}/stop")
    @SaCheckPermission("job:task:stop")
    @Operation(summary = "停止任务调度", description = "停止后续自动调度，不终止正在运行的任务")
    public ResponseEntity<R<Void>> stop(@PathVariable @Min(1) int id) {
        return JobBridgeControllerSupport.execute(() -> {
            jobBridgeClient.postVoid("/job/management/jobs/%d/stop".formatted(id), null, JobDataResources.TASK);
            operationLog.update(id, null).record("job.operation.task.stop");
            return R.ok();
        });
    }

    /**
     * 手动派发一次任务
     *
     * @param id   任务 ID
     * @param body 执行参数与可选地址列表
     * @return {@link ResponseEntity} 派发接收结果，不表示执行成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @ApiLog(ApiLogMode.NO_BODY)
    @PostMapping("/job/management/jobs/{id}/trigger")
    @SaCheckPermission("job:task:trigger")
    @Operation(summary = "手动触发任务", description = "派发一次执行请求，返回成功不代表任务执行成功")
    public ResponseEntity<R<Void>> trigger(@PathVariable @Min(1) int id,
                                           @RequestBody(required = false) JobTaskTriggerDTO body) {
        return JobBridgeControllerSupport.execute(() -> {
            JobTaskTriggerDTO payload = Objects.requireNonNullElseGet(body, () -> new JobTaskTriggerDTO(null, null));
            jobBridgeClient.postVoid("/job/management/jobs/%d/trigger".formatted(id), payload, JobDataResources.TASK);
            operationLog.execute(id, null).record("job.operation.task.trigger");
            return R.ok();
        });
    }
}
