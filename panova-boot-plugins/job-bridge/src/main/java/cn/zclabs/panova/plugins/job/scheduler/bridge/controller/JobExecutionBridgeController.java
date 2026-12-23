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
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.plugins.job.scheduler.bridge.client.JobBridgeClient;
import cn.zclabs.panova.plugins.job.scheduler.bridge.client.JobBridgeKillOutcomeUnknownException;
import cn.zclabs.panova.plugins.job.scheduler.bridge.constants.JobDataResources;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobExecutionClearDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobExecutionQueryDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobLogTailQueryDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.vo.JobExecutionVO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.vo.JobLogScopeVO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.vo.JobLogTailVO;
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

import java.util.Objects;

/**
 * 执行记录与日志操作桥接入口，记录终止成功/待确认审计和清理审计
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Validated
@ResponseBody
@RequiredArgsConstructor
public class JobExecutionBridgeController {

    /**
     * 内网代理客户端
     */
    private final JobBridgeClient jobBridgeClient;

    /**
     * Panova 操作审计记录器
     */
    private final OperationLogRecorder operationLog;

    /**
     * 查询可访问的现存和历史执行器分组
     *
     * @return {@link ResponseEntity} 当前记录查询范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/logs/scope")
    @SaCheckPermission("job:log:page")
    @Operation(summary = "查询执行记录范围", description = "返回当前用户可访问的现存和历史执行器分组")
    public ResponseEntity<R<JobLogScopeVO>> scope() {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForObject("/job/management/logs/scope", null, null, JobLogScopeVO.class)));
    }

    /**
     * 分页查询执行记录
     *
     * @param query 分页与历史记录筛选条件
     * @return {@link ResponseEntity} 执行记录分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/logs/page")
    @SaCheckPermission("job:log:page")
    @Operation(summary = "分页查询执行记录", description = "按筛选条件分页返回当前用户可见的执行记录")
    public ResponseEntity<R<RPage<JobExecutionVO>>> logs(@Valid @RequestBody JobExecutionQueryDTO query) {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForPage("/job/management/logs/page", query, JobExecutionVO.class)));
    }

    /**
     * 查询执行记录详情
     *
     * @param id 执行记录 ID
     * @return {@link ResponseEntity} 执行记录详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @ApiLog(ApiLogMode.NO_BODY)
    @PostMapping("/job/management/logs/{id}")
    @SaCheckPermission("job:log:read")
    @Operation(summary = "查询执行记录详情", description = "按执行记录 ID 返回调度和执行结果")
    public ResponseEntity<R<JobExecutionVO>> log(@PathVariable @Min(1) long id) {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForObject("/job/management/logs/%d".formatted(id), null, null, JobExecutionVO.class)));
    }

    /**
     * 从指定行继续读取执行日志
     *
     * @param id    执行记录 ID
     * @param query 日志起始行号
     * @return {@link ResponseEntity} 日志行内容与结束标志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @ApiLog(ApiLogMode.NO_BODY)
    @PostMapping("/job/management/logs/{id}/tail")
    @SaCheckPermission("job:log:read")
    @Operation(summary = "读取执行日志", description = "从指定行继续读取日志，返回日志内容和结束标志")
    public ResponseEntity<R<JobLogTailVO>> tail(@PathVariable @Min(1) long id,
                                                @Valid @RequestBody JobLogTailQueryDTO query) {
        JobLogTailQueryDTO normalized = new JobLogTailQueryDTO(Objects.requireNonNullElse(query.fromLineNum(), 1));
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForObject(
                "/job/management/logs/%d/tail".formatted(id), normalized, null, JobLogTailVO.class)));
    }

    /**
     * 终止当前任务执行；结果无法确认时记录待确认审计并返回 {@link ResultCode#JOB_KILL_OUTCOME_UNKNOWN}
     *
     * @param id 执行记录 ID
     * @return {@link ResponseEntity} 执行器终止运行结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/logs/{id}/kill")
    @SaCheckPermission("job:log:kill")
    @Operation(summary = "终止任务执行", description = "向执行器发送终止请求，确认成功后更新执行记录；结果无法确认时提示核查")
    public ResponseEntity<R<Void>> kill(@PathVariable @Min(1) long id) {
        return JobBridgeControllerSupport.execute(() -> {
            try {
                jobBridgeClient.postKill("/job/management/logs/%d/kill".formatted(id));
                operationLog.execute(id, null).record("job.operation.execution.kill");
                return R.ok();
            } catch (JobBridgeKillOutcomeUnknownException ex) {
                operationLog.execute(id, null).record("job.operation.execution.kill-pending");
                return R.fail(ResultCode.JOB_KILL_OUTCOME_UNKNOWN,
                    I18nUtils.getMessage("job.management.pending"));
            }
        });
    }

    /**
     * 按条件清理执行记录并在成功后记录清理审计
     *
     * @param body 已校验的请求数据
     * @return {@link ResponseEntity} 执行记录清理结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    @PostMapping("/job/management/logs/clear")
    @SaCheckPermission("job:log:clear")
    @Operation(summary = "清理执行记录", description = "按任务或执行器分组及清理策略删除有权清理的执行记录")
    public ResponseEntity<R<Void>> clear(@Valid @RequestBody JobExecutionClearDTO body) {
        return JobBridgeControllerSupport.execute(() -> {
            jobBridgeClient.postVoid("/job/management/logs/clear", body, JobDataResources.EXECUTION);
            operationLog.delete(body.jobId() > 0 ? body.jobId() : body.jobGroup(), null)
                .record("job.operation.execution.clear");
            return R.ok();
        });
    }
}
