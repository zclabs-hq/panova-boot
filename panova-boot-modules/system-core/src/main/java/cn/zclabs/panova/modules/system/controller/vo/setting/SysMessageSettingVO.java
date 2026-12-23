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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 消息与邮件设置结果
 *
 * @param accessUrl                系统访问地址
 * @param emailLogoFileId          邮件页眉 Logo 的文件 ID
 * @param emailCompanyName         邮件页眉显示的公司名称
 * @param emailFooter              邮件页脚文字
 * @param attachmentMaxCount       单封邮件的附件数量上限
 * @param attachmentMaxTotalMb     单封邮件的附件总大小上限，单位 MiB
 * @param tenantExpiryReminderDays 租户到期前的站内提醒天数
 * @param deliveryRetentionDays    业务消息和手动消息的发送明细保留天数，0 表示不清理
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Schema(title = "消息与邮件设置结果", description = "接口返回的消息与邮件设置。")
public record SysMessageSettingVO(
    @Schema(title = "系统访问地址", description = "用于生成邮件中的查看链接，未配置时省略查看按钮")
    String accessUrl,
    @Schema(title = "邮件 Logo 文件 ID", description = "邮件页眉 Logo 对应的文件编号，图片以内嵌附件形式展示")
    Long emailLogoFileId,
    @Schema(title = "邮件公司名称", description = "邮件页眉展示的公司名称，未配置时默认取租户名称")
    String emailCompanyName,
    @Schema(title = "邮件页脚", description = "邮件页脚的补充文字，如地址和联系方式")
    String emailFooter,
    @Schema(title = "邮件附件数量上限", description = "单封邮件允许携带的附件数量上限")
    int attachmentMaxCount,
    @Schema(title = "邮件附件总大小上限", description = "单封邮件附件的总大小上限，单位 MiB")
    int attachmentMaxTotalMb,
    @Schema(title = "发送明细保留天数", description = "业务消息和手动消息的发送明细保留天数，0 表示不清理")
    int deliveryRetentionDays,
    @Schema(title = "租户到期提醒天数", description = "在到期前多少天发送站内提醒，0 表示到期当天，空列表表示不提醒")
    java.util.List<Integer> tenantExpiryReminderDays) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1683092257764120931L;

}
