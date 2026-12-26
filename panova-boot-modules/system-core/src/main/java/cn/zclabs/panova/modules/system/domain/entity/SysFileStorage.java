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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.util.FlagUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 平台文件存储配置，code 和 provider 创建后不可修改
 * secretConfig 的值逐项加密，键名保持明文
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysFileStorage extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 2187705315064815215L;

    /**
     * 存储唯一标识，供文件记录和租户配置引用
     */
    private String code;

    /**
     * 显示名称
     */
    private String name;

    /**
     * 驱动标识
     */
    private String provider;

    /**
     * 非密钥配置 JSON
     */
    private String config;

    /**
     * 密钥配置 JSON，各字段值分别加密，字段名保留明文；可为空
     */
    private String secretConfig;

    /**
     * 是否平台默认存储：0-否 1-是
     */
    private Integer isDefault;

    /**
     * 状态：0-停用 1-启用
     */
    private Integer status;

    /**
     * 备注
     */
    private String remark;

    /**
     * 是否可接收新上传
     *
     * @return {@code boolean} 启用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public boolean isEnabled() {
        return CommonStatus.ENABLED.matches(status);
    }

    /**
     * 是否平台默认存储
     *
     * @return {@code boolean} 默认存储时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public boolean isDefaultStorage() {
        return FlagUtils.isTrue(isDefault);
    }
}
