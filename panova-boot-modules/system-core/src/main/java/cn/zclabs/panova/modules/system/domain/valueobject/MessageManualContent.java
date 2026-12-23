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

package cn.zclabs.panova.modules.system.domain.valueobject;

import java.io.Serial;
import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 手动发送时填写的内容，到点直接使用，不经过通用模板
 *
 * @param title   标题，同时作为邮件主题
 * @param content 清洗后的 HTML 正文
 * @param summary 纯文本摘要，用于站内信列表
 * @param sms     本次短信使用的账号、服务商模板和参数，未发短信时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
public record MessageManualContent(String title, String content, String summary,
                                   Sms sms) implements Serializable {

    @Serial
    private static final long serialVersionUID = 3598578176187615604L;

    /**
     * 手动发送短信时本次选择的账号和服务商审核模板；自由编写的正文不会转成短信
     *
     * @param channelCode  短信账号编码
     * @param templateCode 服务商模板编号，须已在该账号审核通过
     * @param signName     短信签名
     * @param params       模板参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public record Sms(String channelCode, String templateCode, String signName,
                      Map<String, String> params) implements Serializable {

        @Serial
        private static final long serialVersionUID = -1744551338026201054L;

        /**
         * 参数为空时使用空映射，保持填写顺序
         *
         * @param channelCode  短信账号编码
         * @param templateCode 服务商模板编号
         * @param signName     短信签名
         * @param params       模板参数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-18
         */
        public Sms {
            params = params == null ? Map.of() : new LinkedHashMap<>(params);
        }
    }
}
