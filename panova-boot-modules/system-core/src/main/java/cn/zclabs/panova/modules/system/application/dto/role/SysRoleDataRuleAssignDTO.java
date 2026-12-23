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

package cn.zclabs.panova.modules.system.application.dto.role;

import cn.zclabs.panova.common.filter.FilterExpression;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 全量替换一个角色的数据规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(description = "角色数据规则保存请求")
public class SysRoleDataRuleAssignDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -6328251716447522796L;

    /**
     * 角色 ID
     */
    @NotNull
    @Schema(description = "角色 ID")
    private Long roleId;

    /**
     * 替换后的规则；空列表表示清空
     */
    @Valid
    @Schema(description = "替换后的规则；空列表表示清空")
    private List<Item> rules;

    /**
     * 角色版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(description = "读取角色数据规则时返回的角色版本号", example = "0")
    private Integer version;

    /**
     * 一条角色数据规则
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Getter
    @Setter
    @Schema(name = "SysRoleDataRuleAssignDTO.Item", description = "角色数据规则项")
    public static class Item implements Serializable {

        @Serial
        private static final long serialVersionUID = 4389911723990724286L;

        /**
         * 数据资源编码
         */
        @NotBlank
        @Schema(description = "数据资源编码")
        private String resourceCode;

        /**
         * READ 或 WRITE
         */
        @NotBlank
        @Schema(description = "READ 或 WRITE")
        private String action;

        /**
         * 范围类型
         */
        @NotBlank
        @Schema(description = "范围类型")
        private String scopeType;

        /**
         * 自定义范围 ID
         */
        @Schema(description = "自定义范围 ID")
        private List<Long> scopeIds;

        /**
         * 授权筛选
         */
        @Schema(description = "授权筛选")
        private FilterExpression.Group scopeFilter;
    }
}
