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

package cn.zclabs.panova.modules.system.application.dto.user;

import cn.zclabs.panova.common.util.FlagUtils;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 用户上下文配置更新请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "用户上下文配置更新请求", description = "用于提交用户上下文配置的更新信息。")
public class SysUserContextUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 8111762853297947304L;

    /**
     * 用户组织绑定列表
     */
    @JsonProperty("orgs")
    @Valid
    @Schema(title = "用户组织绑定列表", description = "更新后需要保留的用户组织绑定列表。")
    private List<OrgBinding> organizations = List.of();

    /**
     * 用户部门绑定列表
     */
    @JsonProperty("depts")
    @Valid
    @Schema(title = "用户部门绑定列表", description = "更新后需要保留的用户部门绑定列表。")
    private List<DeptBinding> departments = List.of();

    /**
     * 用户岗位绑定列表
     */
    @Valid
    @Schema(title = "用户岗位绑定列表", description = "更新后需要保留的用户岗位绑定列表。")
    private List<PositionBinding> positions = List.of();

    /**
     * 租户成员记录 ID（租户工作区必传，防退出重加后旧请求覆盖新成员关系）
     */
    @Schema(title = "租户成员 ID", description = "租户工作区读取用户上下文时返回的成员记录 ID。")
    private Long memberId;

    /**
     * 上下文版本号（租户工作区传成员版本号，平台工作区传用户版本号）
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "上下文版本号", description = "租户工作区传成员版本号，平台工作区传用户版本号。", example = "0")
    private Integer memberVersion;

    /**
     * 用户组织绑定项 请求对象
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Schema(name = "SysUserContextUpdateDTO.OrgBinding", title = "用户组织绑定项", description = "一条用户与组织的绑定配置。")
    public static class OrgBinding implements Serializable {

        @Serial
        private static final long serialVersionUID = 4853734498899583535L;

        /**
         * 组织 ID
         */
        @NotNull(message = "{system.user.validation.org.required}")
        @Schema(title = "组织 ID", description = "用于标识组织的唯一编号。", example = "1")
        private Long orgId;

        /**
         * 是否主组织：0-否 1-是
         */
        @Schema(title = "是否主组织", description = "是否主组织：0 表示否，1 表示是。", example = "1")
        private Integer primaryFlag = FlagUtils.toValue(false);
    }

    /**
     * 用户部门绑定项 请求对象
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Schema(name = "SysUserContextUpdateDTO.DeptBinding", title = "用户部门绑定项", description = "一条用户与部门的绑定配置。")
    public static class DeptBinding implements Serializable {

        @Serial
        private static final long serialVersionUID = 3564060072008944780L;

        /**
         * 部门 ID
         */
        @NotNull(message = "{system.user.validation.dept.required}")
        @Schema(title = "部门 ID", description = "用于标识部门的唯一编号。", example = "1")
        private Long deptId;

        /**
         * 是否主部门：0-否 1-是
         */
        @Schema(title = "是否主部门", description = "是否主部门：0 表示否，1 表示是。", example = "1")
        private Integer primaryFlag = FlagUtils.toValue(false);

        /**
         * 是否部门负责人：0-否 1-是
         */
        @Schema(title = "是否部门负责人", description = "是否部门负责人：0 表示否，1 表示是。", example = "0")
        private Integer principalFlag = FlagUtils.toValue(false);

        /**
         * 直属上级用户 ID 列表：该用户在本部门的直属上级，为空表示不设置
         */
        @Schema(title = "直属上级用户 ID 列表", description = "该用户在本部门的直属上级，最多 5 位，必须是当前工作区的有效成员且不能重复、不能是本人；不设置时留空。", example = "[\"1925334124419710980\"]")
        private List<Long> leaderUserIds = List.of();
    }

    /**
     * 用户岗位绑定项 请求对象
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Getter
    @Setter
    @Schema(name = "SysUserContextUpdateDTO.PositionBinding", title = "用户岗位绑定项", description = "一条用户与岗位的绑定配置。")
    public static class PositionBinding implements Serializable {

        @Serial
        private static final long serialVersionUID = -1543425821230809393L;

        /**
         * 岗位 ID
         */
        @NotNull(message = "{system.user.validation.position.required}")
        @Schema(title = "岗位 ID", description = "用于标识岗位的唯一编号。", example = "1")
        private Long positionId;

        /**
         * 部门 ID
         */
        @NotNull(message = "{system.user.validation.dept.required}")
        @Schema(title = "部门 ID", description = "用于标识部门的唯一编号。", example = "1")
        private Long deptId;

        /**
         * 是否主岗位：0-否 1-是
         */
        @Schema(title = "是否主岗位", description = "是否主岗位：0 表示否，1 表示是。", example = "1")
        private Integer primaryFlag = FlagUtils.toValue(false);
    }
}
