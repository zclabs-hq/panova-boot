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

package cn.zclabs.panova.modules.system.controller.vo.file;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 已启用的存储驱动及其配置项，前端据此渲染存储配置表单
 *
 * @param provider 驱动标识
 * @param fields   配置项，按展示顺序排列
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public record SysFileStorageDriverVO(String provider, List<Field> fields) {

    /**
     * 驱动配置项；显示名称由前端按驱动和键翻译
     *
     * @param key          配置键
     * @param type         取值类型：TEXT、URL、BOOLEAN
     * @param required     是否必填
     * @param secret       是否密钥
     * @param defaultValue 默认值，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Schema(name = "SysFileStorageDriverVO.Field")
    public record Field(String key, String type, boolean required, boolean secret, String defaultValue) {
    }
}
