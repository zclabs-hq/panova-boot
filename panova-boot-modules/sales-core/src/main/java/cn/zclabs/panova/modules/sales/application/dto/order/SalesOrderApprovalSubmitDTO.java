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

import cn.zclabs.panova.modules.system.api.approval.SysApprovalApi;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 销售订单提交审批请求，携带用户确认单据内容时的乐观锁版本与可选选人结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Getter
@Setter
@Schema(description = "销售订单提交审批请求")
public class SalesOrderApprovalSubmitDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 6401538294127651934L;

    /**
     * 各节点自选的审批人
     */
    @Schema(description = "各节点选定的审批人")
    private Map<String, List<Long>> assigneeSelected;

    /**
     * 各节点追加的抄送人
     */
    @Schema(description = "各节点追加的抄送人")
    private Map<String, List<Long>> ccAppend;

    /**
     * 订单乐观锁版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(description = "打开提交审批弹窗或单据时的订单版本号", example = "0")
    private Integer version;

    /**
     * 转换为审批接口选人参数，空映射按无选择处理
     *
     * @return {@link SysApprovalApi.Selection} 选人结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public SysApprovalApi.Selection toSelection() {
        return new SysApprovalApi.Selection(
            Objects.requireNonNullElse(assigneeSelected, Map.of()),
            Objects.requireNonNullElse(ccAppend, Map.of()));
    }
}
