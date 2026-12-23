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

package cn.zclabs.panova.modules.system.domain.policy;

import cn.zclabs.panova.common.constants.Chars;

/**
 * 各渠道的内容规则：长度上限、截断方式和短信计费条数
 * <p>
 * 长度按字符计，一个汉字、一个字母或一个表情都算 1 个字
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
public final class MessageContentPolicy {

    /**
     * 站内信标题上限；渲染后超长时截断
     */
    public static final int IN_APP_TITLE_MAX = 100;

    /**
     * 站内信正文上限，按去掉 HTML 标签后的文字计；也是列表摘要的上限
     */
    public static final int IN_APP_BODY_MAX = 500;

    /**
     * 站内信正文模板上限，含 HTML 标签
     */
    public static final int IN_APP_BODY_HTML_MAX = 10_000;

    /**
     * 邮件主题上限
     */
    public static final int EMAIL_SUBJECT_MAX = 200;

    /**
     * 邮件正文模板上限，含 HTML 标签
     */
    public static final int EMAIL_BODY_MAX = 50_000;

    /**
     * 短信预览文案上限
     */
    public static final int SMS_PREVIEW_MAX = 500;

    /**
     * 即时通讯消息标题上限
     */
    public static final int IM_TITLE_MAX = 128;

    /**
     * 即时通讯消息正文上限
     */
    public static final int IM_BODY_MAX = 4_000;

    /**
     * 单条短信可容纳的字数
     */
    private static final int SMS_SINGLE = 70;

    /**
     * 长短信拆分后每条的字数
     */
    private static final int SMS_SPLIT = 67;

    private MessageContentPolicy() {
    }

    /**
     * 计算字数
     *
     * @param text 文本，可为空
     * @return {@code int} 字数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public static int length(String text) {
        return text == null ? 0 : text.codePointCount(0, text.length());
    }

    /**
     * 超过上限时截断，并以省略号结尾，结果不超过上限
     *
     * @param text 文本
     * @param max  上限
     * @return {@link String} 截断后的文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public static String truncate(String text, int max) {
        if (length(text) <= max) {
            return text;
        }
        int end = text.offsetByCodePoints(0, max - 1);
        return "%s%s".formatted(text.substring(0, end), Chars.ELLIPSIS);
    }

    /**
     * 换行替换为空格，用于邮件主题
     *
     * @param text 文本
     * @return {@link String} 单行文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public static String singleLine(String text) {
        return text == null ? null : text.replaceAll("\\R", Chars.SPACE);
    }

    /**
     * 是否含有换行
     *
     * @param text 文本
     * @return {@code boolean} 含有换行为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public static boolean hasLineBreak(String text) {
        return text != null && (text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0);
    }

    /**
     * 短信计费条数：70 字以内 1 条，超过后按每条 67 字计
     *
     * @param length 字数
     * @return {@code int} 条数；没有内容时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public static int smsSegments(int length) {
        if (length <= 0) {
            return 0;
        }
        return length <= SMS_SINGLE ? 1 : (length + SMS_SPLIT - 1) / SMS_SPLIT;
    }
}
