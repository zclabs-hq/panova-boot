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

package cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject;

import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;
import java.util.UUID;

/**
 * log_operation 持久化模型，读写共用且不引入业务审计字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName(value = "log_operation", autoResultMap = true)
public class LogOperationDO extends LogRecordDO {

    @Serial
    private static final long serialVersionUID = 2560208263149808167L;

    /**
     * 业务对象 ID
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String bizId;

    /**
     * 业务单号
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String bizNo;

    /**
     * 操作类型编码，对应 OperationType 落库文本
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String operationType;

    /**
     * 操作内容
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String content;

    /**
     * 操作原因或意见
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String reason;

    /**
     * 操作附加数据，结构按操作类型区分
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String extra;

    /**
     * 关联的入站接口日志 ID
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private UUID apiLogId;

    /**
     * 执行上下文
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String context;

}
