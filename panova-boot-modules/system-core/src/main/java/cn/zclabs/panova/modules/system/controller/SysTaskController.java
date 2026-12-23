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

package cn.zclabs.panova.modules.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.infrastructure.web.FileResponseWriter;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadPrepareDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileZipDTO;
import cn.zclabs.panova.modules.system.application.dto.task.SysTaskClearDTO;
import cn.zclabs.panova.modules.system.application.dto.task.SysTaskIdDTO;
import cn.zclabs.panova.modules.system.application.dto.task.SysTaskMineQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.task.SysTaskReceiveDTO;
import cn.zclabs.panova.modules.system.application.service.SysTaskService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileUploadPrepareVO;
import cn.zclabs.panova.modules.system.controller.vo.task.SysTaskVO;
import cn.zclabs.panova.modules.system.domain.constants.SystemTaskTypes;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/**
 * 右上角任务入口的接口；只要求登录，只能查看和操作自己在当前工作区发起的任务
 * <p>
 * 单据文件的批量上传和打包下载也从这里发起，按单据文件的权限码控制；单据权限和上限由对应类型的处理器检查
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
@RestController
@Tag(name = "后台任务")
@RequestMapping("/sys/task")
@RequiredArgsConstructor
public class SysTaskController {

    private final SysTaskService sysTaskService;

    /**
     * 按条件分页读取当前用户未清除的任务，进行中的在前
     *
     * @param query 筛选与分页参数
     * @return {@link R} 任务分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @PostMapping("/mine")
    @ApiLog(ApiLogMode.FAILURE_ONLY)
    @Operation(summary = "我的任务", description = "分页查询本人在当前工作区未清除的任务，可按分类、状态、时间和关键词筛选，也可查询历史记录。")
    public R<RPage<SysTaskVO>> mine(@Valid @RequestBody SysTaskMineQueryDTO query) {
        return R.ok(sysTaskService.pageMine(query));
    }

    /**
     * 浏览器执行的任务每 30 秒调用一次，返回任务当前状态；已取消时前端停止上传
     *
     * @param dto 任务 ID
     * @return {@link R} 任务当前状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @PostMapping("/heartbeat")
    @ApiLog(ApiLogMode.FAILURE_ONLY)
    @Operation(summary = "任务心跳", description = "刷新浏览器执行的任务的心跳，返回任务当前状态")
    public R<SysTaskVO> heartbeat(@Valid @RequestBody SysTaskIdDTO dto) {
        return R.ok(sysTaskService.heartbeat(dto.id()));
    }

    /**
     * 取消自己进行中的任务
     *
     * @param dto 任务 ID
     * @return {@link R} 取消后的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @PostMapping("/cancel")
    @Operation(summary = "取消任务", description = "取消自己进行中的任务，已结束的任务不受影响")
    public R<SysTaskVO> cancel(@Valid @RequestBody SysTaskIdDTO dto) {
        return R.ok(sysTaskService.cancel(dto.id()));
    }

    /**
     * 重新执行已失败或已取消的导出任务
     *
     * @param dto 请求参数
     * @return {@link R} 重试任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @PostMapping("/export/retry")
    public R<Long> retryExport(@Valid @RequestBody SysTaskIdDTO dto) {
        return R.ok(sysTaskService.retryExport(dto.id()));
    }

    /**
     * 清除自己已结束的任务
     *
     * @param dto 任务 ID
     * @return {@link R} 清除的任务数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @PostMapping("/clear")
    @Operation(summary = "清除任务", description = "从任务面板清除自己已结束的任务，进行中的任务不受影响")
    public R<Integer> clear(@Valid @RequestBody SysTaskClearDTO dto) {
        return R.ok(sysTaskService.clear(dto.ids()));
    }

    /**
     * 读取自己的一个任务，不受任务面板的时间范围限制
     *
     * @param id 任务 ID
     * @return {@link R} 任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @GetMapping("/{id}")
    @Operation(summary = "读取任务", description = "操作日志里的任务链接使用，只能读取本人在当前工作区的任务")
    public R<SysTaskVO> getMine(@PathVariable Long id) {
        return R.ok(sysTaskService.getMine(id));
    }

    /**
     * 下载任务的结果文件，只有发起人可以下载
     *
     * @param id       任务 ID
     * @param response HTTP 响应
     * @throws IOException 文件读取或响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @GetMapping("/result/{id}")
    @Operation(summary = "下载任务结果", description = "下载打包等任务生成的结果文件，过期后提示结果已过期")
    public void result(@PathVariable Long id, HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysTaskService.getResultContent(id), true);
    }

    /**
     * 下载随任务保存的原件，例如导入时上传的工作簿，只有发起人可以下载
     *
     * @param id       任务 ID
     * @param response HTTP 响应
     * @throws IOException 文件读取或响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @GetMapping("/source/{id}")
    @Operation(summary = "下载任务原件", description = "下载导入任务上传的工作簿，下载时复核导入权限")
    public void source(@PathVariable Long id, HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysTaskService.getSourceContent(id), true);
    }

    /**
     * 按分包或成品下标下载自己任务的结果文件
     *
     * @param id       任务 ID
     * @param index    成品文件下标，从 0 开始
     * @param response HTTP 响应
     * @throws IOException 文件读取或响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @GetMapping("/{id}/result-files/{index}")
    @Operation(summary = "按序号下载任务结果", description = "按 resultFiles 下标下载指定的成品文件或分包，文件过期后无法下载")
    public void resultFile(@PathVariable Long id, @PathVariable int index,
                           HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysTaskService.getResultFileContent(id, index), true);
    }

    /**
     * 通过操作日志查看任务详情，须有日志详情权限，或同时有单据历史查看权限和该单据的读权限
     *
     * @param operationId 操作日志 ID
     * @return {@link R} 任务详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @GetMapping("/operation-log/{operationId}")
    @SaCheckPermission(value = {"log:operation:detail", "log:operation-history:view"}, mode = SaMode.OR)
    @Operation(summary = "按操作日志查看任务", description = "从操作日志详情或单据历史查看关联任务，不允许在此取消或重试任务")
    public R<SysTaskVO> getOperationLogTask(@PathVariable UUID operationId) {
        return R.ok(sysTaskService.getOperationLogTask(operationId));
    }

    /**
     * 按操作日志 ID 下载关联任务的结果文件，复核日志权限及导入或导出业务权限
     *
     * @param operationId 操作日志 ID
     * @param response    HTTP 响应
     * @throws IOException 文件读取或响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @GetMapping("/operation-log/{operationId}/result")
    @SaCheckPermission(value = {"log:operation:detail", "log:operation-history:view"}, mode = SaMode.OR)
    @Operation(summary = "按操作日志下载任务结果", description = "确认用户可查看操作日志且有相应的导入或导出权限后，下载任务的主结果文件")
    public void operationLogResult(@PathVariable UUID operationId,
                                   HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysTaskService.getOperationLogResultContent(operationId), true);
    }

    /**
     * 按操作日志 ID 及成品下标下载关联任务的结果文件，复核日志权限及导入或导出业务权限
     *
     * @param operationId 操作日志 ID
     * @param index       成品文件下标，从 0 开始
     * @param response    HTTP 响应
     * @throws IOException 文件读取或响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @GetMapping("/operation-log/{operationId}/result-files/{index}")
    @SaCheckPermission(value = {"log:operation:detail", "log:operation-history:view"}, mode = SaMode.OR)
    @Operation(summary = "按操作日志和序号下载任务结果", description = "确认用户可查看操作日志且有相应的导入或导出权限后，按序号下载文件")
    public void operationLogResultFile(@PathVariable UUID operationId, @PathVariable int index,
                                       HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response,
            sysTaskService.getOperationLogResultFileContent(operationId, index), true);
    }

    /**
     * 按操作日志 ID 下载关联任务的原件，复核日志权限及导入权限
     *
     * @param operationId 操作日志 ID
     * @param response    HTTP 响应
     * @throws IOException 文件读取或响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @GetMapping("/operation-log/{operationId}/source")
    @SaCheckPermission(value = {"log:operation:detail", "log:operation-history:view"}, mode = SaMode.OR)
    @Operation(summary = "按操作日志下载任务原件", description = "确认用户可查看操作日志且有导入权限后，下载任务保存的原件")
    public void operationLogSource(@PathVariable UUID operationId,
                                   HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysTaskService.getOperationLogSourceContent(operationId), true);
    }

    /**
     * 准备一批单据文件上传，登记上传任务；直传时返回预签名地址，响应不缓存
     *
     * @param dto      所属单据、附件类型和文件清单
     * @param response HTTP 响应
     * @return {@link R} 上传任务、上传方式和逐个文件的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @PostMapping("/file-upload/prepare")
    @SaCheckPermission("sys:business-file:upload")
    @Operation(summary = "准备上传单据文件", description = "逐个检查文件并登记上传任务，对象存储开启直传时返回预签名地址")
    public R<SysFileUploadPrepareVO> prepareFileUpload(@Valid @RequestBody SysFileUploadPrepareDTO dto,
                                                       HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue());
        TaskSubmitCommandDTO request = TaskSubmitCommandDTO.builder()
            .type(SystemTaskTypes.FILE_UPLOAD)
            .businessModule(dto.getBusinessModule())
            .businessType(dto.getBusinessType())
            .businessId(dto.getBusinessId())
            .businessNo(dto.getBusinessNo())
            .payload(dto)
            .build();
        return R.ok(sysTaskService.start(request, SysFileUploadPrepareVO.class));
    }

    /**
     * 后端接收方式上传一批中的一个文件，按任务关联的单据和附件类型登记
     *
     * @param file     上传的文件
     * @param metadata 上传任务和批内序号
     * @return {@link R} 记入后的任务
     * @throws IOException 上传文件读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @PostMapping(value = "/file-upload/receive", consumes = "multipart/form-data")
    @SaCheckPermission("sys:business-file:upload")
    @Operation(summary = "接收单据文件", description = "后端接收方式逐个上传原件，文件随上传登记并记入上传任务")
    public R<SysTaskVO> receiveFile(@RequestPart("file") MultipartFile file,
                                    @Valid @ModelAttribute SysTaskReceiveDTO metadata) throws IOException {
        try (InputStream stream = file.getInputStream()) {
            return R.ok(sysTaskService.receive(SystemTaskTypes.FILE_UPLOAD, metadata.getTaskId(),
                metadata.getTaskIndex(), file.getOriginalFilename(), stream));
        }
    }

    /**
     * 确认一批单据文件上传并结束上传任务，重复确认返回同一结果
     *
     * @param dto 上传任务
     * @return {@link R} 结束后的任务，result.files 为逐个文件的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @PostMapping("/file-upload/complete")
    @SaCheckPermission("sys:business-file:upload")
    @Operation(summary = "确认上传单据文件", description = "直传的文件核对后登记，不通过的删除对象；后端接收的文件只汇总结果")
    public R<SysTaskVO> completeFileUpload(@Valid @RequestBody SysTaskIdDTO dto) {
        return R.ok(sysTaskService.complete(SystemTaskTypes.FILE_UPLOAD, dto.id()));
    }

    /**
     * 提交单据文件的打包下载，生成完成后从任务入口下载
     *
     * @param dto 所属单据及要打包的文件 ID
     * @return {@link R} 打包任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @PostMapping("/file-zip")
    @SaCheckPermission("sys:business-file:view")
    @Operation(summary = "打包下载单据文件", description = "检查单据读取权限和打包上限后登记后台任务，结果保留 24 小时")
    public R<Long> zipFiles(@Valid @RequestBody SysFileZipDTO dto) {
        TaskSubmitCommandDTO request = TaskSubmitCommandDTO.builder()
            .type(SystemTaskTypes.FILE_ZIP)
            .businessModule(dto.businessModule())
            .businessType(dto.businessType())
            .businessId(dto.businessId())
            .payload(dto)
            .build();
        return R.ok(sysTaskService.submit(request));
    }
}
