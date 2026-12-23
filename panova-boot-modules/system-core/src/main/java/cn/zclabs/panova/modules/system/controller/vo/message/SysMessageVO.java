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

import cn.zclabs.panova.common.core.BaseVO;
import cn.zclabs.panova.common.enums.MessageChannel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;
import java.util.List;

/**
 * 发送记录中的一条消息
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "发送记录", description = "消息的来源、发送时间、投递结果和所属工作区")
public class SysMessageVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = -6609402155803861731L;

    /**
     * 来源
     */
    @Schema(title = "来源", description = "BUSINESS 表示业务事件，MANUAL 表示手动发送，ANNOUNCEMENT 表示公告", example = "MANUAL")
    private String sourceType;

    /**
     * 场景编码
     */
    @Schema(title = "场景编码", description = "生成消息的场景唯一编码", example = "system.manual")
    private String sceneCode;

    /**
     * 场景名称，由应用服务按当前语言回填
     */
    @Schema(title = "场景名称", description = "按当前语言返回的场景名称，未找到名称时返回场景编码")
    private String sceneName;

    /**
     * 分类
     */
    @Schema(title = "分类", description = "BUSINESS 业务通知、SYSTEM 系统通知、SECURITY 安全通知、MARKETING 营销通知", example = "SYSTEM")
    private String category;

    /**
     * 优先级
     */
    @Schema(title = "优先级", description = "NORMAL 表示普通，IMPORTANT 表示重要，URGENT 表示紧急", example = "NORMAL")
    private String priority;


    /**
     * 消息主表保存的具体标题，尚未生成时为空
     */
    @Schema(title = "消息标题", description = "消息保存的具体标题，尚未生成时为空")
    private String title;

    /**
     * 本次选择的渠道，业务未限定时为空
     */
    @Schema(title = "本次选择的渠道", description = "本次发送指定的渠道列表，为空时由场景和设置决定")
    private List<MessageChannel> requestedChannels;


    /**
     * 计划发送时间
     */
    @Schema(title = "计划发送时间", description = "消息计划开始发送的时间")
    private Instant sendAt;

    /**
     * 最近一次成功发送时间，尚未发送时为空
     */
    @Schema(title = "实际发送时间", description = "最近一次成功发送的时间，公告消息为实际发布时间；尚无成功记录时为空")
    private Instant sentAt;

    /**
     * 状态
     */
    @Schema(title = "状态", description = "消息当前处理状态，按各渠道投递结果汇总", example = "COMPLETED")
    private String status;

    /**
     * 接收人数
     */
    @Schema(title = "接收人数", description = "本条消息的接收人数量，同一接收人可对应多个渠道投递")
    private Integer receiverCount;

    /**
     * 成功投递数
     */
    @Schema(title = "成功投递数", description = "各接收人、各渠道中成功投递的总数")
    private Integer successCount;

    /**
     * 失败投递数
     */
    @Schema(title = "失败投递数", description = "各接收人、各渠道中失败投递的总数")
    private Integer failedCount;

    /**
     * 错误摘要
     */
    @Schema(title = "错误摘要", description = "消息处理失败时记录的错误简述")
    private String lastError;
    /**
     * 发送所属租户，平台为空
     */
    @Schema(title = "所属租户 ID", description = "消息所属租户的唯一编号，平台消息为空")
    private Long tenantId;

    /**
     * 发送所属租户名称
     */
    @Schema(title = "所属租户名称", description = "消息所属租户的显示名称，平台消息或租户已不存在时为空")
    private String tenantName;

    /**
     * 是否属于当前工作区，仍需具体操作权限
     */
    @Schema(title = "当前工作区记录", description = "true 表示消息属于当前工作区，取消、改期或重试仍需对应操作权限")
    private boolean writable;

}
