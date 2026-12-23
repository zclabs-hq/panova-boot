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
 * 系统外观结果
 *
 * @param systemTitle   系统标题
 * @param copyrightText 版权信息
 * @param showCopyright 是否展示版权信息
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Schema(title = "系统外观结果", description = "接口返回的系统外观。")
public record SystemAppearanceSettingVO(String systemTitle, String copyrightText,
                                        boolean showCopyright) implements Serializable {

    @Serial
    private static final long serialVersionUID = 2878637565410824526L;

}
