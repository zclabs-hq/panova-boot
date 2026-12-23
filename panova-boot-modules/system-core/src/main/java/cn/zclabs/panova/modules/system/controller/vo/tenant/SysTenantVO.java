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

package cn.zclabs.panova.modules.system.controller.vo.tenant;

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import tools.jackson.databind.JsonNode;

import java.io.Serial;
import java.time.LocalDate;
import java.util.List;

/**
 * 租户响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "系统租户", description = "系统租户的主档、订阅状态和到期信息。")
public class SysTenantVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 7239102837465921084L;

    /**
     * 租户名称（简称）
     */
    @Schema(title = "租户名称", description = "接口返回的租户名称（简称）。", example = "示例租户")
    private String name;

    /**
     * 租户全称
     */
    @Schema(title = "租户全称", description = "租户登记使用的完整名称。", example = "示例租户有限责任公司")
    private String fullName;

    /**
     * 租户编码
     */
    @Schema(title = "租户编码", description = "用于识别租户的业务编码。", example = "demo_tenant")
    private String code;

    /**
     * 租户描述
     */
    @Schema(title = "租户描述", description = "对租户业务用途或背景的补充说明。", example = "演示用租户")
    private String description;

    /**
     * 租户生命周期：0-禁用 1-启用 2-归档
     */
    @Schema(title = "租户状态", description = "租户状态：0 表示禁用，1 表示启用，2 表示归档。", example = "1")
    private Integer status;

    /**
     * 所有者用户ID
     */
    @Schema(title = "所有者用户 ID", description = "用于标识所有者用户的唯一编号。", example = "1888888888888888888")
    private Long ownerUserId;

    /**
     * 套餐 ID
     */
    @Schema(title = "套餐 ID", description = "租户当前关联的套餐唯一编号")
    private Long planId;

    /**
     * 套餐名称
     */
    @Schema(title = "套餐名称", description = "租户当前关联的套餐显示名称")
    private String planName;

    /**
     * 到期宽限天数
     */
    @Schema(title = "宽限天数", description = "当前套餐允许订阅到期后继续进入租户的天数，0 表示无宽限期")
    private int graceDays;

    /**
     * 租户单独配额
     */
    @Schema(title = "单独配额", description = "按配额编码返回租户覆盖值，缺少项继承套餐；-1 表示不限，0 表示无额度，正数表示上限")
    private JsonNode quotaOverrides;

    /**
     * 详情附带各项配额和用量，列表查询不计算
     */
    @Schema(title = "配额用量", description = "仅详情返回成员数、文件空间及当月短信和邮件的配额与已用量")
    private List<SysTenantUsageVO> usage;

    /**
     * 到期日期
     */
    @Schema(title = "到期日期", description = "租户订阅服务的到期日期。", example = "2027-12-31")
    private LocalDate expiredDate;

    /**
     * 新文件使用的存储标识，为空时使用平台默认存储
     */
    @Schema(title = "文件存储", description = "租户新上传文件使用的存储标识，为空时使用平台默认存储。", example = "local-primary")
    private String fileStorageCode;
}
