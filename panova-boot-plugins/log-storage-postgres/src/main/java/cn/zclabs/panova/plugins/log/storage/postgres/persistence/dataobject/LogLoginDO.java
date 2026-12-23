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
 * log_login 持久化模型，读写共用且不引入业务审计字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName(value = "log_login", autoResultMap = true)
public class LogLoginDO extends LogRecordDO {

    @Serial
    private static final long serialVersionUID = 7230995284072770959L;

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
     * 会话标识，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private Long sessionId;

    /**
     * 登录用户主键，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private Long userId;

    /**
     * 登录账号，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String account;

    /**
     * 登录动作编码，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String action;

    /**
     * 结果编码，对应 LogResult 落库文本，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String result;

    /**
     * 错误码，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String errorCode;

    /**
     * 客户端 User-Agent，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String userAgent;

    /**
     * 登录设备，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String loginDevice;

    /**
     * 代入会话标识，非代入可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private Long impersonationSessionId;

    /**
     * 附加上下文 JSON 文本，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String context;

}
