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

package cn.zclabs.panova.modules.system.controller.vo.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 当前用户可选时区
 *
 * @param id     地区时区标识，不使用显示名或偏移量充当标识
 * @param name   按当前语言给出的时区名称
 * @param offset 该时区此刻的偏移，例如 {@code +08:00}
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Builder
@Schema(title = "时区选项", description = "当前用户可以保存的时区。标识用 id，名称只用于展示。")
public record SysUserTimeZoneOptionVO(String id, String name, String offset) implements Serializable {

    @Serial
    private static final long serialVersionUID = -8684766625849620044L;

}
