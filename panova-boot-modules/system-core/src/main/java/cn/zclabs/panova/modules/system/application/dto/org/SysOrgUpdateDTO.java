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

package cn.zclabs.panova.modules.system.application.dto.org;

import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;

/**
 * 组织更新请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "组织更新请求", description = "用于提交组织的更新信息。")
public class SysOrgUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 7382821784382704251L;

    /**
     * 组织 ID
     */
    @NotNull(message = "{system.org.validation.id.required}")
    @Schema(title = "组织 ID", description = "用于标识组织的唯一编号。", example = "1")
    private Long id;

    /**
     * 版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "更新数据时携带的乐观锁版本号，用于识别并发修改。", example = "1")
    private Integer version;

    /**
     * 父节点 ID，顶级组织为 {@link FlatTreeBuilder#ROOT_PARENT_ID}
     */
    @Schema(title = "父节点 ID", description = "当前节点的直接上级节点标识。", example = "0")
    private Long parentId;

    /**
     * 组织类型：1-集团/母公司 2-子公司 3-分公司
     */
    @NotNull(message = "{system.org.validation.type.required}")
    @Schema(title = "组织类型", description = "组织类型：1 表示集团或母公司，2 表示子公司，3 表示分公司。", example = "1")
    private Integer orgType;

    /**
     * 组织名称
     */
    @NotBlank(message = "{system.org.validation.name.required}")
    @Schema(title = "组织名称", description = "用于展示和识别组织的名称。", example = "总公司")
    private String name;

    /**
     * 组织编码，全局唯一
     */
    @NotBlank(message = "{system.org.validation.code.required}")
    @Schema(title = "组织编码", description = "用于识别组织的业务编码。", example = "HQ")
    private String code;

    /**
     * 组织简称
     */
    @Schema(title = "组织简称", description = "组织在列表、导航等界面中展示的简称。", example = "总部")
    private String abbr;

    /**
     * 层级深度
     */
    @Schema(title = "层级深度", description = "当前节点在树形结构中的层级深度。", example = "1")
    private Integer level;

    /**
     * 祖先节点 ID 串
     */
    @Schema(title = "祖先节点 ID 串", description = "从根节点到父节点的标识路径，使用逗号分隔。", example = "0")
    private String ancestors;

    /**
     * 法定代表人/负责人姓名
     */
    @Schema(title = "法定代表人/负责人姓名", description = "组织登记的法定代表人或负责人姓名。", example = "张三")
    private String legalPerson;

    /**
     * 联系电话
     */
    @Schema(title = "联系电话", description = "业务联系人可接听的电话号码。", example = "010-88888888")
    private String phone;

    /**
     * 联系邮箱
     */
    @Schema(title = "联系邮箱", description = "业务联系人的电子邮箱地址。", example = "contact@example.com")
    private String email;

    /**
     * 详细地址
     */
    @Schema(title = "详细地址", description = "组织登记或办公地点的详细地址。", example = "北京市朝阳区...")
    private String address;

    /**
     * 统一社会信用代码（纳税人识别号）
     */
    @Schema(title = "统一社会信用代码", description = "组织登记的统一社会信用代码，也可作为纳税人识别号。", example = "91110000000000000X")
    private String taxCode;

    /**
     * 营业执照号
     */
    @Schema(title = "营业执照号", description = "组织登记的营业执照编号。", example = "110000000000000")
    private String businessLicenseNo;

    /**
     * 成立日期
     */
    @Schema(title = "成立日期", description = "组织正式成立的日期。", example = "2020-01-01")
    private LocalDate establishedDate;

    /**
     * 官方网站
     */
    @Schema(title = "官方网站", description = "组织对外提供的官方网站地址。", example = "https://www.example.com")
    private String website;

    /**
     * 描述
     */
    @Schema(title = "描述", description = "对当前对象用途或含义的补充说明。", example = "集团总部")
    private String description;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "0")
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;

    /**
     * 状态变更是否同步到下级组织和其中的部门；停用时存在启用的下级必须为 true，启用时为 true 会一并启用停用的下级
     */
    @Schema(title = "同步处理下级", description = "状态变更是否同步到下级组织和其中的部门；停用时存在启用的下级必须为 true，启用时为 true 会一并启用停用的下级。", example = "false")
    private Boolean cascade;
}
