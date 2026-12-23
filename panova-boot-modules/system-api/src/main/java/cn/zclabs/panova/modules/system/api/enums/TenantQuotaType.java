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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 租户配额种类，增加种类时同时接入计量和写入校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@ContractEnum
@RequiredArgsConstructor
public enum TenantQuotaType {
    /**
     * 启用成员数量
     */
    MEMBER_COUNT("member.count", false),
    /**
     * 持久文件总字节数
     */
    FILE_STORAGE_BYTES("file.storage-bytes", false),
    /**
     * 每月成功受理的短信投递数
     */
    SMS_MONTHLY("message.sms-monthly", true),
    /**
     * 每月成功受理的邮件投递数
     */
    EMAIL_MONTHLY("message.email-monthly", true);

    /**
     * 配额编码
     */
    private final String code;
    /**
     * 是否按月累计
     */
    private final boolean monthly;

    /**
     * 按编码查找种类
     *
     * @param code 配额编码
     * @return {@link TenantQuotaType} 种类，不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public static TenantQuotaType of(String code) {
        return Arrays.stream(values()).filter(type -> type.code.equals(code)).findFirst().orElse(null);
    }
}
