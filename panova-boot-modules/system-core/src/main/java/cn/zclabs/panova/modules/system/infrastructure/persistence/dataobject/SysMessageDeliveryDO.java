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

import cn.zclabs.panova.common.entity.HasTenant;
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 投递表映射，无逻辑删除和乐观锁，查询按工作区与用户显式限定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName("sys_message_delivery")
public class SysMessageDeliveryDO implements Serializable, HasTenant {

    @Serial
    private static final long serialVersionUID = -8031462657264193840L;

    /**
     * 主键 ID
     */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 所属消息
     */
    private Long messageId;

    /**
     * 冗余的消息来源
     */
    private String sourceType;

    /**
     * 渠道
     */
    private String channel;

    /**
     * 接收人类型
     */
    private String receiverType;

    /**
     * 内部用户 ID
     */
    private Long userId;

    /**
     * 接收人名称
     */
    private String receiverName;

    /**
     * 去重键
     */
    private String receiverKey;

    /**
     * 接收地址密文
     */
    private String addressCipher;

    /**
     * 地址脱敏值
     */
    private String addressMask;

    /**
     * 渲染语言
     */
    private String locale;

    /**
     * 标题或邮件主题
     */
    private String title;

    /**
     * 正文
     */
    private String content;

    /**
     * 纯文本摘要
     */
    private String summary;

    /**
     * 固定的渠道账号
     */
    private String channelCode;

    /**
     * 外部渠道请求快照，JSON 对象
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String payloadSnapshot;

    /**
     * 状态
     */
    private String status;

    /**
     * 已尝试次数
     */
    private Integer attemptCount;

    /**
     * 下次尝试时间
     */
    private Instant nextAttemptAt;

    /**
     * 服务商消息 ID
     */
    private String providerMessageId;

    /**
     * 站内信写入时间，或渠道受理时间
     */
    private Instant sentAt;

    /**
     * 错误摘要
     */
    private String lastError;

    /**
     * 已读时间
     */
    private Instant readAt;

    /**
     * 回执时间
     */
    private Instant receiptAt;

    /**
     * 所属租户，与消息一致
     */
    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private Long tenantId;

    /**
     * 创建时间，插入时由数据库默认值写入
     */
    private Instant createdAt;

    /**
     * 更新时间，插入时由数据库默认值写入
     */
    private Instant updatedAt;
}
