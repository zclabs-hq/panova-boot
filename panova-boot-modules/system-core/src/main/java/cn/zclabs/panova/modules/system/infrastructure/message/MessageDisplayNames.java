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

package cn.zclabs.panova.modules.system.infrastructure.message;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.context.support.DefaultMessageSourceResolvable;

/**
 * 生成消息中心提示、接收人列表和消息正文里显示的渠道名称与用户名称
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
public final class MessageDisplayNames {

    private MessageDisplayNames() {
    }

    /**
     * 渠道名称
     *
     * @param channel 渠道
     * @return {@link String} 当前语言的名称；渠道为空时为空串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static String channel(MessageChannel channel) {
        return channel == null ? Chars.EMPTY : I18nUtils.getMessage("message.channel.%s".formatted(channel.name()));
    }

    /**
     * 渠道名称的翻译项，作为操作日志内容的参数，随内容按简体中文渲染，不取操作人的界面语言
     *
     * @param channel 渠道，不为空
     * @return {@link MessageSourceResolvable} 渠道名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static MessageSourceResolvable channelName(MessageChannel channel) {
        return new DefaultMessageSourceResolvable("message.channel.%s".formatted(channel.name()));
    }

    /**
     * 用户名称：真实姓名、昵称、账号依次取第一个不为空的
     * 名称会进入消息正文和投递记录，所以真实姓名优先
     *
     * @param realName 真实姓名
     * @param nickname 昵称
     * @param account  账号
     * @return {@link String} 名称；都为空时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static String user(String realName, String nickname, String account) {
        return StringUtils.firstNonBlank(realName, nickname, account);
    }

    /**
     * 模板名称；预置模板的名称是 i18n 键，按当前语言显示，其余原样显示
     *
     * @param name 模板名称或 i18n 键
     * @return {@link String} 名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static String template(String name) {
        return I18nUtils.getMessageOrDefault(name, name);
    }
}
