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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimits;
import cn.zclabs.panova.modules.system.controller.vo.setting.*;
import cn.zclabs.panova.modules.system.domain.setting.*;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

/**
 * 设置中心对象转换器（MapStruct）
 * <p>
 * 将各设置组的生效值转换为对外返回的 VO；包含多个设置组的 {@code SysSettingViewVO} 由服务层组装
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysSettingAssembler {

    /**
     * 系统外观生效值 → 结果对象
     *
     * @param setting 系统外观生效值
     * @return {@link SystemAppearanceSettingVO} 系统外观结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SystemAppearanceSettingVO toVO(SystemAppearanceSetting setting);

    /**
     * 偏好设置生效值 → 结果对象
     *
     * @param setting 偏好设置生效值
     * @return {@link SysUserPreferenceSettingVO} 偏好设置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    SysUserPreferenceSettingVO toVO(UserPreferenceSetting setting);

    /**
     * 页面水印生效值 → 结果对象
     *
     * @param setting 页面水印生效值
     * @return {@link SysWatermarkSettingVO} 页面水印结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SysWatermarkSettingVO toVO(WatermarkSetting setting);

    /**
     * 密码安全策略生效值 → 结果对象
     *
     * @param setting 密码安全策略生效值
     * @return {@link SysPasswordSettingVO} 密码安全策略结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    SysPasswordSettingVO toVO(PasswordSetting setting);

    /**
     * 登录身份策略生效值 → 结果对象
     *
     * @param setting 登录身份策略生效值
     * @return {@link SysLoginIdentitySettingVO} 登录身份策略结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    SysLoginIdentitySettingVO toVO(LoginIdentitySetting setting);

    /**
     * 扫码平台登录配置 → 结果对象，应用密钥换成掩码
     *
     * @param setting 扫码平台登录配置
     * @return {@link SysLoginIdentitySettingVO.OAuthLogin} 扫码平台登录配置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    @Mapping(target = "appSecret", source = "appSecret", qualifiedByName = "maskSecret")
    SysLoginIdentitySettingVO.OAuthLogin toVO(OAuthLoginSetting setting);

    /**
     * 验证码策略生效值 → 结果对象
     *
     * @param setting 验证码策略生效值
     * @return {@link SysVerifyCodeSettingVO} 验证码策略结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    SysVerifyCodeSettingVO toVO(VerifyCodeSetting setting);

    /**
     * 验证码策略生效值 → 签发验证码时的限制；有效期和重发间隔按分钟、秒数换算成时长
     *
     * @param setting 验证码策略生效值
     * @return {@link VerifyCodeManager.Limits} 验证码限制
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Mapping(target = "ttl", expression = "java(setting.ttl())")
    @Mapping(target = "resendInterval", expression = "java(setting.resendInterval())")
    VerifyCodeManager.Limits toLimits(VerifyCodeSetting setting);

    /**
     * IP 黑名单生效值 → 结果对象
     *
     * @param setting IP 黑名单生效值
     * @return {@link SysIpBlockSettingVO} IP 黑名单结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    SysIpBlockSettingVO toVO(IpBlockSetting setting);

    /**
     * IP 黑名单规则 → 结果对象
     *
     * @param rule IP 黑名单规则
     * @return {@link SysIpBlockSettingVO.Rule} IP 黑名单规则结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    SysIpBlockSettingVO.Rule toVO(IpBlockSetting.Rule rule);

    /**
     * 登录会话安全策略生效值 → 结果对象
     *
     * @param setting 登录会话安全策略生效值
     * @return {@link SysLoginSessionSettingVO} 登录会话安全策略结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    SysLoginSessionSettingVO toVO(LoginSessionSetting setting);

    /**
     * 登录失败锁定策略生效值 → 结果对象
     *
     * @param setting 登录失败锁定策略生效值
     * @return {@link SysLoginLockSettingVO} 登录失败锁定策略结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    SysLoginLockSettingVO toVO(LoginLockSetting setting);

    /**
     * 登录人机验证策略生效值 → 结果对象
     *
     * @param setting 登录人机验证策略生效值
     * @return {@link SysLoginCaptchaSettingVO} 登录人机验证策略结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    SysLoginCaptchaSettingVO toVO(LoginCaptchaSetting setting);

    /**
     * 平台代入安全策略生效值 → 结果对象
     *
     * @param setting 平台代入安全策略生效值
     * @return {@link SysImpersonationSettingVO} 平台代入安全策略结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    SysImpersonationSettingVO toVO(ImpersonationSetting setting);

    /**
     * 高级筛选策略生效值 → 结果对象
     *
     * @param setting 高级筛选策略生效值
     * @return {@link SysTableFilterSettingVO} 高级筛选策略结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    SysTableFilterSettingVO toVO(TableFilterSetting setting);

    /**
     * 高级筛选策略生效值 → 筛选编译时用的上限
     *
     * @param setting 高级筛选策略生效值
     * @return {@link TableFilterLimits} 筛选上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-14
     */
    TableFilterLimits toLimits(TableFilterSetting setting);

    /**
     * 文件上传规则转为结果对象
     *
     * @param setting 文件上传规则
     * @return {@link SysFileUploadSettingVO} 文件上传规则结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    SysFileUploadSettingVO toVO(FileUploadSetting setting);

    /**
     * 读取工作区 Excel 任务上限
     *
     * @param setting 工作区生效设置
     * @return {@link SysExcelSettingVO} 管理端可展示的导入导出限制
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    SysExcelSettingVO toVO(ExcelSetting setting);

    /**
     * 消息与邮件设置转为结果对象
     *
     * @param setting 消息与邮件设置
     * @return {@link SysMessageSettingVO} 消息与邮件设置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    SysMessageSettingVO toVO(MessageSetting setting);

    /**
     * 系统监控告警策略转为结果对象
     *
     * @param setting 系统监控告警策略
     * @return {@link SysMonitorAlertSettingVO} 系统监控告警策略结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    SysMonitorAlertSettingVO toVO(MonitorAlertSetting setting);

    /**
     * 系统外观生效值 → 版权展示对象；仅取版权开关与文案两字段，供登录页等无鉴权场景展示
     *
     * @param setting 系统外观生效值
     * @return {@link SysSettingCopyrightVO} 版权展示结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SysSettingCopyrightVO toCopyrightVO(SystemAppearanceSetting setting);

    /**
     * 密钥换成掩码，设置页据此显示“已保存”，提交掩码或留空时后端沿用原密文
     *
     * @param secret 密钥密文
     * @return {@link String} 已保存时为掩码，未保存时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    @Named("maskSecret")
    default String maskSecret(String secret) {
        return secret == null ? null : Chars.MASK;
    }

    /**
     * IP 白名单生效值 → 结果对象
     *
     * @param setting IP 白名单生效值
     * @return {@link SysIpAllowSettingVO} IP 白名单结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    SysIpAllowSettingVO toVO(IpAllowSetting setting);

    /**
     * 回收站策略生效值转为结果对象
     *
     * @param setting 回收站策略生效值
     * @return {@link SysRecycleBinSettingVO} 回收站策略结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    SysRecycleBinSettingVO toVO(RecycleBinSetting setting);
}
