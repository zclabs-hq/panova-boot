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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 当前用户上下文返回的外观、水印、密码修改规则、任务面板天数和单次导出份数上限
 * 后台策略仅通过设置中心权限接口提供
 *
 * @param systemAppearance   系统外观（标题、版权）
 * @param watermark          页面水印
 * @param passwordRule       改密表单校验规则
 * @param taskListDays       任务面板列出最近多少天创建的已结束任务
 * @param maxExportDocuments 单次导出的单据数上限
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Schema(title = "会话运行时设置结果", description = "接口返回的会话运行时设置。")
public record SysRuntimeSettingVO(
    SystemAppearanceSettingVO systemAppearance,
    SysWatermarkSettingVO watermark,
    PasswordRule passwordRule,
    @Schema(title = "任务面板天数", description = "仅限制已结束任务的显示天数，按任务创建时间计算。") int taskListDays,
    @Schema(title = "单次导出单据份数上限", description = "每次提交导出任务时允许选择的最大单据数。") int maxExportDocuments) implements Serializable {

    @Serial
    private static final long serialVersionUID = -4729699494667474194L;

    /**
     * 改密表单校验规则，只含复杂度约束；有效期与提醒天数不下发，
     * 密码过期判定由后端算好后放在用户上下文的密码安全状态中
     *
     * @param minLength        密码最小长度
     * @param requireUppercase 是否要求包含大写字母
     * @param requireLowercase 是否要求包含小写字母
     * @param requireNumber    是否要求包含数字
     * @param requireSymbol    是否要求包含符号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Schema(name = "SysRuntimeSettingVO.PasswordRule", title = "会话运行时设置-改密校验规则", description = "当前会话执行密码修改时使用的校验规则。")
    public record PasswordRule(int minLength, boolean requireUppercase, boolean requireLowercase,
                               boolean requireNumber, boolean requireSymbol) implements Serializable {

        @Serial
        private static final long serialVersionUID = 2745662311315953020L;

    }
}
