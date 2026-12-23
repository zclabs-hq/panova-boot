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

package cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject;

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeMasked;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 文件存储实例配置持久化对象；平台级表没有 tenant_id 列
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName(value = "sys_file_storage", excludeProperty = {"tenantId"})
public class SysFileStorageDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -1453961785011602349L;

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
     * 密钥配置 JSON，各字段值分别加密，字段名保留明文
     */
    @ChangeMasked
    private String secretConfig;

    /**
     * 是否平台默认存储
     */
    private Integer isDefault;

    /**
     * 状态
     */
    private Integer status;

    /**
     * 备注
     */
    private String remark;
}
