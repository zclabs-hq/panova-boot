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

import cn.zclabs.panova.infrastructure.persistence.mybatis.InetTypeHandler;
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
 * log_exception 持久化模型，读写共用且不引入业务审计字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName(value = "log_exception", autoResultMap = true)
public class LogExceptionDO extends LogRecordDO {

    @Serial
    private static final long serialVersionUID = 2419565494194477738L;

    /**
     * 来源 IP，INET 列可空；Java 将空白或 unknown 转为 null，其他值按 INET 类型绑定，非法值会导致写入失败
     * 数据变更触发器将缺失或非法地址记为 null
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.OTHER, typeHandler = InetTypeHandler.class)
    private String clientIp;

    /**
     * IP 归属地，允许 null 或空字符串；Java 查询无结果时写入空字符串，IP 为空时不补全
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String clientRegion;

    /**
     * 业务模块名，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String module;

    /**
     * 异常分类编码，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String exceptionType;

    /**
     * 错误码，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String errorCode;

    /**
     * 异常类名，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String exceptionClass;

    /**
     * 根因异常类名，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String rootClass;

    /**
     * 异常消息，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String message;

    /**
     * 堆栈文本，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String stackTrace;

    /**
     * 问题指纹，SHA-256 十六进制，不为空；聚合键是 fingerprint、exception_type、exception_class、module
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String fingerprint;

    /**
     * 附加上下文 JSON 文本，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String context;

}
