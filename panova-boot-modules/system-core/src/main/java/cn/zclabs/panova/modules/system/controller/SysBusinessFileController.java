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
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.infrastructure.web.FileResponseWriter;
import cn.zclabs.panova.modules.system.application.dto.file.*;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileOptionsVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileThumbnailVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * 单据文件接口，按单据权限校验并豁免文件数据范围，任务上传和打包见 {@link SysTaskController}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
@RestController
@Tag(name = "单据文件")
@RequestMapping("/sys/business-file")
@RequiredArgsConstructor
public class SysBusinessFileController {

    private final SysFileService sysFileService;

    /**
     * 列出单据的有效文件
     *
     * @param owner 所属单据
     * @return {@link R} 文件列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @PostMapping("/list")
    @SaCheckPermission("sys:business-file:view")
    @Operation(summary = "单据文件列表", description = "按业务模块、类型和业务 ID 查询文件")
    public R<List<SysFileVO>> list(@Valid @RequestBody SysFileOwnerDTO owner) {
        return R.ok(sysFileService.listByBusiness(owner));
    }

    /**
     * 单据文件弹框打开时调用一次，返回附件类型和上传、打包上限
     *
     * @param owner 所属单据
     * @return {@link R} 弹框选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @PostMapping("/options")
    @SaCheckPermission("sys:business-file:view")
    @Operation(summary = "读取单据文件弹框选项", description = "附件类型和上传、打包上限，权限判断同单据文件读取")
    public R<SysFileOptionsVO> options(@Valid @RequestBody SysFileOwnerDTO owner) {
        return R.ok(sysFileService.getOptions(owner));
    }

    /**
     * 上传一个文件并关联到单据，不经过上传任务；优先使用租户指定的存储，未指定时使用平台默认存储
     *
     * @param file     上传的文件
     * @param metadata 所属单据、单号和附件类型
     * @return {@link R} 登记后的文件
     * @throws IOException 上传文件读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    @SaCheckPermission("sys:business-file:upload")
    @Operation(summary = "上传单据文件", description = "上传一个文件并关联到指定单据，批量上传走任务入口")
    public R<SysFileVO> upload(@RequestPart("file") MultipartFile file,
                               @Valid @ModelAttribute SysFileUploadFormDTO metadata) throws IOException {
        try (InputStream stream = file.getInputStream()) {
            SysFileUploadDTO dto = SysFileUploadDTO.builder()
                .name(file.getOriginalFilename())
                .businessModule(metadata.getBusinessModule())
                .businessType(metadata.getBusinessType())
                .businessId(metadata.getBusinessId())
                .businessNo(metadata.getBusinessNo())
                .category(metadata.getCategory())
                .build();
            return R.ok(sysFileService.upload(dto, stream));
        }
    }

    /**
     * 核对文件属于该单据后输出原件，支持单段 Range
     *
     * @param id       文件 ID
     * @param owner    所属单据
     * @param range    可选单段字节范围
     * @param download 是否以附件方式下载
     * @param response HTTP 响应
     * @throws IOException 文件读取或响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @GetMapping("/content/{id}")
    @SaCheckPermission("sys:business-file:view")
    @Operation(summary = "读取单据文件内容", description = "支持预览、下载和单段 Range 请求")
    public void content(@PathVariable Long id, @Valid @ModelAttribute SysFileOwnerDTO owner,
                        @RequestHeader(value = "Range", required = false) String range,
                        @RequestParam(defaultValue = "false") boolean download,
                        HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysFileService.getContent(id, owner, range, download), download);
    }

    /**
     * 批量读取单据文件的缩略图，一次请求返回整批图片，避免逐张请求
     *
     * @param dto 所属单据及文件 ID
     * @return {@link R} 成功读取的缩略图，内容按 Base64 编码；不属于该单据或无法生成的文件不返回
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @PostMapping("/thumbnails")
    @SaCheckPermission("sys:business-file:view")
    @ApiLog(ApiLogMode.NO_BODY)
    @Operation(summary = "批量读取单据文件缩略图", description = "仅支持图片，返回 Base64 编码的 JPEG")
    public R<List<SysFileThumbnailVO>> thumbnails(@Valid @RequestBody SysFileThumbnailDTO dto) {
        return R.ok(sysFileService.getThumbnails(dto.owner(), dto.ids()));
    }

    /**
     * 删除单据的文件，整批文件都必须属于该单据
     *
     * @param dto 所属单据及文件 ID
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @DeleteMapping
    @SaCheckPermission("sys:business-file:delete")
    @Operation(summary = "删除单据文件", description = "批量删除指定单据的文件，所有文件都必须属于该单据")
    public R<Void> remove(@Valid @RequestBody SysFileRemoveDTO dto) {
        sysFileService.remove(dto.owner(), dto.ids());
        return R.ok();
    }
}
