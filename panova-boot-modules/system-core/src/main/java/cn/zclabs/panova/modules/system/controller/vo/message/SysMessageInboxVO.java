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

package cn.zclabs.panova.modules.system.controller.vo.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 我的消息中的一条站内信；列表不返回正文，详情才返回
 *
 * @param id           投递 ID
 * @param sourceType   来源
 * @param sceneCode    场景编码
 * @param category     分类
 * @param priority     优先级
 * @param title        标题
 * @param summary      纯文本摘要
 * @param content      正文，只在详情返回
 * @param actionRoute  跳转路由
 * @param actionParams 跳转参数
 * @param readAt       已读时间
 * @param createdAt    收到时间
 * @param attachments  附件，只在详情返回
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Builder(toBuilder = true)
@Schema(title = "我的消息")
public record SysMessageInboxVO(
    @Schema(title = "投递 ID") Long id,
    @Schema(title = "来源", example = "BUSINESS") String sourceType,
    @Schema(title = "场景编码") String sceneCode,
    @Schema(title = "分类", example = "BUSINESS") String category,
    @Schema(title = "优先级", example = "NORMAL") String priority,
    @Schema(title = "标题") String title,
    @Schema(title = "摘要", description = "纯文本，用于列表") String summary,
    @Schema(title = "正文", description = "HTML，只在详情返回") String content,
    @Schema(title = "跳转路由") String actionRoute,
    @Schema(title = "跳转参数") Map<String, Object> actionParams,
    @Schema(title = "已读时间") Instant readAt,
    @Schema(title = "收到时间") Instant createdAt,
    @Schema(title = "附件", description = "只在详情返回") List<Attachment> attachments) {

    /**
     * 业务授权通过后补齐附件信息，保留原消息与已读状态
     *
     * @param value 已核对工作区和文件状态的附件
     * @return {@link SysMessageInboxVO} 包含附件信息的详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public SysMessageInboxVO withAttachments(List<Attachment> value) {
        return toBuilder().attachments(value).build();
    }

    /**
     * 站内信附件；文件不可用时只保留引用，不返回文件元数据
     *
     * @param id        文件 ID
     * @param name      原始文件名
     * @param sizeBytes 文件大小
     * @param available 文件是否仍可读取
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @Schema(name = "SysMessageInboxVO.Attachment", title = "站内信附件")
    public record Attachment(
        @Schema(title = "文件 ID") Long id,
        @Schema(title = "原始文件名") String name,
        @Schema(title = "文件大小") Long sizeBytes,
        @Schema(title = "是否可读取") boolean available) {
    }
}
