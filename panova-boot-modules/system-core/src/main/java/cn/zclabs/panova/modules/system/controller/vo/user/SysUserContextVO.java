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

package cn.zclabs.panova.modules.system.controller.vo.user;

import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.infrastructure.sensitive.Sensitive;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysAuthMenuTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysRuntimeSettingVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingCapabilitiesVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysUserPreferenceSettingVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantSubscriptionStatusVO;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 登录初始化所需的用户、权限和工作区信息，嵌套类型不含审计字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "用户上下文", description = "登录后初始化界面所需的用户、权限和工作区信息。")
@JsonPropertyOrder({"user",
    "memberId",
    "memberVersion",
    "contextType",
    "workspace",
    "settings",
    "preferences",
    "passwordSecurity",
    "roles",
    "permissions",
    "menus",
    "orgs",
    "depts",
    "positions"})
public class SysUserContextVO implements Serializable {

    @Serial
    private static final long serialVersionUID = -2087902743218144708L;

    /**
     * 当前登录用户摘要（不含审计字段与密码）
     */
    @Schema(title = "登录用户摘要", description = "当前会话中的登录用户摘要，不包含密码和审计字段。")
    private Profile user;

    /**
     * 租户成员记录 ID，仅租户工作区查询指定用户上下文时返回
     */
    @Schema(title = "租户成员 ID", description = "当前租户的 sys_tenant_user 记录 ID，与 user.id 分开。")
    private Long memberId;

    /**
     * 租户成员记录版本号，仅租户工作区查询指定用户上下文时返回
     */
    @Schema(title = "租户成员版本号", description = "当前租户的 sys_tenant_user 乐观锁版本，与 user.version 分开。")
    private Integer memberVersion;

    /**
     * 本次登录所在实例已装配的模块和插件，和菜单一起决定可恢复的页面
     */
    @Schema(title = "当前部署能力")
    private SysSettingCapabilitiesVO capabilities;

    /**
     * 当前会话的工作区类型，取 {@link WorkspaceType} 的 code，仅查询当前用户时返回
     */
    @Schema(title = "会话上下文", description = "当前会话所在的工作区：1 表示平台后台，2 表示租户工作区。", example = "2")
    private Integer contextType;

    /**
     * 当前会话选定的租户、组织、部门与岗位；平台工作区的各项均为空；租户工作区按令牌绑定的
     * {@code UserContext.Session} 返回，代入登录与普通租户登录使用同一份上下文来源
     */
    @Schema(title = "当前工作上下文", description = "当前会话正在操作的租户、组织、部门和岗位。")
    private Workspace workspace;

    /**
     * 当前会话的运行时设置，仅含外观、水印和改密校验规则；查询他人时为 null
     */
    @Schema(title = "运行时系统设置", description = "当前会话实际生效的外观、水印和密码校验设置。")
    private SysRuntimeSettingVO settings;

    /**
     * 当前会话生效的界面偏好，查询他人时为 null
     */
    @Schema(title = "界面偏好", description = "合并系统默认、租户配置和个人配置后生效的界面偏好。")
    private SysUserPreferenceSettingVO preferences;

    /**
     * 当前用户的密码到期状态，查询他人或读取策略失败时为 null
     */
    @Schema(title = "密码安全状态", description = "当前登录用户的密码过期状态、临期提醒和剩余有效天数。")
    private PasswordSecurity passwordSecurity;

    /**
     * 用户角色摘要列表
     */
    @Builder.Default
    @Schema(title = "用户角色", description = "当前用户的角色摘要列表，包含角色 ID、名称和编码。")
    private List<RoleSummary> roles = List.of();

    /**
     * 用户权限标识列表
     */
    @Builder.Default
    @Schema(title = "用户权限标识列表", description = "当前用户拥有的操作权限标识列表。")
    private List<String> permissions = List.of();

    /**
     * 用户可访问菜单树（仅含目录/菜单，不含按钮）
     */
    @Builder.Default
    @Schema(title = "可访问菜单", description = "用户可访问菜单树（仅含目录/菜单，不含按钮）。")
    private List<SysAuthMenuTreeVO> menus = List.of();

    /**
     * 用户所属组织摘要列表（含 sys_user_org.primary_flag）
     */
    @Builder.Default
    @JsonProperty("orgs")
    @Schema(title = "所属组织", description = "当前用户所属的组织列表，并标明主组织。")
    private List<OrgSummary> organizations = List.of();

    /**
     * 用户所属部门摘要列表（含 sys_user_dept.primary_flag、principal_flag）
     */
    @Builder.Default
    @JsonProperty("depts")
    @Schema(title = "所属部门", description = "当前用户所属的部门列表，并标明主部门和负责人身份。")
    private List<DeptSummary> departments = List.of();

    /**
     * 用户所属岗位摘要列表（含 sys_user_position.primary_flag）
     */
    @Builder.Default
    @Schema(title = "所属岗位", description = "当前用户所属的岗位列表，并标明主岗位。")
    private List<PositionSummary> positions = List.of();

    /**
     * 当前会话工作上下文
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Builder
    @Schema(name = "SysUserContextVO.Workspace", title = "用户上下文-当前工作上下文", description = "令牌当前绑定的租户、组织、部门和岗位。")
    public static class Workspace implements Serializable {

        @Serial
        private static final long serialVersionUID = 5974612083476518290L;

        /**
         * 租户工作区当前会话绑定的租户；平台工作区为空
         */
        @Schema(title = "当前租户", description = "租户工作区当前会话绑定的租户；平台工作区为空。")
        private TenantSummary tenant;

        /**
         * 当前会话选择的工作组织
         */
        @Schema(title = "当前工作组织", description = "当前会话选择的工作组织。")
        private OrgSummary currentOrg;

        /**
         * 当前会话选择的工作部门
         */
        @Schema(title = "当前工作部门", description = "当前会话选择的工作部门。")
        private DeptSummary currentDept;

        /**
         * 当前会话选择的工作岗位
         */
        @Schema(title = "当前工作岗位", description = "当前会话选择的工作岗位。")
        private PositionSummary currentPosition;
    }

    /**
     * 当前租户摘要
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Builder
    @Schema(name = "SysUserContextVO.TenantSummary", title = "用户上下文-租户摘要", description = "当前租户的 ID、名称、编码和订阅状态")
    public static class TenantSummary implements Serializable {

        @Serial
        private static final long serialVersionUID = 3064185279067341825L;

        /**
         * 当前租户唯一编号
         */
        @Schema(title = "租户 ID", description = "当前租户唯一编号。")
        private Long id;

        /**
         * 当前租户简称
         */
        @Schema(title = "租户名称", description = "当前租户简称。")
        private String name;

        /**
         * 当前租户业务编码
         */
        @Schema(title = "租户编码", description = "当前租户业务编码。")
        private String code;

        /**
         * 随当前用户上下文计算的订阅状态，供顶部到期提醒使用
         */
        @Schema(title = "订阅状态", description = "当前租户的到期日、宽限期截止日及提醒状态，随登录和工作区切换更新")
        private SysTenantSubscriptionStatusVO subscriptionStatus;
    }

    /**
     * 当前登录用户摘要（上下文接口专用）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-07
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(name = "SysUserContextVO.Profile", title = "用户上下文-用户摘要", description = "用户上下文中的账号、姓名和联系方式摘要。")
    public static class Profile implements Serializable {

        @Serial
        private static final long serialVersionUID = 3847265019283746510L;

        /**
         * 用户 ID
         */
        @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。", example = "1925334124419710977")
        private Long id;

        /**
         * 登录账号
         */
        @Schema(title = "登录账号", description = "用户登录系统时使用的账号。", example = "admin")
        private String account;

        /**
         * 昵称
         */
        @Schema(title = "昵称", description = "用户在系统中展示的昵称。", example = "超级管理员")
        private String nickname;

        /**
         * 真实姓名
         */
        @Schema(title = "真实姓名", description = "用户在系统中登记的真实姓名。", example = "张三")
        private String realName;

        /**
         * 邮箱
         */
        @Sensitive(type = SensitiveType.EMAIL)
        @Schema(title = "邮箱", description = "用户在系统中登记的电子邮箱地址。", example = "admin@example.com")
        private String email;

        /**
         * 手机号
         */
        @Sensitive(type = SensitiveType.PHONE)
        @Schema(title = "手机号", description = "用户在系统中登记的手机号码。", example = "13800138000")
        private String phone;

        /**
         * 头像地址
         */
        @Schema(title = "头像地址", description = "用户头像图片的访问地址。", example = "https://cdn.example.com/avatar/default.png")
        private String avatar;

        /**
         * 性别：0-未知 1-男 2-女
         */
        @Schema(title = "性别", description = "性别：0 表示未知，1 表示男，2 表示女。", example = "1")
        private Integer gender;

        /**
         * 状态：0-禁用 1-启用
         */
        @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
        private Integer status;

        /**
         * 最后登录 IP
         */
        @Schema(title = "最后登录 IP", description = "用户最近一次成功登录时的客户端 IP 地址。", example = "127.0.0.1")
        private String lastLoginIp;

        /**
         * 最后登录时间
         */
        @Schema(title = "最后登录时间", description = "用户最近一次成功登录的时间。", example = "2026-04-30T02:00:00Z")
        private Instant lastLoginTime;

        /**
         * 用户账号乐观锁版本号
         */
        @Schema(title = "版本号", description = "用户账号主记录的乐观锁版本号。", example = "0")
        private Integer version;
    }

    /**
     * 密码安全状态（上下文接口专用）：过期与临期判定由后端按密码策略与最近改密时间算好，前端只据此提示或强制改密
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @Getter
    @Setter
    @Builder
    @Schema(name = "SysUserContextVO.PasswordSecurity", title = "用户上下文-密码安全状态", description = "用户上下文中的密码过期状态和剩余有效期。")
    public static class PasswordSecurity implements Serializable {

        @Serial
        private static final long serialVersionUID = 6134875209183746025L;

        /**
         * 密码是否已过期：为 true 时前端应强制修改后才放行
         */
        @Schema(title = "密码是否已过期", description = "接口返回的密码是否已过期，需强制修改。", example = "false")
        private boolean expired;

        /**
         * 密码是否临近过期：为 true 时前端提示尽快修改，但不阻断使用
         */
        @Schema(title = "密码是否临近过期", description = "密码是否已接近有效期，前端据此提醒用户修改密码。", example = "false")
        private boolean expiring;

        /**
         * 距离密码过期的剩余天数；永不过期或无需提醒时为 {@code null}，已过期时为 0
         */
        @Schema(title = "密码剩余有效期", description = "距离密码过期的剩余天数；永不过期时为空，已过期为 0。", example = "5")
        private Integer daysRemaining;
    }

    /**
     * 角色上下文摘要（仅 id / 名称 / 编码）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(name = "SysUserContextVO.RoleSummary", title = "用户上下文-角色摘要", description = "用户上下文中的角色名称和编码摘要。")
    public static class RoleSummary implements Serializable {

        @Serial
        private static final long serialVersionUID = 8124570192837465012L;

        /**
         * 角色 ID
         */
        @Schema(title = "角色 ID", description = "用于标识角色的唯一编号。", example = "1925334124419710977")
        private Long id;

        /**
         * 角色名称
         */
        @Schema(title = "角色名称", description = "用于展示和识别角色的名称。", example = "系统管理员")
        private String name;

        /**
         * 角色编码
         */
        @Schema(title = "角色编码", description = "用于识别角色的业务编码。", example = "SYSTEM_ADMIN")
        private String code;
    }

    /**
     * 组织上下文摘要（不含所属组织字段，避免与其他维度摘要混淆）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(name = "SysUserContextVO.OrgSummary", title = "用户上下文-组织摘要", description = "用户上下文中的组织名称、编码和主组织标记。")
    public static class OrgSummary implements Serializable {

        @Serial
        private static final long serialVersionUID = -1092837465012812457L;

        /**
         * 组织 ID
         */
        @Schema(title = "组织 ID", description = "用于标识组织的唯一编号。", example = "1925334124419710977")
        private Long id;

        /**
         * 组织名称
         */
        @Schema(title = "组织名称", description = "用于展示和识别组织的名称。", example = "总公司")
        private String name;

        /**
         * 组织编码
         */
        @Schema(title = "组织编码", description = "用于识别组织的业务编码。", example = "HQ")
        private String code;

        /**
         * 是否主组织：0-否 1-是（与 sys_user_org.primary_flag 一致）
         */
        @Schema(title = "是否主组织", description = "是否主组织：0 表示否，1 表示是。", example = "1")
        private Integer primaryFlag;
    }

    /**
     * 部门上下文摘要（含所属组织 ID）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(name = "SysUserContextVO.DeptSummary", title = "用户上下文-部门摘要", description = "用户上下文中的部门信息及主部门、负责人标记。")
    public static class DeptSummary implements Serializable {

        @Serial
        private static final long serialVersionUID = 5012812457092837465L;

        /**
         * 部门 ID
         */
        @Schema(title = "部门 ID", description = "用于标识部门的唯一编号。", example = "1925334124419710977")
        private Long id;

        /**
         * 部门名称
         */
        @Schema(title = "部门名称", description = "用于展示和识别部门的名称。", example = "研发部")
        private String name;

        /**
         * 部门编码
         */
        @Schema(title = "部门编码", description = "用于识别部门的业务编码。", example = "DEV")
        private String code;

        /**
         * 所属组织 ID
         */
        @Schema(title = "所属组织 ID", description = "用于标识所属组织的唯一编号。", example = "1925334124419710978")
        private Long orgId;

        /**
         * 是否主部门：0-否 1-是（与 sys_user_dept.primary_flag 一致）
         */
        @Schema(title = "是否主部门", description = "是否主部门：0 表示否，1 表示是。", example = "1")
        private Integer primaryFlag;

        /**
         * 是否部门负责人：0-否 1-是（与 sys_user_dept.principal_flag 一致）
         */
        @Schema(title = "是否部门负责人", description = "是否部门负责人：0 表示否，1 表示是。", example = "0")
        private Integer principalFlag;

        /**
         * 直属上级用户 ID 数组（与 sys_user_dept.leader_user_ids 一致），仅服务端内部回填 leaders 使用
         */
        @JsonIgnore
        private List<Long> leaderUserIds;

        /**
         * 直属上级列表，仅查询指定用户上下文时回填
         */
        @Builder.Default
        @Schema(title = "直属上级", description = "该用户在本部门的直属上级及其有效性；仅查询指定用户上下文时返回。")
        private List<Leader> leaders = List.of();
    }

    /**
     * 部门归属中的直属上级
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(name = "SysUserContextVO.Leader", title = "用户上下文-直属上级", description = "部门归属中的一位直属上级。")
    public static class Leader implements Serializable {

        @Serial
        private static final long serialVersionUID = -4417702556331886029L;

        /**
         * 上级用户 ID
         */
        @Schema(title = "用户 ID", description = "直属上级的用户编号。", example = "1925334124419710980")
        private Long id;

        /**
         * 上级展示名称，优先真实姓名，其次昵称，最后账号；用户不存在时为空
         */
        @Schema(title = "姓名", description = "真实姓名，缺省时为昵称或账号。", example = "张三")
        private String name;

        /**
         * 是否仍是当前工作区有效成员：0-否 1-是
         */
        @Schema(title = "是否有效", description = "是否仍是当前工作区的有效成员：0 表示已失效，1 表示有效。", example = "1")
        private Integer validFlag;
    }

    /**
     * 岗位摘要，不包含用户在哪个组织或部门担任该岗位的信息
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(name = "SysUserContextVO.PositionSummary", title = "用户上下文-岗位摘要", description = "用户上下文中的岗位名称、编码和所属部门摘要。")
    public static class PositionSummary implements Serializable {

        @Serial
        private static final long serialVersionUID = -7465012812457092838L;

        /**
         * 岗位 ID
         */
        @Schema(title = "岗位 ID", description = "用于标识岗位的唯一编号。", example = "1925334124419710977")
        private Long id;

        /**
         * 岗位名称
         */
        @Schema(title = "岗位名称", description = "用于展示和识别岗位的名称。", example = "Java 工程师")
        private String name;

        /**
         * 岗位编码
         */
        @Schema(title = "岗位编码", description = "用于识别岗位的业务编码。", example = "JAVA_ENGINEER")
        private String code;

        /**
         * 部门 ID（标识用户在哪个部门担任该岗位）
         */
        @Schema(title = "部门 ID", description = "用于标识部门的唯一编号。", example = "1925334124419710978")
        private Long deptId;

        /**
         * 部门名称
         */
        @Schema(title = "部门名称", description = "用于展示和识别部门的名称。", example = "研发部")
        private String deptName;

        /**
         * 是否主岗位：0-否 1-是（与 sys_user_position.primary_flag 一致，按部门维度）
         */
        @Schema(title = "是否主岗位", description = "是否主岗位：0 表示否，1 表示是。", example = "1")
        private Integer primaryFlag;
    }

    /**
     * 组织树节点（配置选项用，不含 {@code orgId}）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Builder
    @Schema(name = "SysUserContextVO.OrgTreeSummary", title = "用户上下文-组织树节点", description = "构建用户可选组织树所需的节点信息。")
    public static class OrgTreeSummary implements Serializable {

        @Serial
        private static final long serialVersionUID = 4287368064876357926L;

        /**
         * 组织 ID
         */
        @Schema(title = "组织 ID", description = "用于标识组织的唯一编号。", example = "1925334124419710977")
        private Long id;

        /**
         * 组织名称
         */
        @Schema(title = "组织名称", description = "用于展示和识别组织的名称。", example = "总公司")
        private String name;

        /**
         * 组织编码
         */
        @Schema(title = "组织编码", description = "用于识别组织的业务编码。", example = "HQ")
        private String code;

        /**
         * 子节点列表
         */
        @Schema(title = "子节点列表", description = "当前节点直接包含的下级节点列表。")
        @Builder.Default
        private List<OrgTreeSummary> children = new ArrayList<>();
    }

    /**
     * 部门树节点（配置选项用，含所属组织 ID）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Builder
    @Schema(name = "SysUserContextVO.DeptTreeSummary", title = "用户上下文-部门树节点", description = "构建用户可选部门树所需的节点信息。")
    public static class DeptTreeSummary implements Serializable {

        @Serial
        private static final long serialVersionUID = -1281245701928374650L;

        /**
         * 部门 ID
         */
        @Schema(title = "部门 ID", description = "用于标识部门的唯一编号。", example = "1925334124419710977")
        private Long id;

        /**
         * 部门名称
         */
        @Schema(title = "部门名称", description = "用于展示和识别部门的名称。", example = "研发部")
        private String name;

        /**
         * 部门编码
         */
        @Schema(title = "部门编码", description = "用于识别部门的业务编码。", example = "DEV")
        private String code;

        /**
         * 所属组织 ID
         */
        @Schema(title = "所属组织 ID", description = "用于标识所属组织的唯一编号。", example = "1925334124419710978")
        private Long orgId;

        /**
         * 子节点列表
         */
        @Schema(title = "子节点列表", description = "当前节点直接包含的下级节点列表。")
        @Builder.Default
        private List<DeptTreeSummary> children = new ArrayList<>();
    }

    /**
     * 用户配置选项响应对象
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Builder
    @Schema(name = "SysUserContextVO.Options", title = "用户配置选项", description = "编辑用户上下文时可选的角色、岗位、组织和部门。")
    public static class Options implements Serializable {

        @Serial
        private static final long serialVersionUID = 6579885054893526348L;

        /**
         * 可选角色列表
         */
        @Schema(title = "可选角色列表", description = "当前用户可以选择的角色列表。")
        @Builder.Default
        private List<RoleSummary> roles = List.of();

        /**
         * 可选岗位列表
         */
        @Schema(title = "可选岗位列表", description = "当前用户可以选择的岗位列表。")
        @Builder.Default
        private List<PositionOption> positions = List.of();

        /**
         * 可选组织树
         */
        @Schema(title = "可选组织树", description = "当前用户可以选择的组织树。")
        @Builder.Default
        private List<OrgTreeSummary> orgTree = List.of();

        /**
         * 可选部门树
         */
        @Schema(title = "可选部门树", description = "当前用户可以选择的部门树。")
        @Builder.Default
        private List<DeptTreeSummary> deptTree = List.of();

        /**
         * 可选直属上级：当前工作区的有效成员
         */
        @Schema(title = "可选直属上级", description = "当前工作区的有效成员，供选择部门归属的直属上级；前端需排除用户本人。")
        @Builder.Default
        private List<LeaderCandidate> leaderCandidates = List.of();
    }

    /**
     * 直属上级候选人
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(name = "SysUserContextVO.LeaderCandidate", title = "直属上级候选人", description = "当前工作区可被选为直属上级的有效成员。")
    public static class LeaderCandidate implements Serializable {

        @Serial
        private static final long serialVersionUID = 3318860294417702556L;

        /**
         * 用户 ID
         */
        @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。", example = "1925334124419710980")
        private Long id;

        /**
         * 账号
         */
        @Schema(title = "账号", description = "用户登录账号。", example = "zhangsan")
        private String account;

        /**
         * 展示名称，优先真实姓名，其次昵称，最后账号
         */
        @Schema(title = "展示名称", description = "优先使用真实姓名，其次昵称，最后账号。", example = "张三")
        private String name;
    }

    /**
     * 岗位选项响应对象（组织/部门维度）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Builder
    @Schema(name = "SysUserContextVO.PositionOption", title = "岗位选项", description = "接口返回的岗位选项（组织/部门维度）。")
    public static class PositionOption implements Serializable {

        @Serial
        private static final long serialVersionUID = 2789364308414943477L;

        /**
         * 岗位ID
         */
        @Schema(title = "岗位 ID", description = "用于标识岗位的唯一编号。", example = "1925334124419710977")
        private Long id;

        /**
         * 岗位名称
         */
        @Schema(title = "岗位名称", description = "用于展示和识别岗位的名称。", example = "Java 工程师")
        private String name;

        /**
         * 岗位编码
         */
        @Schema(title = "岗位编码", description = "用于识别岗位的业务编码。", example = "JAVA_ENGINEER")
        private String code;

        /**
         * 组织ID
         */
        @Schema(title = "组织 ID", description = "用于标识组织的唯一编号。", example = "1925334124419710978")
        private Long orgId;

        /**
         * 部门ID
         */
        @Schema(title = "部门 ID", description = "用于标识部门的唯一编号。", example = "1925334124419710979")
        private Long deptId;
    }
}
