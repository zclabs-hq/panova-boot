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

package cn.zclabs.panova.modules.system.infrastructure.message.scene;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.enums.MessagePriority;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneProvider;
import cn.zclabs.panova.modules.system.domain.enums.LoginRiskType;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 认证相关消息场景：验证码、登录方式变更通知和密码到期提醒
 * <p>
 * 验证码和登录方式变更通知只发给本次指定的邮箱或手机号，不按接收人规则展开，也不受接收偏好影响；
 * 一律在平台工作区记录，租户管理员在消息记录中看不到验证码
 * 密码到期提醒由每日任务在用户所属的工作区逐个指定接收人发送，属于系统通知，用户可以按接收偏好关闭
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Component
public class SysAuthMessageSceneProvider implements MessageSceneProvider {

    /**
     * 验证码：登录、绑定邮箱或手机号、验证身份时发送，每次只发一个渠道
     */
    public static final MessageSceneDefinition VERIFY_CODE = MessageSceneDefinition.builder("auth.verify-code")
        .category(MessageCategory.SECURITY)
        .priority(MessagePriority.IMPORTANT)
        .variable("code", MessageVariableType.STRING, 6, "382917")
        .enumVariable("purpose", "auth.verify-code.purpose", "BIND")
        .variable("ttlMinutes", MessageVariableType.NUMBER, "5")
        .defaultChannels(MessageChannel.EMAIL, MessageChannel.SMS)
        .mustDeliver()
        .explicitReceivers()
        .build();

    /**
     * 登录方式变更通知：换绑或解绑邮箱、手机号后发给原地址，账号被盗用时用户能及时发现
     */
    public static final MessageSceneDefinition IDENTITY_CHANGED = MessageSceneDefinition.builder("auth.identity-changed")
        .category(MessageCategory.SECURITY)
        .priority(MessagePriority.IMPORTANT)
        .variable("account", MessageVariableType.STRING, 64, "zhangsan")
        .enumVariable("identityType", "system.identity.type", "EMAIL")
        .enumVariable("changeType", "system.identity.change-type", "REBIND")
        .defaultChannels(MessageChannel.EMAIL, MessageChannel.SMS)
        .mustDeliver()
        .explicitReceivers()
        .build();

    /**
     * 密码到期提醒的跳转目标：个人中心，用户在账号安全中修改密码
     */
    public static final String PROFILE_ROUTE = "Profile";

    /**
     * 密码到期提醒：密码进入到期提醒窗口后，同一到期日提醒一次，已过期仍未改密的用户剩余天数为 0
     * 站内信按工作区隔离，用户所属的每个工作区各一条，邮件只随第一条发送；接收人由任务逐个指定
     */
    public static final MessageSceneDefinition PASSWORD_EXPIRING = MessageSceneDefinition
        .builder("auth.password.expiring")
        .category(MessageCategory.SYSTEM)
        .variable("daysRemaining", MessageVariableType.NUMBER, "7")
        .variable("expireDate", MessageVariableType.DATE, "2026-11-30")
        .action(PROFILE_ROUTE)
        .defaultChannels(MessageChannel.IN_APP, MessageChannel.EMAIL)
        .explicitReceivers()
        .build();

    /**
     * 异地与新设备登录风险预警：基于近 30 天登录会话基线检测到新城市或新设备时向本人发送安全提醒
     */
    public static final MessageSceneDefinition LOGIN_UNUSUAL = MessageSceneDefinition
        .builder("security.login.unusual")
        .category(MessageCategory.SECURITY)
        .priority(MessagePriority.IMPORTANT)
        .variable("loginTime", MessageVariableType.DATETIME, "2026-12-06T12:00:00Z")
        .variable("clientIp", MessageVariableType.STRING, 64, "203.0.113.10")
        .variable("clientRegion", MessageVariableType.STRING, 128, "中国|浙江|杭州")
        .enumVariable("loginDevice", "security.login.unusual.device", "WEB")
        .variable("deviceSummary", MessageVariableType.STRING, 128, "macOS / Chrome")
        .variable("workspaceName", MessageVariableType.STRING, 128, "平台后台")
        .enumVariable("riskType", LoginRiskType.KEY_PREFIX, LoginRiskType.NEW_REGION_AND_DEVICE.name())
        .action(PROFILE_ROUTE)
        .defaultChannels(MessageChannel.IN_APP, MessageChannel.EMAIL)
        .mustDeliver()
        .explicitReceivers()
        .build();

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Override
    public List<MessageSceneDefinition> scenes() {
        return List.of(VERIFY_CODE, IDENTITY_CHANGED, PASSWORD_EXPIRING, LOGIN_UNUSUAL);
    }
}
