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

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeIgnored;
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
import java.time.Instant;

/**
 * 公告数据对象，映射 sys_announcement 表
 * <p>
 * 租户用户要读取投放到本租户的平台公告，后台发布也在平台身份下扫描各工作区，查询由仓储按工作区显式限定
 * <p>
 * 修改都先读出完整公告再按 ID 和版本号整行写回，可清空的字段标为 {@link FieldStrategy#ALWAYS}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName("sys_announcement")
public class SysAnnouncementDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -3846092157720915524L;

    /**
     * 公告编号
     */
    private String announcementNo;

    /**
     * 标题
     */
    private String title;

    /**
     * 摘要，清空后为空
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String summary;

    /**
     * 栏目，清空后不归入任何栏目
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String sectionCode;

    /**
     * 紧急程度
     */
    private String urgency;

    /**
     * 发布部门 ID，清空后不显示发布部门
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long publishDeptId;

    /**
     * 发布部门名称，清空后不显示发布部门
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String publishDeptName;

    /**
     * 清洗后的正文 HTML
     */
    private String content;

    /**
     * 附件文件 ID，JSON 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String attachmentFileIds;

    /**
     * 发布范围，JSON 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String receiverScope;

    /**
     * 锁定接收人：0 否，1 是
     */
    private Integer lockReceiverFlag;

    /**
     * 平台公告的投放租户；租户公告为空，修改时随投放设置一起清空
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String targetTenantMode;

    /**
     * 平台公告指定投放的租户，JSON 数组；不是指定租户时清空
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class,
        updateStrategy = FieldStrategy.ALWAYS)
    private String targetTenantIds;

    /**
     * 平台公告在租户中面向的人员；租户公告为空，修改时随投放设置一起清空
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String targetMemberType;

    /**
     * 阅读要求
     */
    private String readRequirement;

    /**
     * 统一回执截止时间，清空后不设截止
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Instant receiptDeadline;

    /**
     * 展示方式，JSON 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String displayModes;

    /**
     * 置顶：0 否，1 是
     */
    private Integer topFlag;

    /**
     * 置顶到期时间，清空后一直置顶到取消
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Instant topUntil;

    /**
     * 发布提醒渠道，JSON 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String notifyChannels;

    /**
     * 定时发布时间，清空后发布时立即生效
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Instant scheduledAt;

    /**
     * 最近一次发布错误，修改预约、重新发布或发布成功后清空
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    @ChangeIgnored
    private String publishError;

    /**
     * 过期时间，清空后不会过期
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Instant expireAt;

    /**
     * 状态
     */
    private String status;

    /**
     * 实际发布时间
     */
    private Instant publishedAt;

    /**
     * 撤回时间
     */
    private Instant withdrawnAt;

    /**
     * 撤回原因，撤回时未填写则为空
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String withdrawReason;

    /**
     * 发布消息 ID
     */
    private Long messageId;
}
