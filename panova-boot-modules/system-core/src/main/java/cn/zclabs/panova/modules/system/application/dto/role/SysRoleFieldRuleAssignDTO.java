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
import java.util.Map;

/**
 * 整体覆盖保存指定角色的字段级权限规则请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@Schema(description = "角色字段权限规则保存请求")
public class SysRoleFieldRuleAssignDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -2104095190294943398L;

    /**
     * 替换后的字段规则列表；空列表表示恢复当前可维护范围为默认权限
     */
    @NotNull(message = "{system.role-field-rule.validation.rules.required}")
    @Schema(description = "替换后的字段规则列表；空列表表示恢复默认权限")
    private List<@Valid @NotNull(message = "{system.role-field-rule.validation.item.required}") Item> rules;

    /**
     * 角色主记录版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(description = "读取角色字段权限规则时返回的角色主记录版本号", example = "0")
    private Integer version;

    /**
     * 打开授权页面时读取到的完整受控自定义字段定义版本快照（定义 ID 到定义版本号，无动态受控字段时传空对象）
     */
    @NotNull(message = "{system.role-field-rule.validation.definition-versions.required}")
    @Schema(description = "完整受控自定义字段定义版本映射，无动态受控字段时传空对象 {}")
    private Map<@NotNull(message = "{system.role-field-rule.validation.definition-versions.required}") Long,
        @NotNull(message = "{common.validation.version.required}")
        @Min(value = 0, message = "{common.validation.version.required}") Integer> definitionVersions;

    /**
     * 单条角色字段权限规则项
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Getter
    @Setter
    @Schema(name = "SysRoleFieldRuleAssignDTO.Item", description = "角色字段权限规则项")
    public static class Item implements Serializable {

        @Serial
        private static final long serialVersionUID = -4251004606167500812L;

        /**
         * 资源编码
         */
        @NotBlank(message = "{system.role-field-rule.validation.resource-code.required}")
        @Schema(description = "资源编码", example = "sales.order")
        private String resourceCode;

        /**
         * 受控字段键
         */
        @NotBlank(message = "{system.role-field-rule.validation.field-key.required}")
        @Schema(description = "受控字段键", example = "amount")
        private String fieldKey;

        /**
         * 字段权限级别（EDITABLE / READ_ONLY / HIDDEN）
         */
        @NotBlank(message = "{system.role-field-rule.validation.permission-level.required}")
        @Schema(description = "字段权限级别（EDITABLE / READ_ONLY / HIDDEN）", example = "READ_ONLY")
        private String permissionLevel;
    }
}
