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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.common.tree.MaterializedPathChange;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.LocalDate;

/**
 * 组织领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysOrg extends BaseEntity implements MaterializedPathChange.Node {

    @Serial
    private static final long serialVersionUID = -6162227929203765534L;

    /**
     * 父节点 ID，顶级组织为 {@link FlatTreeBuilder#ROOT_PARENT_ID}
     */
    private Long parentId;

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
     * 层级深度，根节点=1
     */
    private Integer level;

    /**
     * 祖先节点 ID 串，逗号分隔，如 0,1,10
     */
    private String ancestors;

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
     * 成立日期
     */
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
     * 排序值
     */
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;

    /**
     * 判断是否为顶级组织
     *
     * @return {@code boolean} true 表示顶级组织
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isRoot() {
        return parentId == null || parentId == FlatTreeBuilder.ROOT_PARENT_ID;
    }

    /**
     * 判断组织是否启用
     *
     * @return {@code boolean} true 表示启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isEnabled() {
        return CommonStatus.ENABLED.matches(this.status);
    }
}
