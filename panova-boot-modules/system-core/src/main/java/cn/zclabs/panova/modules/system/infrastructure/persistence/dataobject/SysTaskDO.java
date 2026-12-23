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

import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;
import java.time.Instant;

/**
 * 后台任务持久化映射，对应 sys_task
 * <p>
 * 经过租户拦截器；平台身份下不追加租户条件，面向用户的查询由仓储按工作区和发起人显式限定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Getter
@Setter
@TableName("sys_task")
public class SysTaskDO extends BaseDO {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = -8117517911794062052L;

    /**
     * 任务类型键，模块:编码
     */
    private String type;

    /**
     * 状态，取值见 TaskStatus
     */
    private String status;

    /**
     * 关联单据的业务模块，可为空
     */
    private String businessModule;

    /**
     * 关联单据的业务类型，可为空
     */
    private String businessType;

    /**
     * 关联单据的记录 ID，可为空
     */
    private Long businessId;

    /**
     * 关联单据的单号，可为空
     */
    private String businessNo;

    /**
     * 处理对象总数
     */
    private Integer total;

    /**
     * 成功数
     */
    private Integer succeeded;

    /**
     * 失败数
     */
    private Integer failed;

    /**
     * 任务输入，JSON 对象
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String payload;

    /**
     * 结构化结果，JSON 对象
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String result;

    /**
     * 结果文件 ID，可为空
     */
    private Long resultFileId;

    /**
     * 整体失败原因的 i18n 键，可为空
     */
    private String errorCode;

    /**
     * 到期时间，可为空
     */
    private Instant expiresAt;

    /**
     * 开始时间
     */
    private Instant startedAt;

    /**
     * 最近心跳时间
     */
    private Instant heartbeatAt;

    /**
     * 结束时间
     */
    private Instant finishedAt;
}
