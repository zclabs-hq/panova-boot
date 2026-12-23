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
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;

/**
 * 渠道账号数据对象；账号只属于平台，租户工作区也要能读取，因此不加租户条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName("sys_message_channel")
public class SysMessageChannelDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -2215908734451296718L;

    /**
     * 账号编码
     */
    private String code;

    /**
     * 显示名称
     */
    private String name;

    /**
     * 渠道类型
     */
    private String channelType;

    /**
     * 驱动标识
     */
    private String provider;

    /**
     * 非密钥配置 JSON
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String config;

    /**
     * 密钥配置 JSON，值逐项加密
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    @ChangeMasked
    private String secretConfig;

    /**
     * 是否该类型的默认账号，0 否，1 是
     */
    private Integer isDefault;

    /**
     * 每分钟发送上限，为空表示不限；更新时始终写入，清空即取消限制
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer rateLimit;

    /**
     * 状态，0 停用，1 启用
     */
    private Integer status;

    /**
     * 备注
     */
    private String remark;
}
