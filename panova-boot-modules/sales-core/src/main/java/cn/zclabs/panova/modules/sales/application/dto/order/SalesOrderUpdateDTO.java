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

package cn.zclabs.panova.modules.sales.application.dto.order;

import cn.zclabs.panova.common.constants.AmountLimits;
import cn.zclabs.panova.common.util.JsonUtils;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Map;

/**
 * 销售订单更新请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
@Getter
@Setter
@Schema(title = "销售订单更新请求", description = "用于提交销售订单的更新信息。")
public class SalesOrderUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 3137765224584581900L;

    /**
     * 主键
     */
    @NotNull(message = "{sales.order.validation.id.required}")
    @Schema(title = "销售订单 ID", description = "用于标识销售订单的唯一编号。", example = "1")
    private Long id;

    /**
     * 版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "更新数据时携带的乐观锁版本号。", example = "1")
    private Integer version;

    /**
     * 所属组织 ID
     */
    @NotNull(message = "{sales.order.validation.org.required}")
    @Schema(title = "组织 ID", description = "用于标识所属组织的唯一编号。", example = "1")
    private Long orgId;

    /**
     * 所属部门 ID
     */
    @NotNull(message = "{sales.order.validation.dept.required}")
    @Schema(title = "部门 ID", description = "用于标识所属部门的唯一编号。", example = "1")
    private Long deptId;

    /**
     * 单据类型；隐藏字段在编辑时可不提交，保持原值不变
     */
    @Schema(title = "单据类型", description = "STANDARD / SAMPLE / AFTER_SALE。", example = "STANDARD")
    private String billType;

    /**
     * 金额（NUMERIC(18,2)）；隐藏字段在编辑时可不提交，保持原值不变
     */
    @DecimalMin(value = "0", message = "{sales.order.validation.amount.min}")
    @Digits(integer = AmountLimits.INTEGER_DIGITS, fraction = AmountLimits.SCALE,
        message = "{sales.order.validation.amount.digits}")
    @Schema(title = "金额", description = "订单金额，对应 NUMERIC(18,2)。", example = "1000.00")
    private BigDecimal amount;

    /**
     * 备注
     */
    @Schema(title = "备注", description = "补充说明。")
    private String remark;

    /**
     * 租户自定义扩展字段按键补丁；缺键保留原值，显式 null 清空对应可选键，整块传 null 非法
     */
    @Schema(title = "扩展字段", description = "按提交键合并更新，缺键保留原值，显式 null 仅清空对应可选键。")
    @JsonDeserialize(using = JsonUtils.ExactDecimalMapDeserializer.class)
    private Map<String, Object> extFields;

    /**
     * 请求体是否显式包含 {@code extFields} 键，用于区分缺键与整块传入 {@code null}
     */
    @JsonIgnore
    @Schema(hidden = true)
    private boolean extFieldsSpecified;

    /**
     * 记录请求体是否显式传入 {@code extFields}，拒绝将整块扩展字段置为 {@code null}
     *
     * @param extFields 提交的扩展字段补丁
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @JsonSetter("extFields")
    public void setExtFields(Map<String, Object> extFields) {
        this.extFields = extFields;
        this.extFieldsSpecified = true;
    }
}
