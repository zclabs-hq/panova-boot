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
import java.time.Instant;

/**
 * log_api 持久化模型，读写共用且不引入业务审计字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName(value = "log_api", autoResultMap = true)
public class LogApiDO extends LogRecordDO {

    @Serial
    private static final long serialVersionUID = -8914686900771150303L;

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
     * 接口名称
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String actionName;

    /**
     * 接口权限码列表
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String permissionCodes;

    /**
     * 入站或出站，对应 LogApiDirection 编码
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String direction;

    /**
     * 调用开始时间，与 occurredAt（endedAt）分开保存，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private Instant startedAt;

    /**
     * HTTP 方法，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String method;

    /**
     * 无查询串的实际 URI 路径
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String path;

    /**
     * 入站取 BEST_MATCHING_PATTERN；缺失为 null，不回退 path；非空时截断到上限；出站为 null
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String route;

    /**
     * 出站调用的主机名，显式指定正数端口时附加端口；入站为 null
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String peer;

    /**
     * HTTP 状态码，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private Integer httpStatus;

    /**
     * 业务响应码，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String bizCode;

    /**
     * 结果编码，对应 LogResult 落库文本，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String result;

    /**
     * 耗时，单位毫秒，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private Integer durationMs;

    /**
     * 请求头 JSON 文本，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String requestHeaders;

    /**
     * 查询参数 JSON 文本，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String queryParams;

    /**
     * 请求正文，可能已截断或脱敏，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String requestBody;

    /**
     * 响应头 JSON 文本，不为空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String responseHeaders;

    /**
     * 响应正文，可能已截断或脱敏，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String responseBody;

    /**
     * 正文采集/截断/跳过元数据与 header、query 计数的 JSON，不为空；出站另有 response_read.eof/partial/error
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String capture;

    /**
     * 执行上下文
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String context;
}
