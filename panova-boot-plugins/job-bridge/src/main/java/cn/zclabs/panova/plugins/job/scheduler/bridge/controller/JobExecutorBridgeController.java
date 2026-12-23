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

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.plugins.job.scheduler.bridge.client.JobBridgeClient;
import cn.zclabs.panova.plugins.job.scheduler.bridge.constants.JobDataResources;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobExecutorQueryDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobExecutorSaveDTO;
import cn.zclabs.panova.common.dto.VersionDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.vo.JobExecutorVO;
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
 * 执行器分组管理桥接入口，代理分组读写并在主应用写入操作审计
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Validated
@ResponseBody
@RequiredArgsConstructor
public class JobExecutorBridgeController {

    /**
     * 内网代理客户端
     */
    private final JobBridgeClient jobBridgeClient;

    /**
     * Panova 操作审计记录器
     */
    private final OperationLogRecorder operationLog;

    /**
     * 列出当前用户可访问的执行器分组
     *
     * @return {@link ResponseEntity} 当前操作者可访问的执行器分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @PostMapping("/job/management/groups/list")
    @SaCheckPermission(value = {"job:executor:page", "job:task:page", "job:task:create", "job:task:update",
        "job:log:page"}, mode = SaMode.OR)
    @Operation(summary = "查询执行器分组", description = "返回当前用户可访问的执行器分组")
    public ResponseEntity<R<List<JobExecutorVO>>> groups() {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForList("/job/management/groups/list", null, JobExecutorVO.class)));
    }

    /**
     * 分页查询执行器分组
     *
     * @param query 分页与执行器筛选条件
     * @return {@link ResponseEntity} 执行器分组分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @PostMapping("/job/management/groups/page")
    @SaCheckPermission("job:executor:page")
    @Operation(summary = "分页查询执行器分组", description = "按应用名和名称筛选当前用户可见的执行器分组")
    public ResponseEntity<R<RPage<JobExecutorVO>>> groupPage(@Valid @RequestBody JobExecutorQueryDTO query) {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForPage("/job/management/groups/page", query, JobExecutorVO.class)));
    }

    /**
     * 查询单个执行器分组详情
     *
     * @param id 分组 ID
     * @return {@link ResponseEntity} 执行器分组详情与当前版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @PostMapping("/job/management/groups/{id}")
    @SaCheckPermission(value = {"job:executor:page", "job:executor:update"}, mode = SaMode.OR)
    @Operation(summary = "查询执行器分组详情", description = "返回单个执行器分组配置与当前版本号")
    public ResponseEntity<R<JobExecutorVO>> group(@PathVariable @Min(1) int id) {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForObject("/job/management/groups/%d".formatted(id), null, null, JobExecutorVO.class)));
    }

    /**
     * 新增执行器分组并在主应用记录创建审计
     *
     * @param body 已校验的请求数据
     * @return {@link ResponseEntity} 分组创建结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @PostMapping("/job/management/groups/create")
    @SaCheckPermission("job:executor:create")
    @Operation(summary = "新增执行器分组", description = "保存执行器应用名、通信令牌和地址配置，应用名须全局唯一")
    public ResponseEntity<R<Void>> createGroup(@Valid @RequestBody JobExecutorSaveDTO body) {
        return JobBridgeControllerSupport.execute(() -> {
            Integer groupId = jobBridgeClient.postForObject(
                "/job/management/groups/create", body, JobDataResources.EXECUTOR, Integer.class);
            operationLog.create(groupId, null).record("job.operation.executor.create");
            return R.ok();
        });
    }

    /**
     * 修改执行器分组并在主应用记录更新审计
     *
     * @param id   分组 ID
     * @param body 已校验的请求数据
     * @return {@link ResponseEntity} 分组更新结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @PostMapping("/job/management/groups/{id}/update")
    @SaCheckPermission("job:executor:update")
    @Operation(summary = "修改执行器分组", description = "更新分组配置，应用名保持不变；通信令牌留空时保留原值")
    public ResponseEntity<R<Void>> updateGroup(@PathVariable @Min(1) int id,
                                               @Valid @RequestBody JobExecutorSaveDTO body) {
        return JobBridgeControllerSupport.execute(() -> {
            jobBridgeClient.postVoid("/job/management/groups/%d/update".formatted(id), body, JobDataResources.EXECUTOR);
            operationLog.update(id, null).record("job.operation.executor.update");
            return R.ok();
        });
    }

    /**
     * 删除执行器分组并在主应用记录删除审计
     *
     * @param id   分组 ID
     * @param body 记录当前的版本号
     * @return {@link ResponseEntity} 分组删除结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @PostMapping("/job/management/groups/{id}/delete")
    @SaCheckPermission("job:executor:delete")
    @Operation(summary = "删除执行器分组", description = "删除分组及其注册地址；包含任务或仅剩一个分组时不可删除")
    public ResponseEntity<R<Void>> removeGroup(@PathVariable @Min(1) int id,
                                               @Valid @RequestBody VersionDTO body) {
        return JobBridgeControllerSupport.execute(() -> {
            jobBridgeClient.postVoid("/job/management/groups/%d/delete".formatted(id), body, JobDataResources.EXECUTOR);
            operationLog.delete(id, null).record("job.operation.executor.remove");
            return R.ok();
        });
    }
}
