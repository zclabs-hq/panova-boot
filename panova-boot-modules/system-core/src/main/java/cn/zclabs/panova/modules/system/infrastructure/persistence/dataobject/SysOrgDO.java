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

import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.time.LocalDate;

/**
 * 组织数据对象，映射 sys_org 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@ChangeTracked
@TableName("sys_org")
public class SysOrgDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -1786149232036908814L;

    /**
     * 父节点 ID，顶级组织为 {@link FlatTreeBuilder#ROOT_PARENT_ID}
     */
    private Long parentId;

    /**
     * 祖先节点 ID 串，逗号分隔，如 0,1,10
     */
    private String ancestors;

    /**
     * 层级深度，根节点=1
     */
    private Integer level;

    /**
     * 组织类型：1-集团/母公司 2-子公司 3-分公司
     */
    private Integer orgType;

    /**
     * 组织名称
     */
    private String name;

    /**
     * 组织编码，全局唯一
     */
    private String code;

    /**
     * 组织简称
     */
    private String abbr;

    /**
     * 法定代表人/负责人姓名
     */
    private String legalPerson;

    /**
     * 联系电话
     */
    private String phone;

    /**
     * 联系邮箱
     */
    private String email;

    /**
     * 详细地址
     */
    private String address;

    /**
     * 统一社会信用代码（纳税人识别号）
     */
    private String taxCode;

    /**
     * 营业执照号
     */
    private String businessLicenseNo;

    /**
     * 成立日期；更新时始终写入，清空即删除原日期
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate establishedDate;

    /**
     * 官方网站
     */
    private String website;

    /**
     * 描述
     */
    private String description;

    /**
     * 排序值，值越小越靠前
     */
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;
}
