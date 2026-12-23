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

package cn.zclabs.panova.modules.system.domain.model;

import org.apache.commons.lang3.StringUtils;

/**
 * 邮件布局的页眉和页脚，取自工作区的消息设置
 *
 * @param companyName 页眉显示的公司名称，为空时只在有 Logo 时显示页眉
 * @param logo        是否在页眉显示 Logo；Logo 作为内嵌图片随邮件发送
 * @param footer      页脚文字，显示在固定的自动发送说明下方；为空时只显示该说明
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
public record MessageEmailBrand(String companyName, boolean logo, String footer) {

    /**
     * 只有公司名称的布局
     *
     * @param companyName 公司名称
     * @return {@link MessageEmailBrand} 布局
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public static MessageEmailBrand of(String companyName) {
        return new MessageEmailBrand(companyName, false, null);
    }

    /**
     * 是否需要显示页眉
     *
     * @return {@code boolean} 有公司名称或 Logo 时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public boolean hasHeader() {
        return logo || StringUtils.isNotBlank(companyName);
    }
}
