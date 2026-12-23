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
 * 消息数据对象，映射 sys_message 表
 * <p>
 * 后台准备在平台身份下领取各工作区的消息，再切换到消息所属工作区处理；查询由仓储按工作区显式限定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName("sys_message")
public class SysMessageDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 4471982035716620491L;

    /**
     * 来源：BUSINESS、MANUAL、ANNOUNCEMENT
     */
    private String sourceType;

    /**
     * 来源 ID
     */
    private Long sourceId;

    /**
     * 场景编码
     */
    private String sceneCode;

    /**
     * 发送方指定的模板编码；为空，或已不在场景的可用模板中时，使用场景的默认模板
     */
    private String templateCode;

    /**
     * 分类
     */
    private String category;

    /**
     * 优先级
     */
    private String priority;

    /**
     * 幂等键
     */
    private String bizKey;

    /**
     * 发送时保存的具体标题
     */
    private String title;

    /**
     * 业务变量，JSON 对象
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String variables;

    /**
     * 人员基准，JSON 对象
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String related;

    /**
     * 外部联系人，JSON 对象，地址加密
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String contacts;

    /**
     * 业务代码补入的接收人，JSON 对象，外部地址加密
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String extraReceivers;

    /**
     * 手动发送本次选择的范围，JSON 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String receiverRulesOverride;

    /**
     * 本次选择的渠道，JSON 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String requestedChannels;

    /**
     * 手动发送的内容，JSON 对象
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String manualContent;

    /**
     * 组织基准：单据所属组织
     */
    private Long anchorOrgId;

    /**
     * 组织基准：单据所属部门
     */
    private Long anchorDeptId;

    /**
     * 站内信跳转目标，JSON 对象
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String action;

    /**
     * 消息附件文件 ID，JSON 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String attachmentFileIds;

    /**
     * 操作人 ID
     */
    private Long operatorId;

    /**
     * 计划发送时间
     */
    private Instant sendAt;

    /**
     * 最近一次成功发送时间
     */
    private Instant sentAt;

    /**
     * 状态
     */
    private String status;

    /**
     * 接收人数
     */
    private Integer receiverCount;

    /**
     * 成功投递数
     */
    private Integer successCount;

    /**
     * 失败投递数
     */
    private Integer failedCount;

    /**
     * 错误摘要，重新准备成功后清空
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String lastError;
}
