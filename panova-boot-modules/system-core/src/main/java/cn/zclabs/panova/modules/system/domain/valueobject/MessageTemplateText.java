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

import cn.zclabs.panova.common.exception.BizException;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 解析后的模板文本，由文字、变量占位符和区段组成，借用 Mustache 的写法
 * <p>
 * 支持变量 {@code {{name}}}、区段 {@code {{#name}}…{{/name}}} 和反向区段 {@code {{^name}}…{{/name}}}；
 * 片段引用、不转义输出、修改分隔符和注释（左花括号后紧跟 &gt;、&amp;、=、! 或第三个左花括号）一律拒绝，
 * 没有比较和表达式；渲染时逐段输出，变量值中即使含有占位符写法也不会再次解析
 *
 * @param segments 顶层片段，按出现顺序
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageTemplateText(List<Segment> segments) {

    /**
     * 区段最多嵌套的层数
     */
    public static final int MAX_SECTION_DEPTH = 3;

    /**
     * 变量名：字母开头，只含字母和数字，与场景变量声明规则一致
     */
    private static final Pattern NAME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9]{0,63}$");

    /**
     * 占位符开头
     */
    private static final String OPEN = "{{";

    /**
     * 占位符结尾
     */
    private static final String CLOSE = "}}";

    /**
     * 区段开始标记
     */
    private static final char SECTION = '#';

    /**
     * 反向区段开始标记
     */
    private static final char INVERTED = '^';

    /**
     * 区段结束标记
     */
    private static final char SECTION_END = '/';

    /**
     * 紧跟在两个左花括号后面时表示不支持的 Mustache 语法的字符
     */
    private static final String FORBIDDEN_MARKS = ">&=!{";

    /**
     * 片段复制为不可变列表
     *
     * @param segments 顶层片段
     */
    public MessageTemplateText {
        segments = List.copyOf(segments);
    }

    /**
     * 解析模板文本
     *
     * @param source 模板文本，可为空
     * @return {@link MessageTemplateText} 解析结果；文本为空时没有片段
     * @throws BizException 使用了不支持的语法、占位符没有闭合、变量名不合法，或区段没有配对、嵌套过深时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static MessageTemplateText parse(String source) {
        List<Segment> root = new ArrayList<>();
        if (StringUtils.isEmpty(source)) {
            return new MessageTemplateText(root);
        }
        Deque<OpenSection> opened = new ArrayDeque<>();
        int cursor = 0;
        while (cursor < source.length()) {
            // 1. 保留标签前的原始文字，写入当前所在的区段；后面没有标签时收下剩余全文
            List<Segment> current = opened.isEmpty() ? root : opened.peek().children();
            int open = source.indexOf(OPEN, cursor);
            if (open < 0) {
                current.add(new Literal(source.substring(cursor)));
                break;
            }
            if (open > cursor) {
                current.add(new Literal(source.substring(cursor, open)));
            }

            // 2. 拒绝不支持的语法，读出标记和名称，只接受闭合且名称合法的标签
            int tagStart = open + OPEN.length();
            char mark = tagStart < source.length() ? source.charAt(tagStart) : 0;
            if (FORBIDDEN_MARKS.indexOf(mark) >= 0) {
                throw BizException.i18n("message.template.syntax.forbidden", source.substring(open, tagStart + 1));
            }
            int close = source.indexOf(CLOSE, tagStart);
            if (close < 0) {
                throw BizException.i18n("message.template.syntax.unclosed");
            }
            String tag = source.substring(open, close + CLOSE.length());
            boolean marked = mark == SECTION || mark == INVERTED || mark == SECTION_END;
            String name = source.substring(marked ? tagStart + 1 : tagStart, close).strip();
            if (!NAME.matcher(name).matches()) {
                throw BizException.i18n("message.template.syntax.name-invalid", tag);
            }

            // 3. 开始标签入栈，结束标签必须与最内层的开始标签同名，出栈后整个区段挂到上一层
            switch (mark) {
                case SECTION, INVERTED -> {
                    if (opened.size() >= MAX_SECTION_DEPTH) {
                        throw BizException.i18n("message.template.section.too-deep", MAX_SECTION_DEPTH);
                    }
                    opened.push(new OpenSection(name, mark == INVERTED, new ArrayList<>()));
                }
                case SECTION_END -> {
                    if (opened.isEmpty()) {
                        throw BizException.i18n("message.template.section.unexpected-close", tag);
                    }
                    Section section = opened.pop().toSection();
                    if (!section.name().equals(name)) {
                        throw BizException.i18n("message.template.section.mismatched", tag, section.openTag());
                    }
                    (opened.isEmpty() ? root : opened.peek().children()).add(section);
                }
                default -> current.add(new Placeholder(name));
            }
            cursor = close + CLOSE.length();
        }

        // 4. 读完后仍有未结束的区段时，指出最内层的那一个
        if (!opened.isEmpty()) {
            Section section = opened.peek().toSection();
            throw BizException.i18n("message.template.section.unclosed", section.openTag(), section.closeTag());
        }
        return new MessageTemplateText(root);
    }

    /**
     * 模板片段
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public sealed interface Segment permits Literal, Placeholder, Section {
    }

    /**
     * 原样输出的文字
     *
     * @param text 文字
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public record Literal(String text) implements Segment {
    }

    /**
     * 变量占位符
     *
     * @param name 变量名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public record Placeholder(String name) implements Segment {

        /**
         * 写出占位符的标准形式
         *
         * @return {@link String} {@code {{name}}}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public String tag() {
            return OPEN + name + CLOSE;
        }
    }

    /**
     * 区段；变量为真时输出子片段，反向区段在变量为假时输出，真假规则由渲染器按变量类型判定
     *
     * @param name     变量名
     * @param inverted 是否为反向区段
     * @param children 子片段，按出现顺序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public record Section(String name, boolean inverted, List<Segment> children) implements Segment {

        /**
         * 子片段复制为不可变列表
         *
         * @param name     变量名
         * @param inverted 是否为反向区段
         * @param children 子片段
         */
        public Section {
            children = List.copyOf(children);
        }

        /**
         * 写出开始标签的标准形式
         *
         * @return {@link String} {@code {{#name}}} 或 {@code {{^name}}}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public String openTag() {
            return OPEN + (inverted ? INVERTED : SECTION) + name + CLOSE;
        }

        /**
         * 写出结束标签的标准形式
         *
         * @return {@link String} {@code {{/name}}}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public String closeTag() {
            return OPEN + SECTION_END + name + CLOSE;
        }
    }

    /**
     * 解析中尚未结束的区段，子片段边读边追加
     *
     * @param name     变量名
     * @param inverted 是否为反向区段
     * @param children 已读到的子片段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private record OpenSection(String name, boolean inverted, List<Segment> children) {

        /**
         * 转为区段
         *
         * @return {@link Section} 区段
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        Section toSection() {
            return new Section(name, inverted, children);
        }
    }
}
