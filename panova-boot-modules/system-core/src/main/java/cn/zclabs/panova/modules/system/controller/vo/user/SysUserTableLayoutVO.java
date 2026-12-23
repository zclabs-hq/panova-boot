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

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 当前工作区单表列布局响应
 * <p>
 * 版本号来自数据库行字段，不混入列布局 JSON；重置后或布局 JSON 损坏时仅返回 {@code version}
 *
 * @param version          乐观锁版本号
 * @param columnOrder      列顺序
 * @param columnSizing     列宽
 * @param columnVisibility 列显隐
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-27
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(title = "用户表格列布局", description = "单表列布局快照与独立的行版本号。")
public record SysUserTableLayoutVO(
    @Schema(title = "版本号", description = "列布局记录的乐观锁版本号。", example = "0")
    Integer version,
    @Schema(title = "列顺序", description = "按显示先后排列的列 ID 列表。")
    List<String> columnOrder,
    @Schema(title = "列宽", description = "列 ID 到像素宽度的映射。")
    Map<String, Integer> columnSizing,
    @Schema(title = "列显隐", description = "列 ID 到是否可见的映射。")
    Map<String, Boolean> columnVisibility
) implements Serializable {

    @Serial
    private static final long serialVersionUID = -6539182746509182734L;

    /**
     * 构造仅包含行版本号的空布局响应，用于重置后或存储 JSON 损坏时保留版本基线
     *
     * @param version 行乐观锁版本号
     * @return {@link SysUserTableLayoutVO} 仅含版本号的布局对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static SysUserTableLayoutVO versionOnly(Integer version) {
        return SysUserTableLayoutVO.builder().version(version).build();
    }
}
