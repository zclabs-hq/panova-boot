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

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportSubmitCommandDTO;
import cn.zclabs.panova.modules.system.application.service.SysImportApiService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 统一数据导入接口
 * <p>
 * 接收导入提交指令与上传文件列表，由 {@link SysImportApiService} 按模板与导入器校验权限、格式、签名与并发上限后登记后台任务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@RestController
@Tag(name = "统一导入")
@RequestMapping("/sys/import")
@RequiredArgsConstructor
public class SysImportController {

    private final SysImportApiService sysImportApiService;

    /**
     * 统一提交多文件导入任务
     *
     * @param command 导入提交指令
     * @param files   上传文件列表
     * @return {@link R} 后台导入任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @SaCheckLogin
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "提交导入任务", description = "校验权限、导入模板与文件签名后登记异步导入任务")
    public R<Long> submit(@RequestPart("command") @Valid ImportSubmitCommandDTO command,
                          @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return R.ok(sysImportApiService.submitMultipart(command, files));
    }
}
