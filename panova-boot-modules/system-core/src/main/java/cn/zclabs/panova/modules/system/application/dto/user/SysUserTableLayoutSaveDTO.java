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

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 保存当前工作区下的单表列布局请求
 * <p>
 * 区分请求体中缺少 {@code version} 键与显式传入 {@code version: null}，后者仅用于从未建行的首次保存；
 * 四项列状态全部为空时视为重置并置空布局内容，仍保留行记录与版本递增
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-27
 */
@Getter
@Setter
@Schema(title = "当前用户表格列布局保存请求", description = "保存当前工作区的单表列布局，必传 version 键，首次保存显式传 null。")
public class SysUserTableLayoutSaveDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 2537892032671819305L;

    /**
     * 表格稳定标识
     */
    @NotBlank(message = "{system.table-filter.validation.table-key.configure.required}")
    @Size(max = 128, message = "{system.table-filter.validation.table-key.max-length}")
    @Schema(title = "表格标识", description = "用于区分业务表格的稳定标识。")
    private String tableKey;

    /**
     * 乐观锁版本号：显式 {@code null} 仅用于首次创建，修改已有行传非负整数
     */
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "首次创建显式传 null，修改已有记录回传最近确认的非负整数版本。", example = "0", nullable = true)
    private Integer version;

    /**
     * 请求体是否显式包含 {@code version} 键，用于拒绝缺键请求
     */
    @JsonIgnore
    @Schema(hidden = true)
    private boolean versionSpecified;

    /**
     * 列顺序：按显示先后排列的列 ID
     */
    @Schema(title = "列顺序", description = "按显示先后排列的列 ID 列表。")
    private List<String> columnOrder;

    /**
     * 列宽：列 ID 到像素宽度的映射
     */
    @Schema(title = "列宽", description = "列 ID 到像素宽度的映射。")
    private Map<String, Integer> columnSizing;

    /**
     * 列显隐：列 ID 到是否可见的映射
     */
    @Schema(title = "列显隐", description = "列 ID 到是否可见的映射。")
    private Map<String, Boolean> columnVisibility;

    /**
     * 记录反序列化或调用方是否显式设置了 {@code version}，允许显式传入 {@code null}
     *
     * @param version 版本号，首次创建时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @JsonSetter("version")
    public void setVersion(Integer version) {
        this.version = version;
        this.versionSpecified = true;
    }
}
