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

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * 五张日志表共用的持久化字段，插入时保留 SQL NULL
 * 不使用逻辑删除或自动填充，租户可见范围由 {@code LogQueryGuard} 控制
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Getter
@Setter
public abstract class LogRecordDO implements Serializable {

    @Serial
    private static final long serialVersionUID = 2366483146429763169L;

    /**
     * 记录主键 UUID，不为空；Java 采集时由 LogHeaderDTO.capture 生成；DATA_CHANGE 由触发器 uuidv7() 生成
     */
    @TableId(value = "id", type = IdType.INPUT)
    private UUID id;

    /**
     * 事件时间；Java 采集由调用方传入（接口日志为 endedAt）；DATA_CHANGE 取库上下文，缺省与触发器 recorded_at 相同
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private Instant occurredAt;

    /**
     * 分区键；Java 采集取组装日志公共信息时 Instant.now()，不是 JDBC 提交时刻；DATA_CHANGE 由触发器写 clock_timestamp()
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private Instant recordedAt;

    /**
     * 请求或任务追踪标识，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String traceId;

    /**
     * 归属租户；空表示平台后台或尚未绑定租户
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private Long tenantId;


    /**
     * 真实操作人；无登录上下文时可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private Long actorId;

    /**
     * 操作人姓名或账号，可空
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String actorName;

    /**
     * 来源编码，对应 LogSource 落库文本
     */
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private String source;

}
