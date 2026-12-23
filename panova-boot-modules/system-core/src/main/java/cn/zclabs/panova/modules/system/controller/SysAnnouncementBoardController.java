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
import cn.zclabs.panova.modules.system.application.dto.announcement.SysAnnouncementBoardQueryDTO;
import cn.zclabs.panova.modules.system.application.service.SysAnnouncementService;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementBoardVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

/**
 * 我的公告：个人入口，与我的消息共用权限 {@code sys:user:me:message}；可见范围按当前工作区和发布范围计算
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */

@Validated
@RestController
@Tag(name = "我的公告")
@RequiredArgsConstructor
@RequestMapping("/sys/announcement-board")
public class SysAnnouncementBoardController {

    private final SysAnnouncementService sysAnnouncementService;

    /**
     * 分页查询我能看到的公告
     *
     * @param queryDTO 分页和筛选条件
     * @return {@link R} 公告
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping("/page")
    @SaCheckPermission("sys:user:me:message")
    @Operation(summary = "分页查询我的公告", description = "置顶在前，再按发布时间倒序；不返回正文")
    public R<RPage<SysAnnouncementBoardVO>> page(@RequestBody SysAnnouncementBoardQueryDTO queryDTO) {
        return R.ok(sysAnnouncementService.pageBoard(queryDTO));
    }

    /**
     * 打开一条公告，第一次打开时记录已读
     *
     * @param id 公告 ID
     * @return {@link R} 公告，含正文和附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/{id}")
    @SaCheckPermission("sys:user:me:message")
    @Operation(summary = "查看公告", description = "返回正文；第一次查看时标记已读")
    public R<SysAnnouncementBoardVO> get(@Parameter(description = "公告 ID") @PathVariable Long id) {
        return R.ok(sysAnnouncementService.getBoard(id));
    }

    /**
     * 提交回执
     *
     * @param id 公告 ID
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping("/{id}/receipt")
    @SaCheckPermission("sys:user:me:message")
    @Operation(summary = "提交回执", description = "确认已阅读并知悉，同时记为已读")
    public R<Void> receipt(@Parameter(description = "公告 ID") @PathVariable Long id) {
        sysAnnouncementService.receipt(id);
        return R.ok();
    }

    /**
     * 读取我能看到的公告的附件
     *
     * @param id       公告 ID
     * @param fileId   文件 ID
     * @param download 是否下载
     * @param response HTTP 响应
     * @throws IOException 读取或写出失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/{id}/attachment/{fileId}")
    @SaCheckPermission("sys:user:me:message")
    @Operation(summary = "读取公告附件", description = "公告须可见且在有效期内")
    public void attachment(@Parameter(description = "公告 ID") @PathVariable Long id,
                           @Parameter(description = "文件 ID") @PathVariable Long fileId,
                           @RequestParam(defaultValue = "false") boolean download,
                           HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysAnnouncementService.getBoardAttachmentContent(id, fileId), download);
    }
}
