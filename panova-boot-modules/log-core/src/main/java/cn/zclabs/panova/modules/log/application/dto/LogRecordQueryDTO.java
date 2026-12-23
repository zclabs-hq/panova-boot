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

package cn.zclabs.panova.modules.log.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.UUID;

/**
 * 单条日志查询条件，通过请求正文传递主键
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Getter
@Setter
@Schema(title = "单条日志查询条件", description = "日志详情、正文和堆栈查询条件。")
public class LogRecordQueryDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 3660015371125181721L;

    /**
     * 日志主键
     */
    @NotNull(message = "{log.query.id.required}")
    @Schema(title = "日志主键", description = "选择需要查看的日志。")
    private UUID id;

    /**
     * 由 Bean Validation 隐式调用
     * 日志详情按 UUIDv7 中的时间定位分区；空值由主键必填校验单独处理
     *
     * @return {@code boolean} 主键为空或版本为 7 时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @SuppressWarnings("unused")
    @AssertTrue(message = "{log.query.id.invalid}")
    public boolean isIdVersionValid() {
        return id == null || id.version() == 7;
    }
}
