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

package cn.zclabs.panova.modules.system.controller.vo.dict.item;

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 字典项响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "字典项", description = "字典项内容，包含展示文本、取值和扩展配置。")
public class SysDictItemVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 6481920573891264057L;

    /**
     * 所属字典 ID
     */
    @Schema(title = "所属字典 ID", description = "用于标识所属字典的唯一编号。", example = "1925334124419710977")
    private Long dictId;

    /**
     * 字典编码
     */
    @Schema(title = "字典编码", description = "用于识别字典的业务编码。", example = "user_gender")
    private String dictCode;

    /**
     * 展示文本
     */
    @Schema(title = "展示文本", description = "字典项展示给用户的文本。", example = "男")
    private String label;

    /**
     * 字典值（字符串存储）
     */
    @Schema(title = "字典值", description = "字典项提交和存储时使用的字符串值。", example = "1")
    private String value;

    /**
     * 描述
     */
    @Schema(title = "字典项描述", description = "对字典项用途或取值含义的补充说明。", example = "男性")
    private String description;

    /**
     * 扩展 JSON 字符串（如 en-US、color、icon 等前端展示属性）
     */
    @Schema(title = "扩展 JSON 字符串", description = "扩展 JSON 字符串，示例：{\"en-US\":\"Male\",\"color\":\"primary\"}。", example = "{\"en-US\":\"Male\",\"color\":\"primary\"}")
    private String extra;

    /**
     * 是否系统内置：0-否 1-是
     */
    @Schema(title = "是否系统内置", description = "是否系统内置：0 表示否，1 表示是。", example = "0")
    private Integer builtin;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "1")
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;

    /**
     * 分页查询从父字典带出的租户 ID，平台字典的子项为 {@code null}
     * 前端据此在租户工作区隐藏平台字典子项的编辑入口
     */
    @Schema(title = "归属租户 ID", description = "所属字典的归属租户 ID；为空时表示平台字典的子项，租户工作区只读。", example = "1925334124419710977")
    private Long tenantId;

}
