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
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.web.FileResponseWriter;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileShareDTO;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileOverviewVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageOptionVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.infrastructure.file.FileThumbnailGenerator;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileShareLinkDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

/**
 * 文件管理接口，按文件自己的数据范围操作；原件和缩略图直接输出二进制，不包装为 JSON
 * <p>
 * 按单据操作文件的接口见 {@link SysBusinessFileController}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
@RestController
@Tag(name = "文件管理")
@RequestMapping("/sys/file")
@RequiredArgsConstructor
public class SysFileController {

    private final SysFileService sysFileService;

    /**
     * 在当前工作区和数据范围内分页查询文件
     *
     * @param query 分页及筛选条件
     * @return {@link R} 文件分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @PostMapping("/page")
    @SaCheckPermission("sys:file:page")
    @Operation(summary = "文件管理", description = "在当前工作区授权范围内筛选原件")
    public R<RPage<SysFileVO>> page(@Valid @RequestBody SysFileQueryDTO query) {
        return R.ok(sysFileService.page(query));
    }

    /**
     * 按分类和存储统计当前可见的文件数量和大小
     *
     * @return {@link R} 统计结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @PostMapping("/overview")
    @SaCheckPermission("sys:file:page")
    @Operation(summary = "文件统计", description = "按类型和存储统计当前可见文件的数量与大小")
    public R<List<SysFileOverviewVO>> overview() {
        return R.ok(sysFileService.getOverview());
    }

    /**
     * 列出未删除的存储配置及分享时长上限，包含已停用的配置，不含路径、地址或凭据
     *
     * @return {@link R} 存储选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @PostMapping("/storage/options")
    @SaCheckPermission("sys:file:page")
    @Operation(summary = "文件存储选项", description = "列出未删除的存储配置及分享时长上限，包含已停用的配置，不含路径、地址或凭据")
    public R<List<SysFileStorageOptionVO>> storageOptions() {
        return R.ok(sysFileService.listStorageOptions());
    }

    /**
     * 列出当前可见文件中出现过的来源编码
     *
     * @return {@link R} 来源编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @PostMapping("/business/options")
    @SaCheckPermission("sys:file:page")
    @Operation(summary = "文件来源选项", description = "列出当前可见文件中出现过的业务来源编码")
    public R<List<String>> businessOptions() {
        return R.ok(sysFileService.listBusinessSources());
    }

    /**
     * 批量逻辑删除文件，原件由清理任务物理删除
     *
     * @param ids 文件 ID
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @DeleteMapping
    @SaCheckPermission("sys:file:delete")
    @Operation(summary = "删除文件", description = "按文件 ID 批量逻辑删除文件，原件由清理任务物理删除")
    public R<Void> remove(@RequestBody List<Long> ids) {
        sysFileService.remove(null, ids);
        return R.ok();
    }

    /**
     * 生成指定时长的分享链接；链接不保存，响应禁止缓存
     *
     * @param dto      文件 ID 和分享秒数
     * @param response HTTP 响应
     * @return {@link R} 链接及到期时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @PostMapping("/share")
    @SaCheckPermission("sys:file:share")
    @Operation(summary = "分享文件", description = "生成指定有效期的文件链接")
    public R<FileShareLinkDTO> share(@Valid @RequestBody SysFileShareDTO dto, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
        return R.ok(sysFileService.share(dto));
    }

    /**
     * 输出原件，支持单段 Range
     *
     * @param id       文件 ID
     * @param range    可选单段字节范围
     * @param download 是否以附件方式下载
     * @param response HTTP 响应
     * @throws IOException 文件读取或响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @GetMapping("/content/{id}")
    @SaCheckPermission("sys:file:download")
    @Operation(summary = "读取文件内容", description = "支持预览、下载和单段 Range 请求")
    public void content(@PathVariable Long id, @RequestHeader(value = "Range", required = false) String range,
                        @RequestParam(defaultValue = "false") boolean download, HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysFileService.getContent(id, null, range, download), download);
    }

    /**
     * 输出图片缩略图，首次访问时生成；浏览器可私有缓存一天
     *
     * @param id       文件 ID
     * @param response HTTP 响应
     * @throws IOException 响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @GetMapping("/thumbnail/{id}")
    @SaCheckPermission("sys:file:download")
    @Operation(summary = "读取文件缩略图", description = "仅支持图片，返回 JPEG")
    public void thumbnail(@PathVariable Long id, HttpServletResponse response) throws IOException {
        FileResponseWriter.writeCachedImage(response, sysFileService.getThumbnail(id), FileThumbnailGenerator.MIME_TYPE);
    }
}
