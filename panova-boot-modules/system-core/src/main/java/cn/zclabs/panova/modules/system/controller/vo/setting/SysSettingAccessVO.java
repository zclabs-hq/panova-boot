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

import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 设置组字段访问配置结果
 *
 * @param settingKey   设置组 key
 * @param settingGroup 设置分类编码
 * @param fields       字段访问列表；展示名称和说明由前端字典按 key 解析
 * @param version      定义记录乐观锁版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Schema(title = "设置组字段访问配置结果", description = "接口返回的设置组字段访问配置。")
public record SysSettingAccessVO(
    String settingKey,
    String settingGroup,
    List<Field> fields,
    Integer version) implements Serializable {

    @Serial
    private static final long serialVersionUID = -2475407768757404555L;

    /**
     * 设置字段访问配置结果
     *
     * @param fieldKey 字段 key；前端使用它与设置组 key 拼接后查找展示字典
     * @param access   当前访问级别
     * @param locked   访问级别是否锁定；锁定字段不能调整
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Schema(name = "SysSettingAccessVO.Field", title = "设置字段访问配置结果", description = "接口返回的设置字段访问配置。")
    public record Field(
        String fieldKey,
        SettingFieldAccess access,
        boolean locked) implements Serializable {

        @Serial
        private static final long serialVersionUID = -8013365624105884839L;

    }
}
