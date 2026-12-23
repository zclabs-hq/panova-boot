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

package cn.zclabs.panova.modules.system.domain.setting;

import cn.zclabs.panova.common.constants.Chars;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;

import java.util.Set;

/**
 * 平台与租户的消息邮件设置
 * 未配置访问地址时省略邮件查看按钮，Logo 为内嵌文件图片，公司名称默认取租户名称
 *
 * @param accessUrl                系统访问地址，例如 {@code https://erp.example.com}，不含路由
 * @param emailLogoFileId          邮件页眉 Logo 的文件 ID
 * @param emailCompanyName         邮件页眉显示的公司名称
 * @param emailFooter              邮件页脚文字，例如地址和联系方式，显示在固定的自动发送说明下方
 * @param attachmentMaxCount       单封邮件的附件数量上限
 * @param attachmentMaxTotalMb     单封邮件的附件总大小上限，单位 MiB
 * @param tenantExpiryReminderDays 租户到期前的站内提醒天数，零表示到期当天
 * @param deliveryRetentionDays    业务消息和手动消息的发送明细保留天数，超过后由清理任务删除，公告的个人状态不受影响；0 表示不清理
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Builder
public record MessageSetting(
    @Size(max = 300) @Pattern(regexp = "^$|^https?://[^\\s?#]+$") String accessUrl,
    Long emailLogoFileId,
    @Size(max = 100) String emailCompanyName,
    @Size(max = 500) String emailFooter,
    @Min(1) @Max(MAX_ATTACHMENT_COUNT) int attachmentMaxCount,
    @Min(1) @Max(MAX_ATTACHMENT_TOTAL_MB) int attachmentMaxTotalMb,
    @Min(0) @Max(MAX_RETENTION_DAYS) int deliveryRetentionDays,
    @jakarta.validation.constraints.NotNull @Size(max = 30)
    java.util.List<@jakarta.validation.constraints.NotNull @Min(0) @Max(365) Integer> tenantExpiryReminderDays) {

    /**
     * 设置组 key
     */
    public static final String SETTING_KEY = "system.message";

    /**
     * 附件数量上限的最大取值
     */
    public static final int MAX_ATTACHMENT_COUNT = 20;

    /**
     * 附件总大小上限的最大取值，常见邮件服务的单封上限在 25 MiB 左右，留出编码膨胀余量
     */
    public static final int MAX_ATTACHMENT_TOTAL_MB = 20;

    /**
     * 发送明细保留天数的最大取值
     */
    public static final int MAX_RETENTION_DAYS = 3650;

    /**
     * 邮件 Logo 允许的图片格式，主流邮件客户端都能显示
     */
    public static final Set<String> EMAIL_LOGO_TYPES = Set.of("image/png", "image/jpeg", "image/gif");

    /**
     * 邮件 Logo 的大小上限，单位 KiB；Logo 随每封邮件内嵌发送，限制大小以免邮件过大
     */
    public static final int EMAIL_LOGO_MAX_KB = 512;

    /**
     * 邮件 Logo 的大小上限，单位字节，由 {@link #EMAIL_LOGO_MAX_KB} 换算
     */
    public static final long EMAIL_LOGO_MAX_BYTES = EMAIL_LOGO_MAX_KB * 1024L;

    /**
     * 每 MiB 的字节数
     */
    private static final long BYTES_PER_MB = 1024L * 1024;

    /**
     * 获取内置默认值：不生成按钮，最多 10 个附件、合计 10 MiB，发送明细不清理
     *
     * @return {@link MessageSetting} 默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static MessageSetting defaultSetting() {
        return MessageSetting.builder()
            .accessUrl(Chars.EMPTY)
            .emailCompanyName(Chars.EMPTY)
            .emailFooter(Chars.EMPTY)
            .attachmentMaxCount(10)
            .attachmentMaxTotalMb(10)
            .deliveryRetentionDays(0)
            .tenantExpiryReminderDays(java.util.List.of(7, 1))
            .build();
    }

    /**
     * 附件总大小的字节上限
     *
     * @return {@code long} 字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @JsonIgnore
    public long attachmentMaxTotalBytes() {
        return attachmentMaxTotalMb * BYTES_PER_MB;
    }

    /**
     * 去掉末尾斜杠的系统访问地址
     *
     * @return {@link String} 访问地址，未设置时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @JsonIgnore
    public String baseUrl() {
        String url = StringUtils.trimToNull(accessUrl);
        return Strings.CS.removeEnd(url, Chars.SLASH);
    }

    /**
     * 判断文件格式能否作为邮件 Logo
     *
     * @param mimeType 文件 MIME 类型
     * @return {@code boolean} true 表示是允许的图片格式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static boolean isEmailLogoType(String mimeType) {
        return mimeType != null && EMAIL_LOGO_TYPES.contains(mimeType);
    }
}
