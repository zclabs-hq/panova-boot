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

package cn.zclabs.panova.common.enums;

/**
 * 接收人规则类型，参照数据权限的“类型 + 目标 ID”，但以业务单据和相关人为基准
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@ContractEnum(dict = true)
public enum ReceiverRuleType {

    /**
     * 指定用户，参数为用户 ID
     */
    USER,

    /**
     * 角色成员，参数为角色 ID，可加范围限定
     */
    ROLE,

    /**
     * 岗位成员，参数为岗位 ID，可加范围限定
     */
    POSITION,

    /**
     * 部门成员，参数为部门 ID 及是否包含下级
     */
    DEPT,

    /**
     * 组织成员，参数为组织 ID 及是否包含下级
     */
    ORG,

    /**
     * 全体成员，只用于公告发布范围
     */
    ALL,

    /**
     * 业务相关人，参数为人员基准编码
     */
    RELATED,

    /**
     * 人员基准的部门负责人，参数为人员基准和向上级数
     */
    DEPT_LEADER,

    /**
     * 人员基准的直属上级，参数为人员基准和向上级数
     */
    DIRECT_LEADER,

    /**
     * 业务传入的外部联系人，参数为联系人编码和渠道
     */
    CONTACT,

    /**
     * 固定的外部邮箱或手机号，参数为渠道和地址
     */
    EXTERNAL,

    /**
     * 业务模块扩展的人员关系，参数为 {@code MessageReceiverProvider} 的编码
     */
    CUSTOM;

    /**
     * 部门负责人、直属上级规则最多向上找的级数，消息与审批共用
     */
    public static final int LEVEL_MAX = 5;

    /**
     * 是否按 ID 引用工作区内的用户、角色、岗位、部门或组织；这类 ID 属于具体工作区，不能写在代码默认规则中
     *
     * @return {@code boolean} true 表示规则带 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean referencesIds() {
        return this == USER || this == ROLE || this == POSITION || this == DEPT || this == ORG;
    }

    /**
     * 是否以人员基准（发起人、单据相关人）查找，需要填写 {@code base}
     *
     * @return {@code boolean} 相关人、部门负责人和直属上级返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean basedOnPerson() {
        return this == RELATED || this == DEPT_LEADER || this == DIRECT_LEADER;
    }

    /**
     * 是否可以向上找多级，需要填写 {@code level}
     *
     * @return {@code boolean} 部门负责人和直属上级返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean leveled() {
        return this == DEPT_LEADER || this == DIRECT_LEADER;
    }

    /**
     * 是否可用于审批的人员规则；审批按发起人和单据解析，不支持全体成员、联系方式、外部接收人和自定义规则
     *
     * @return {@code boolean} true 表示可写入流程模型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean allowedInWorkflow() {
        return referencesIds() || basedOnPerson();
    }

    /**
     * 是否支持范围限定
     *
     * @return {@code boolean} 角色和岗位返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean supportsRange() {
        return this == ROLE || this == POSITION;
    }

    /**
     * 是否可用于公告发布范围；公告只按固定对象和全体成员发布
     *
     * @return {@code boolean} true 表示可写入 {@code sys_announcement.receiver_scope}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public boolean allowedInAnnouncement() {
        return this == ALL || referencesIds();
    }
}
