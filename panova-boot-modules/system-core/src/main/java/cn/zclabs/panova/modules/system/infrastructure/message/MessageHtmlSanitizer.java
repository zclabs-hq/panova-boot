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
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateContent;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateText;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 邮件正文和手动通知正文的 HTML 白名单清洗
 * <p>
 * 允许标题、段落、列表、链接、图片和基础表格，链接只允许 http、https 和 mailto
 * 模板正文先把占位符和区段标签换成随机标记再清洗，清洗后换回，避免清洗器改写 {@code {{...}}}；
 * 占位符和区段标签不能写在标签或属性中，表格变量必须单独占一个段落；
 * 区段标签不能改动 HTML 结构，开始和结束标签要在同一层，去掉区段内容后正文仍能闭合
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Component
@RequiredArgsConstructor
public class MessageHtmlSanitizer {

    /**
     * 白名单策略
     */
    private static final PolicyFactory POLICY = new HtmlPolicyBuilder()
        .allowElements("p", "div", "br", "hr", "h1", "h2", "h3", "h4", "strong", "b", "em", "i", "u", "s",
            "code", "pre", "blockquote", "ul", "ol", "li", "a", "img", "table", "thead", "tbody", "tr", "th", "td", "span")
        .allowUrlProtocols("http", "https", "mailto")
        .allowAttributes("href", "target").onElements("a")
        .requireRelsOnLinks("noopener", "noreferrer")
        .allowAttributes("src", "alt", "width", "height").onElements("img")
        .allowAttributes("colspan", "rowspan").onElements("th", "td")
        .allowStyling()
        .toFactory();

    /**
     * 块级结束标签和换行标签，提取纯文本时换成空格，避免相邻段落的文字连在一起
     */
    private static final Pattern BLOCK_BREAK = Pattern.compile("<br\\s*/?>|</(p|div|li|h[1-6]|blockquote|tr|td|th)>",
        Pattern.CASE_INSENSITIVE);

    /**
     * 任意标签
     */
    private static final Pattern TAG = Pattern.compile("<[^>]*>");

    /**
     * 清洗结果中的元素标签，分组依次为结束标签的斜杠和元素名
     */
    private static final Pattern ELEMENT = Pattern.compile("<(/?)([a-zA-Z][a-zA-Z0-9]*)[^>]*>");

    /**
     * 白名单中没有结束标签的元素
     */
    private static final Set<String> VOID_ELEMENTS = Set.of("br", "hr", "img");

    /**
     * 只含一个标记的段落或块，填入标记后使用
     */
    private static final String BLOCK_TOKEN = "<(p|div)(?:\\s[^>]*)?>\\s*%s\\s*</\\1>";

    /**
     * 数字形式的字符实体，清洗器会把全角标点、引号等字符写成这种形式
     */
    private static final Pattern NUMERIC_ENTITY = Pattern.compile("&#(x[0-9a-fA-F]{1,6}|X[0-9a-fA-F]{1,6}|\\d{1,7});");

    /**
     * 连续空白
     */
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    /**
     * 标记中的随机部分长度（字节）
     */
    private static final int NONCE_BYTES = 6;

    /**
     * 占位标记格式，依次填入随机部分和序号；只用字母、数字和下划线，清洗器不会转义或拆开
     * 结尾的 {@code _end} 不能去掉，否则序号 1 的标记会成为序号 10 的前缀，查找时误匹配
     */
    private static final String TOKEN_FORMAT = "tpl_var_%s_%d_end";

    /**
     * 生成标记中的随机部分
     */
    private final SecureRandom random = new SecureRandom();

    private final MessageTemplateGuard messageTemplateGuard;

    /**
     * 清洗不含占位符的正文，用于手动通知；正文中的 {@code {{...}}} 按普通文字处理
     *
     * @param html 原始 HTML
     * @return {@link String} 清洗后的 HTML
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public String sanitize(String html) {
        return html == null ? Chars.EMPTY : POLICY.sanitize(html);
    }

    /**
     * 从清洗后的 HTML 提取纯文本摘要：块级结束标签和换行标签换成空格，其余标签去掉，字符实体还原，连续空白合并
     * 只用于本类清洗过的 HTML，标签结构已经规整，不需要完整的 HTML 解析
     *
     * @param html 清洗后的 HTML
     * @return {@link String} 纯文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static String toPlainText(String html) {
        if (StringUtils.isEmpty(html)) {
            return Chars.EMPTY;
        }
        String text = BLOCK_BREAK.matcher(html).replaceAll(Chars.SPACE);
        text = TAG.matcher(text).replaceAll(Chars.EMPTY);
        text = NUMERIC_ENTITY.matcher(text).replaceAll(match -> {
            String code = match.group(1);
            int codePoint = code.charAt(0) == 'x' || code.charAt(0) == 'X'
                ? Integer.parseInt(code.substring(1), 16) : Integer.parseInt(code);
            return Matcher.quoteReplacement(Character.isValidCodePoint(codePoint) ? Character.toString(codePoint) : Chars.EMPTY);
        });
        text = text.replace("&nbsp;", Chars.SPACE)
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", Chars.DOUBLE_QUOTE)
            .replace("&amp;", Chars.AMPERSAND);
        return WHITESPACE.matcher(text).replaceAll(Chars.SPACE).strip();
    }

    /**
     * 清洗含占位符和区段的模板正文
     *
     * @param html           模板正文
     * @param tableVariables 表格类型的变量名
     * @return {@link String} 清洗后的正文；表格变量所在段落统一写成 {@code <div>{{name}}</div>}，
     * 只含一个区段标签的段落改写为标签本身
     * @throws BizException 语法不支持、标签位于 HTML 标签或属性中、标签被清洗掉、表格变量没有单独成段，
     *                      或区段标签改动了 HTML 结构、开始和结束标签不在同一层时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public String sanitizeTemplate(String html, Set<String> tableVariables) {
        if (StringUtils.isEmpty(html)) {
            return Chars.EMPTY;
        }

        // 1. 先检查标签位置，再用随机标记替换，避免 HTML 清洗改写占位符和区段标签
        Marker marker = new Marker(HexFormat.of().formatHex(randomBytes()), tableVariables);
        marker.mark(MessageTemplateText.parse(html).segments());

        // 2. 按白名单清洗，确认每个标记仍完整保留
        String sanitized = POLICY.sanitize(marker.marked.toString());
        for (Map.Entry<String, String> entry : marker.tags.entrySet()) {
            String token = entry.getKey();
            int first = sanitized.indexOf(token);
            if (first < 0 || sanitized.indexOf(token, first + token.length()) >= 0 || insideTag(sanitized, first)) {
                throw BizException.i18n("message.template.html.variable-removed", entry.getValue());
            }
        }

        // 3. 有区段时检查结构和层级，只含区段标签的段落改写为标签本身
        if (!marker.sections.isEmpty()) {
            sanitized = checkSections(sanitized, marker);
        }

        // 4. 表格变量必须单独成段，最后把标记还原为模板标签
        for (Map.Entry<String, String> entry : marker.tables.entrySet()) {
            sanitized = isolateTable(sanitized, entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, String> entry : marker.tags.entrySet()) {
            sanitized = sanitized.replace(entry.getKey(), entry.getValue());
        }
        return sanitized;
    }

    /**
     * 清洗模板中站内信和邮件的 HTML 正文
     *
     * @param definition 场景定义
     * @param template   模板，原地替换正文；出错时信息中带语言
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public void sanitizeBodies(MessageSceneDefinition definition, SysMessageTemplate template) {
        Set<String> tables = definition.tableVariables();
        for (MessageChannel channel : List.of(MessageChannel.IN_APP, MessageChannel.EMAIL)) {
            Map<String, MessageTemplateContent> contents = template.getContents().get(channel);
            if (contents != null) {
                contents.replaceAll((locale, content) -> content == null ? null : messageTemplateGuard.inField(
                    channel, locale, "body", () -> content.withBody(sanitizeTemplate(content.body(), tables))));
            }
        }
    }

    /**
     * 表格变量必须是一个段落或块的全部内容，统一改写为 {@code <div>标记</div>}，渲染时整块替换为表格
     *
     * @param html  清洗后的正文
     * @param token 表格变量的标记
     * @param name  变量名
     * @return {@link String} 改写后的正文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static String isolateTable(String html, String token, String name) {
        Pattern block = Pattern.compile(BLOCK_TOKEN.formatted(Pattern.quote(token)));
        Matcher matcher = block.matcher(html);
        if (!matcher.find()) {
            throw BizException.i18n("message.template.table.position", name);
        }
        return "%s<div>%s</div>%s".formatted(html.substring(0, matcher.start()), token, html.substring(matcher.end()));
    }

    /**
     * 检查区段标签：去掉区段标记后的清洗结果必须与不带区段标记的清洗结果相同，否则说明标签写在表格行或列表项之间，
     * 被清洗器移动或包装；只含一个区段标签的段落改写为标签本身；每个区段的开始和结束标签外层元素相同，
     * 去掉区段内容后前后两段仍能闭合
     *
     * @param sanitized 清洗后、尚未还原标记的正文
     * @param marker    标记结果
     * @return {@link String} 改写独立段落后的正文
     * @throws BizException 区段标签改动了 HTML 结构，或开始和结束标签不在同一层时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static String checkSections(String sanitized, Marker marker) {
        // 1. 区段标记不能改动清洗后的结构
        String stripped = sanitized;
        for (SectionTokens section : marker.sections) {
            stripped = stripped.replace(section.open(), Chars.EMPTY).replace(section.close(), Chars.EMPTY);
        }
        if (!stripped.equals(POLICY.sanitize(marker.withoutSections.toString()))) {
            throw BizException.i18n("message.template.section.position");
        }

        // 2. 富文本中单独一行的区段标签会成为只含标签的段落，去掉段落本身，避免输出空段落
        String result = sanitized;
        for (SectionTokens section : marker.sections) {
            for (String token : List.of(section.open(), section.close())) {
                result = Pattern.compile(BLOCK_TOKEN.formatted(Pattern.quote(token))).matcher(result)
                    .replaceFirst(token);
            }
        }

        // 3. 开始和结束标签的外层元素相同，区段内容整体去掉后正文仍能闭合
        for (SectionTokens section : marker.sections) {
            if (!openElements(result, result.indexOf(section.open()))
                .equals(openElements(result, result.indexOf(section.close())))) {
                throw BizException.i18n("message.template.section.unbalanced", section.section().openTag(),
                    section.section().closeTag());
            }
        }
        return result;
    }

    /**
     * 清洗结果中某个位置外层尚未结束的元素，从外到内；清洗结果的标签都已配对
     *
     * @param html  清洗后的正文
     * @param index 位置
     * @return {@link List} 元素名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static List<String> openElements(String html, int index) {
        Deque<String> elements = new ArrayDeque<>();
        Matcher matcher = ELEMENT.matcher(html).region(0, index);
        while (matcher.find()) {
            String name = matcher.group(2).toLowerCase(Locale.ROOT);
            if (VOID_ELEMENTS.contains(name)) {
                continue;
            }
            if (matcher.group(1).isEmpty()) {
                elements.push(name);
            } else if (name.equals(elements.peek())) {
                elements.pop();
            }
        }
        return new ArrayList<>(elements.reversed());
    }

    /**
     * 判断清洗后正文的某个位置是否在标签内；清洗结果的属性值都带引号，且不含未转义的尖括号
     *
     * @param html  清洗后的正文
     * @param index 位置
     * @return {@code boolean} 在标签内为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static boolean insideTag(String html, int index) {
        return html.lastIndexOf('<', index) > html.lastIndexOf('>', index);
    }

    /**
     * 生成标记中的随机部分，防止与正文中的普通文字重合
     *
     * @return {@code byte[]} 随机字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private byte[] randomBytes() {
        byte[] bytes = new byte[NONCE_BYTES];
        random.nextBytes(bytes);
        return bytes;
    }

    /**
     * 一个区段的开始和结束标记
     *
     * @param section 区段
     * @param open    开始标签的标记
     * @param close   结束标签的标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private record SectionTokens(MessageTemplateText.Section section, String open, String close) {
    }

    /**
     * 把模板片段写成带随机标记的 HTML，同时写一份不含区段标记的副本，用于比较区段标签是否改动了结构
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static final class Marker {

        /**
         * 标记中的随机部分
         */
        private final String nonce;

        /**
         * 表格类型的变量名
         */
        private final Set<String> tableVariables;

        /**
         * 标记到模板标签的对应，按出现顺序
         */
        private final Map<String, String> tags = new LinkedHashMap<>();

        /**
         * 表格变量的标记到变量名的对应
         */
        private final Map<String, String> tables = new LinkedHashMap<>();

        /**
         * 区段的标记，内层区段在前
         */
        private final List<SectionTokens> sections = new ArrayList<>();

        /**
         * 带全部标记的 HTML
         */
        private final StringBuilder marked = new StringBuilder();

        /**
         * 只带变量标记的 HTML
         */
        private final StringBuilder withoutSections = new StringBuilder();

        /**
         * 判断标签是否写在 HTML 标签内
         */
        private final TagScanner scanner = new TagScanner();

        /**
         * 创建标记器
         *
         * @param nonce          标记中的随机部分
         * @param tableVariables 表格类型的变量名
         */
        Marker(String nonce, Set<String> tableVariables) {
            this.nonce = nonce;
            this.tableVariables = tableVariables;
        }

        /**
         * 依次写出片段，区段递归写出子片段
         *
         * @param segments 片段
         * @throws BizException 占位符或区段标签写在 HTML 标签或属性中时
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        void mark(List<MessageTemplateText.Segment> segments) {
            for (MessageTemplateText.Segment segment : segments) {
                switch (segment) {
                    case MessageTemplateText.Literal(String text) -> {
                        scanner.feed(text);
                        marked.append(text);
                        withoutSections.append(text);
                    }
                    case MessageTemplateText.Placeholder placeholder -> {
                        String token = token(placeholder.tag());
                        if (tableVariables.contains(placeholder.name())) {
                            tables.put(token, placeholder.name());
                        }
                        marked.append(token);
                        withoutSections.append(token);
                    }
                    case MessageTemplateText.Section section -> {
                        String open = token(section.openTag());
                        marked.append(open);
                        mark(section.children());
                        String close = token(section.closeTag());
                        marked.append(close);
                        sections.add(new SectionTokens(section, open, close));
                    }
                }
            }
        }

        /**
         * 为一个模板标签生成标记
         *
         * @param tag 模板标签
         * @return {@link String} 标记
         * @throws BizException 标签写在 HTML 标签或属性中时
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        private String token(String tag) {
            if (scanner.insideTag()) {
                throw BizException.i18n("message.template.html.variable-in-tag", tag);
            }
            String token = TOKEN_FORMAT.formatted(nonce, tags.size());
            tags.put(token, tag);
            return token;
        }
    }

    /**
     * 逐段读取原始 HTML，记录当前位置是否处于标签内（含属性值中的引号）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static final class TagScanner {

        /**
         * 是否处于标签内
         */
        private boolean inTag;

        /**
         * 当前属性值的引号，没有时为 0
         */
        private char quote;

        /**
         * 上一个字符，用于判断 {@code <} 是否开始一个标签
         */
        private boolean pendingOpen;

        /**
         * 读取一段文字
         *
         * @param text 文字
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        void feed(String text) {
            for (int index = 0; index < text.length(); index++) {
                char current = text.charAt(index);
                if (pendingOpen) {
                    pendingOpen = false;
                    inTag = Character.isLetter(current) || current == '/' || current == '!' || current == '?';
                    if (inTag) {
                        continue;
                    }
                }
                if (inTag) {
                    if (quote != 0) {
                        quote = current == quote ? 0 : quote;
                    } else if (current == '"' || current == '\'') {
                        quote = current;
                    } else if (current == '>') {
                        inTag = false;
                    }
                } else if (current == '<') {
                    pendingOpen = true;
                }
            }
        }

        /**
         * 当前位置是否处于标签内；紧跟在 {@code <} 后面的占位符也算在标签内
         *
         * @return {@code boolean} 在标签内为 true
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        boolean insideTag() {
            return inTag || pendingOpen;
        }
    }
}
