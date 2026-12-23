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

package cn.zclabs.panova.modules.system.api.imports.dto;

import cn.zclabs.panova.common.util.CollectionUtils;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.Map;

/**
 * 统一导入提交指令
 *
 * @param templateId 导入模板 ID
 * @param businessId 单据 ID，单据范围时必填并由后端校验读写权限
 * @param remark     导入备注
 * @param extra      业务扩展参数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@Builder(toBuilder = true)
@Schema(title = "提交导入")
public record ImportSubmitCommandDTO(
    @Schema(title = "导入模板 ID") Long templateId,
    @Schema(title = "单据 ID", description = "按单据导入时，前端只传单据 ID，由业务接口校验") Long businessId,
    @Size(max = 500)
    @Schema(title = "导入备注") String remark,
    @Schema(title = "扩展参数") Map<String, Object> extra
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4281946102938471023L;

    /**
     * 将扩展参数保存为不可变集合
     *
     * @param templateId 导入模板 ID
     * @param businessId 单据 ID
     * @param remark     导入备注
     * @param extra      业务扩展参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public ImportSubmitCommandDTO {
        extra = CollectionUtils.copyOrderedMap(extra);
    }
}
