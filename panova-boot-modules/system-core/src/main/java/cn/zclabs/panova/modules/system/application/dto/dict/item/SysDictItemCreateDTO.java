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

package cn.zclabs.panova.modules.system.application.dto.dict.item;

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.util.FlagUtils;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 字典项创建请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@Schema(title = "字典项创建请求", description = "用于提交字典项的创建信息。")
public class SysDictItemCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -6937518258166202789L;

    /**
     * 所属字典 ID
     */
    @NotNull(message = "{system.dict-item.validation.dict.required}")
    @Schema(title = "所属字典 ID", description = "用于标识所属字典的唯一编号。", example = "1")
    private Long dictId;

    /**
     * 展示文本
     */
    @NotBlank(message = "{system.dict-item.validation.label.required}")
    @Schema(title = "展示文本", description = "字典项展示给用户的文本。", example = "男")
    private String label;

    /**
     * 字典值（字符串存储）
     */
    @NotBlank(message = "{system.dict-item.validation.value.required}")
    @Schema(title = "字典值", description = "字典项提交和存储时使用的字符串值。", example = "1")
    private String value;

    /**
     * 描述
     */
    @Schema(title = "字典项描述", description = "对字典项用途或取值含义的补充说明。")
    private String description;

    /**
     * 扩展 JSON 字符串（如 en-US、color、icon 等前端展示属性）
     */
    @Schema(title = "扩展 JSON 字符串", description = "扩展 JSON 字符串，示例：{\"en-US\":\"Male\",\"color\":\"primary\"}。", example = "{\"en-US\":\"Male\",\"color\":\"primary\"}")
    private String extra;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "0")
    private Integer sort = 0;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status = CommonStatus.ENABLED.getCode();

    /**
     * 是否系统内置：0-否 1-是
     */
    @Schema(title = "是否系统内置", description = "是否系统内置：0 表示否，1 表示是。", example = "0")
    private Integer builtin = FlagUtils.toValue(false);
}
