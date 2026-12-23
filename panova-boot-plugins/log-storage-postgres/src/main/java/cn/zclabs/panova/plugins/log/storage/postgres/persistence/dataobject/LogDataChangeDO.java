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
import org.apache.ibatis.type.ArrayTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;

/**
 * log_data_change 读模型，不继承 BaseDO；时间由库触发器写入，不是 Java 组装日志时的 Instant.now()
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName(value = "log_data_change", autoResultMap = true)
public class LogDataChangeDO extends LogRecordDO {

    @Serial
    private static final long serialVersionUID = 3990801954167084562L;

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
     * 被变更的物理表名，不为空
     */
    private String tableName;

    /**
     * 被变更行的主键文本，不为空
     */
    private String rowId;

    /**
     * 变更种类 INSERT/UPDATE/DELETE
     */
    private String changeKind;

    /**
     * 变更列名，对应 TEXT[]，不为空
     */
    @TableField(typeHandler = ArrayTypeHandler.class)
    private String[] changedFields;

    /**
     * 变更明细，JSONB 数组文本，含字段名及前后值或遮罩信息，不为空
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String changes;

    /**
     * 附加上下文 JSON 文本，不为空
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String context;

}
