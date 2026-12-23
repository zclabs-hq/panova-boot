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

import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.api.enums.SettingScope;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import tools.jackson.databind.node.ObjectNode;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 设置中心各组生效值及字段权限
 *
 * @param systemAppearance    系统外观
 * @param userPreference      偏好设置（用户界面偏好的默认值）
 * @param watermark           页面水印
 * @param passwordPolicy      密码安全策略
 * @param loginIdentityPolicy 登录身份策略
 * @param loginSessionPolicy  登录会话安全策略
 * @param loginLockPolicy     登录失败锁定策略
 * @param loginCaptchaPolicy  登录人机验证策略
 * @param verifyCodePolicy    验证码发送策略
 * @param ipBlockPolicy       IP 黑名单
 * @param impersonationPolicy 平台代入安全策略
 * @param tableFilterPolicy   高级筛选策略
 * @param excelPolicy         Excel 导入导出设置
 * @param fileUploadPolicy    文件上传规则
 * @param messagePolicy       消息与邮件设置
 * @param monitorAlertPolicy  系统监控告警策略
 * @param recycleBinPolicy    回收站策略
 * @param extensions          插件登记的设置，租户视图不返回平台专属值
 * @param fields              当前视图字段状态
 * @param ipAllowPolicy       IP 白名单
 * @param editMeta            管理端编辑所需的记录 ID 与版本号，仅管理查询接口返回，不写入运行时缓存
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Builder
@Schema(title = "设置中心结果", description = "接口返回的设置中心。")
public record SysSettingViewVO(
    SystemAppearanceSettingVO systemAppearance,
    SysUserPreferenceSettingVO userPreference,
    SysWatermarkSettingVO watermark,
    SysPasswordSettingVO passwordPolicy,
    SysLoginIdentitySettingVO loginIdentityPolicy,
    SysLoginSessionSettingVO loginSessionPolicy,
    SysLoginLockSettingVO loginLockPolicy,
    SysLoginCaptchaSettingVO loginCaptchaPolicy,
    SysVerifyCodeSettingVO verifyCodePolicy,
    SysIpBlockSettingVO ipBlockPolicy,
    SysImpersonationSettingVO impersonationPolicy,
    SysTableFilterSettingVO tableFilterPolicy,
    SysExcelSettingVO excelPolicy,
    SysFileUploadSettingVO fileUploadPolicy,
    SysMessageSettingVO messagePolicy,
    SysMonitorAlertSettingVO monitorAlertPolicy,
    SysRecycleBinSettingVO recycleBinPolicy,
    Map<String, ObjectNode> extensions,
    List<Field> fields,
    SysIpAllowSettingVO ipAllowPolicy,
    @JsonInclude(JsonInclude.Include.NON_NULL)
    Map<String, SettingEditMetaVO> editMeta) implements Serializable {

    @Serial
    private static final long serialVersionUID = -1474463653902098310L;

    /**
     * 单个设置组编辑校验所需的 ID 与版本号，随当次数据库查询一并返回
     *
     * @param id                当前作用域设置值记录 ID，未覆盖时为空
     * @param version           当前作用域设置值记录版本，未覆盖时为空
     * @param definitionVersion 设置定义记录版本
     * @param inheritedId       继承来源（平台）设置值记录 ID，平台视图或独立策略为空
     * @param inheritedVersion  继承来源（平台）设置值记录版本，平台视图或独立策略为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @Schema(name = "SysSettingViewVO.SettingEditMetaVO", title = "设置编辑元数据", description = "用于乐观锁校验的设置值与定义版本快照。")
    public record SettingEditMetaVO(
        Long id,
        Integer version,
        Integer definitionVersion,
        Long inheritedId,
        Integer inheritedVersion) implements Serializable {

        @Serial
        private static final long serialVersionUID = 5148731092837465192L;
    }

    /**
     * 设置字段在当前视图中的状态
     *
     * @param settingKey 设置组 key
     * @param fieldKey   字段 key
     * @param access     字段访问级别
     * @param visible    当前视图是否显示
     * @param editable   当前视图是否可编辑
     * @param source     当前生效值来源，取 {@link SettingScope} 的 code：0-平台 1-租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Builder
    @Schema(name = "SysSettingViewVO.Field", title = "设置字段状态", description = "设置字段是否可见、可编辑以及配置是否有效。")
    public record Field(
        String settingKey,
        String fieldKey,
        SettingFieldAccess access,
        boolean visible,
        boolean editable,
        Integer source) implements Serializable {

        @Serial
        private static final long serialVersionUID = 7066806984809567381L;

    }
}
