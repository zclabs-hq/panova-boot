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
 * 消息场景配置数据对象；平台行和租户行同表，仓储显式按工作区过滤
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName("sys_message_scene")
public class SysMessageSceneDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 8817250934617784301L;

    /**
     * 场景编码
     */
    private String sceneCode;

    /**
     * 显示名称
     */
    private String name;

    /**
     * 渠道及账号 JSON 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String channels;

    /**
     * 接收人规则 JSON 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String receiverRules;

    /**
     * 关联的模板编码 JSON 数组；更新时始终写入，清空即恢复继承
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class,
        updateStrategy = FieldStrategy.ALWAYS)
    private String templateCodes;

    /**
     * 默认模板编码；更新时始终写入，清空即使用场景的预置模板
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String defaultTemplateCode;

    /**
     * 重试设置 JSON 对象
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String retryPolicy;

    /**
     * 状态，0 停用，1 启用
     */
    private Integer status;

    /**
     * 备注；更新时始终写入，清空即删除原备注
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
}
