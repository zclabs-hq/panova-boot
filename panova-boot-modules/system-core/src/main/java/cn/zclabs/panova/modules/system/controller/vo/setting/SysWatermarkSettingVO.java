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
 * 页面水印结果
 *
 * @param enabled     是否启用
 * @param mode        水印模式
 * @param showName    是否显示姓名
 * @param showAccount 是否显示登录账号
 * @param showTenant  是否显示租户名称
 * @param showTime    是否显示当前时间
 * @param timeFormat  时间格式
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Schema(title = "页面水印结果", description = "接口返回的页面水印。")
public record SysWatermarkSettingVO(
    boolean enabled,
    String mode,
    boolean showName,
    boolean showAccount,
    boolean showTenant,
    boolean showTime,
    String timeFormat) implements Serializable {

    @Serial
    private static final long serialVersionUID = 7493279700774840420L;

}
