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

package cn.zclabs.panova.modules.system.controller.vo.role;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 启动时扫描到的数据资源
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Builder
@Schema(description = "数据资源")
public class SysDataResourceVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 4349519019657762814L;

    /**
     * 稳定编码
     */
    @Schema(description = "稳定编码")
    private final String code;

    /**
     * 中文名称
     */
    @Schema(description = "中文名称")
    private final String label;

    /**
     * 仅当前登录身份为平台管理员时返回物理表名
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "物理表名，仅平台管理员可见")
    private final String tableName;

    /**
     * 该资源支持的范围类型
     */
    @Schema(description = "该资源支持的范围类型")
    private final List<String> supportedScopeTypes;

    /**
     * 是否允许授权筛选
     */
    @Schema(description = "是否允许授权筛选")
    private final boolean filterable;
}
