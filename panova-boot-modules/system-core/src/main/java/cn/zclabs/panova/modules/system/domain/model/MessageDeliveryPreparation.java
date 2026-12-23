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

package cn.zclabs.panova.modules.system.domain.model;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.enums.MessageReceiverType;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageAddress;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageChannelDeliveryMode;
import lombok.Builder;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 一次准备共用的数据
 *
 * @param message         消息
 * @param definition      场景定义
 * @param template        生效模板，手动消息为空
 * @param channels        本次准备的渠道
 * @param accounts        可用渠道到账号编码
 * @param accountNames    可用渠道到账号显示名称
 * @param deliveryModes   可用渠道到投递模式（群机器人或应用直达）
 * @param companyName     公司名称，优先取消息设置
 * @param systemName      系统名称
 * @param brand           邮件页眉和页脚
 * @param logo            邮件 Logo 文件，没有时为空
 * @param attachmentError 邮件附件不可用的原因，附件正常时为空
 * @param actionUrl       邮件与即时通讯跳转链接，可为空
 * @param now             准备时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Builder
public record MessageDeliveryPreparation(SysMessage message, MessageSceneDefinition definition,
                                         SysMessageTemplate template,
                                         List<MessageChannel> channels, Map<MessageChannel, String> accounts,
                                         Map<MessageChannel, String> accountNames,
                                         Map<MessageChannel, MessageChannelDeliveryMode> deliveryModes,
                                         String companyName,
                                         String systemName, MessageEmailBrand brand, SysFile logo,
                                         BizException attachmentError, String actionUrl, Instant now) {

    /**
     * 补齐可选映射默认值
     *
     * @param message         消息
     * @param definition      场景定义
     * @param template        生效模板
     * @param channels        本次准备的渠道
     * @param accounts        可用渠道到账号编码
     * @param accountNames    可用渠道到账号显示名称
     * @param deliveryModes   可用渠道到投递模式
     * @param companyName     公司名称
     * @param systemName      系统名称
     * @param brand           邮件页眉和页脚
     * @param logo            邮件 Logo 文件
     * @param attachmentError 邮件附件不可用的原因
     * @param actionUrl       跳转链接
     * @param now             准备时间
     */
    public MessageDeliveryPreparation {
        accountNames = Objects.requireNonNullElse(accountNames, Map.of());
        deliveryModes = Objects.requireNonNullElse(deliveryModes, Map.of());
    }

    /**
     * 判断指定渠道是否配置为群机器人投递模式
     *
     * @param channel 渠道
     * @return {@code boolean} 群机器人模式返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public boolean isBotChannel(MessageChannel channel) {
        return deliveryModes.get(channel) == MessageChannelDeliveryMode.BOT;
    }

    /**
     * 准备投递时的一个接收人
     * <p>
     * 内部用户的邮件、短信和即时通讯渠道只发到已验证或已绑定的身份；外部地址由业务或规则直接给出，不要求验证
     *
     * @param type             接收人类型
     * @param userId           内部用户 ID
     * @param name             名称
     * @param locale           使用的语言
     * @param zone             时区
     * @param key              去重键
     * @param address          外部地址，内部用户为空
     * @param email            内部用户的邮箱，已验证时取身份中的地址，否则取联系方式
     * @param phone            内部用户的手机号，已验证时取身份中的地址，否则取联系方式
     * @param verifiedChannels 内部用户地址已验证的渠道，外部地址为空集合
     * @param imIdentifiers    内部用户已绑定的即时通讯平台标识（按渠道索引）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @Builder
    public record Recipient(MessageReceiverType type, Long userId, String name, String locale, ZoneId zone,
                            String key, MessageAddress address, String email, String phone,
                            Set<MessageChannel> verifiedChannels, Map<MessageChannel, String> imIdentifiers) {

        /**
         * 未设置已验证渠道或即时通讯标识时视为空集合
         *
         * @param type             接收人类型
         * @param userId           内部用户 ID
         * @param name             名称
         * @param locale           使用的语言
         * @param zone             时区
         * @param key              去重键
         * @param address          外部地址
         * @param email            内部用户的邮箱
         * @param phone            内部用户的手机号
         * @param verifiedChannels 已验证的渠道
         * @param imIdentifiers    已绑定的即时通讯平台标识
         */
        public Recipient {
            verifiedChannels = Objects.requireNonNullElse(verifiedChannels, Set.of());
            imIdentifiers = Objects.requireNonNullElse(imIdentifiers, Map.of());
        }
    }
}
