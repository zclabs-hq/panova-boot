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
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.infrastructure.web.FileResponseWriter;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageInboxQueryDTO;
import cn.zclabs.panova.modules.system.application.service.SysMessageDeliveryService;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageInboxFeedVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageInboxSummaryVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageInboxVO;
import cn.zclabs.panova.modules.system.domain.enums.MessageInboxKind;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

/**
 * 我的消息：个人入口，权限 {@code sys:user:me:message} 挂在个人中心下，默认授予普通用户角色；
 * 用户和工作区取自登录上下文，只能看到发给自己的消息
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "我的消息")
@RequestMapping("/sys/message-inbox")
public class SysMessageInboxController {

    /**
     * 铃铛弹层每类通知的条数
     */
    private static final int FEED_SIZE = 10;

    private final SysMessageDeliveryService sysMessageDeliveryService;

    /**
     * 分页查询我的站内信
     *
     * @param queryDTO 分页和筛选条件
     * @return {@link R} 站内信
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @PostMapping("/page")
    @SaCheckPermission("sys:user:me:message")
    @Operation(summary = "分页查询我的消息", description = "当前用户在当前工作区收到的站内信，按收到时间倒序；不返回正文")
    public R<RPage<SysMessageInboxVO>> page(@RequestBody SysMessageInboxQueryDTO queryDTO) {
        return R.ok(sysMessageDeliveryService.pageInbox(queryDTO));
    }

    /**
     * 查询我的消息概况
     *
     * @return {@link R} 未读数、公告弹窗和顶部横幅
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @GetMapping("/summary")
    @SaCheckPermission("sys:user:me:message")
    @ApiLog(ApiLogMode.FAILURE_ONLY)
    @Operation(summary = "查询我的消息概况", description = "消息、公告页签的未读数，以及需要弹出和显示横幅的公告；收件箱变化后前端只重新查询这一个接口")
    public R<SysMessageInboxSummaryVO> summary() {
        return R.ok(sysMessageDeliveryService.getInboxSummary());
    }

    /**
     * 打开一条站内信，第一次打开时记录已读
     *
     * @param id 投递 ID
     * @return {@link R} 站内信，含正文和附件信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @GetMapping("/{id}")
    @SaCheckPermission("sys:user:me:message")
    @Operation(summary = "查看消息", description = "一次返回正文和附件信息；第一次查看时标记已读，保留首次已读时间")
    public R<SysMessageInboxVO> get(@Parameter(description = "投递 ID") @PathVariable Long id) {
        return R.ok(sysMessageDeliveryService.getInboxMessage(id));
    }

    /**
     * 查看或下载本人收到的站内信附件
     *
     * @param id       投递 ID
     * @param fileId   消息中的附件文件 ID
     * @param download 是否以附件方式下载
     * @param response HTTP 响应
     * @throws IOException 文件读取或响应写出失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @GetMapping("/{id}/attachment/{fileId}")
    @SaCheckPermission("sys:user:me:message")
    @Operation(summary = "读取站内信附件", description = "仅本人在当前工作区收到的消息，文件须位于消息附件清单中")
    public void attachment(@Parameter(description = "投递 ID") @PathVariable Long id,
                           @Parameter(description = "文件 ID") @PathVariable Long fileId,
                           @RequestParam(defaultValue = "false") boolean download,
                           HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysMessageDeliveryService.getInboxAttachmentContent(id, fileId), download);
    }

    /**
     * 铃铛弹层的最近通知
     *
     * @return {@link R} 最近的站内信和公告
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @GetMapping("/feed")
    @SaCheckPermission("sys:user:me:message")
    @ApiLog(ApiLogMode.FAILURE_ONLY)
    @Operation(summary = "查询最近通知", description = "最近的站内信和公告各 10 条，不返回正文")
    public R<SysMessageInboxFeedVO> feed() {
        return R.ok(sysMessageDeliveryService.getInboxFeed(FEED_SIZE));
    }

    /**
     * 全部标记已读
     *
     * @param kind 只处理一个页签，为空时站内信和公告都处理
     * @return {@link R} 本次标记的条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @PostMapping("/read-all")
    @SaCheckPermission("sys:user:me:message")
    @Operation(summary = "全部已读", description = "只处理操作时已收到的消息，之后到达的仍为未读；必读和需回执的公告须逐条打开")
    public R<Integer> readAll(@Parameter(description = "页签，为空时全部") @RequestParam(required = false) MessageInboxKind kind) {
        return R.ok(sysMessageDeliveryService.updateInboxAllRead(kind));
    }

    /**
     * 标记一条站内信已读或未读
     *
     * @param id   投递 ID
     * @param read true 标为已读，false 改回未读
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @PostMapping("/{id}/read")
    @SaCheckPermission("sys:user:me:message")
    @Operation(summary = "标记已读或未读", description = "已读的消息保持原已读时间；改回未读时清空已读时间")
    public R<Void> read(@Parameter(description = "投递 ID") @PathVariable Long id,
                        @RequestParam(defaultValue = "true") boolean read) {
        sysMessageDeliveryService.updateInboxReadState(id, read);
        return R.ok();
    }

    /**
     * 站内实时提醒连接；事件只表示“有变化”，前端收到后重新查询未读数和列表
     *
     * @param response 用于关闭 Nginx 对事件流的响应缓冲
     * @return {@link SseEmitter} 连接
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @SaCheckPermission("sys:user:me:message")
    @ApiLog(ApiLogMode.FAILURE_ONLY)
    @Operation(summary = "站内实时提醒", description = "Server-Sent Events；退出、切换租户或登录失效后服务端关闭连接")
    public SseEmitter stream(HttpServletResponse response) {
        // Nginx 默认缓冲代理响应，事件要攒满缓冲区才发给浏览器，这个响应头让它逐条转发
        response.setHeader("X-Accel-Buffering", "no");
        return sysMessageDeliveryService.createInboxStream();
    }
}
