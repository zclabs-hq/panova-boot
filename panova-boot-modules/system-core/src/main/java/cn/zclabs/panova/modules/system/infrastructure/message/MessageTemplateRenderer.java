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
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.xss.XssUtils;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.dto.MessageTableDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.domain.model.MessageEmailBrand;
import cn.zclabs.panova.modules.system.domain.model.MessageRenderContext;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateText;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 按接收人渲染模板，HTML 输出转义变量和表格单元格，纯文本不转义
 * 变量值不再次解析，预览与发送共用流程
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Component
@RequiredArgsConstructor
public class MessageTemplateRenderer {

    /**
     * 接收人名称
     */
    public static final String RECEIVER_NAME = "receiverName";

    /**
     * 公司名称，邮件页眉也使用这个值
     */
    public static final String COMPANY_NAME = "companyName";

    /**
     * 系统名称
     */
    public static final String SYSTEM_NAME = "systemName";

    /**
     * 发送时间，按 DATETIME 规则格式化
     */
    public static final String SENT_AT = "sentAt";

    /**
     * 跳转链接，只能作为普通文字显示
     */
    public static final String ACTION_URL = "actionUrl";

    /**
     * 邮件页眉 Logo 作为内嵌图片发送时的内容 ID
     */
    public static final String EMAIL_LOGO_CID = "logo";

    /**
     * 邮件按钮只接受 http 和 https 链接
     */
    private static final Pattern HTTP_URL = Pattern.compile("^https?://[^\\s\"'<>]+$", Pattern.CASE_INSENSITIVE);

    /**
     * 表格单元格样式
     */
    private static final String CELL_STYLE = "border:1px solid #e5e7eb;padding:6px 10px;text-align:left;";

    /**
     * 表头额外样式
     */
    private static final String HEADER_STYLE = "background:#f9fafb;font-weight:600;";

    /**
     * 纯文本表格的列分隔符
     */
    private static final String TEXT_CELL_SEPARATOR = " | ";

    private final MessageSource messageSource;
    private final MessageVariableFormatter messageVariableFormatter;

    /**
     * 渲染纯文本
     *
     * @param source  模板文本
     * @param context 取值和格式
     * @return {@link String} 渲染结果
     * @throws BizException 缺少变量、变量未声明或取值不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public String renderText(String source, MessageRenderContext context) {
        return render(source, context, false);
    }

    /**
     * 渲染已清洗的 HTML 正文
     *
     * @param source  清洗后的模板正文
     * @param context 取值和格式
     * @return {@link String} 渲染结果
     * @throws BizException 缺少变量、变量未声明或取值不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public String renderHtml(String source, MessageRenderContext context) {
        return render(source, context, true);
    }

    /**
     * 生成兼容邮件客户端的表格布局，仅 http(s) 地址生成查看按钮
     * 自定义页脚显示在固定自动发送说明下方
     *
     * @param bodyHtml  已渲染的正文
     * @param brand     页眉和页脚；页眉 Logo 引用随邮件发送的内嵌图片
     * @param actionUrl 跳转链接，可为空
     * @param locale    接收人语言
     * @return {@link String} 完整的邮件 HTML
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public String layoutEmail(String bodyHtml, MessageEmailBrand brand, String actionUrl, Locale locale) {
        // 1. 建立邮件外层表格，兼容不同邮件客户端
        StringBuilder html = new StringBuilder(bodyHtml.length() + 1024);
        html.append("<!DOCTYPE html><html lang=\"").append(escapeHtml(locale.toLanguageTag())).append("\"><head>")
            .append("<meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
            .append("</head><body style=\"margin:0;padding:0;background:#f4f5f7;\">")
            .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" ")
            .append("style=\"background:#f4f5f7;padding:24px 0;\"><tr><td align=\"center\">")
            .append("<table role=\"presentation\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" ")
            .append("style=\"max-width:600px;width:100%;background:#ffffff;border-radius:8px;")
            .append("font-family:-apple-system,'Segoe UI',Roboto,'PingFang SC','Microsoft YaHei',sans-serif;")
            .append("color:#1f2937;font-size:14px;line-height:1.6;\">");

        // 2. 有公司名称或 Logo 时添加页眉，文字转义后再写入 HTML
        if (brand.hasHeader()) {
            html.append("<tr><td style=\"padding:20px 32px;border-bottom:1px solid #e5e7eb;font-size:16px;")
                .append("font-weight:600;\">");
            if (brand.logo()) {
                html.append("<img src=\"cid:").append(EMAIL_LOGO_CID).append("\" alt=\"\" height=\"32\" ")
                    .append("style=\"height:32px;max-width:200px;vertical-align:middle;border:0;");
                html.append(StringUtils.isNotBlank(brand.companyName()) ? "margin-right:12px;\">" : "\">");
            }
            html.append(escapeHtml(brand.companyName())).append("</td></tr>");
        }

        // 3. 放入已渲染的正文，仅为有效 HTTP 链接添加查看按钮
        html.append("<tr><td style=\"padding:24px 32px;\">").append(bodyHtml).append("</td></tr>");
        if (actionUrl != null && HTTP_URL.matcher(actionUrl).matches()) {
            html.append("<tr><td style=\"padding:0 32px 32px;\"><a href=\"").append(escapeHtml(actionUrl))
                .append("\" target=\"_blank\" rel=\"noopener noreferrer\" style=\"display:inline-block;")
                .append("padding:10px 20px;background:#2563eb;color:#ffffff;text-decoration:none;border-radius:6px;\">")
                .append(escapeHtml(messageSource.getMessage("message.email.action", null, locale)))
                .append("</a></td></tr>");
        }

        // 4. 页脚先放固定的自动发送说明，再放配置的页脚文字，最后闭合布局
        html.append("<tr><td style=\"padding:16px 32px;border-top:1px solid #e5e7eb;color:#6b7280;font-size:12px;\">")
            .append("<div>").append(escapeHtml(messageSource.getMessage("message.email.auto-sent", null, locale)))
            .append("</div>");
        if (StringUtils.isNotBlank(brand.footer())) {
            html.append("<div style=\"margin-top:8px;white-space:pre-line;\">").append(escapeHtml(brand.footer()))
                .append("</div>");
        }
        html.append("</td></tr>");
        return html.append("</table></td></tr></table></body></html>").toString();
    }

    /**
     * HTML 转义，null 输出空字符串，便于直接拼接到布局中
     *
     * @param text 文本
     * @return {@link String} 转义后的文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static String escapeHtml(String text) {
        return text == null ? Chars.EMPTY : XssUtils.escape(text);
    }

    /**
     * 解析后逐段渲染
     *
     * @param source  模板文本
     * @param context 取值和格式
     * @param html    是否输出 HTML
     * @return {@link String} 渲染结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private String render(String source, MessageRenderContext context, boolean html) {
        StringBuilder result = new StringBuilder();
        renderSegments(MessageTemplateText.parse(source).segments(), context, html, result);
        return result.toString();
    }

    /**
     * 逐段输出：文字原样输出，变量按类型格式化，区段按变量真假决定是否输出子片段
     *
     * @param segments 片段
     * @param context  取值和格式
     * @param html     是否输出 HTML
     * @param result   输出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void renderSegments(List<MessageTemplateText.Segment> segments, MessageRenderContext context, boolean html,
                                StringBuilder result) {
        for (MessageTemplateText.Segment segment : segments) {
            switch (segment) {
                case MessageTemplateText.Literal(String text) -> result.append(text);
                case MessageTemplateText.Placeholder(String name) -> result.append(renderVariable(name, context, html));
                case MessageTemplateText.Section(
                    String name, boolean inverted, List<MessageTemplateText.Segment> children
                ) -> {
                    boolean present = messageVariableFormatter.present(findVariable(context.definition(), name),
                        context.values().get(name));
                    if (present != inverted) {
                        renderSegments(children, context, html, result);
                    }
                }
            }
        }
    }

    /**
     * 渲染一个变量：内置变量没有取值时输出空字符串，场景变量没有取值时拒绝
     *
     * @param name    变量名
     * @param context 取值和格式
     * @param html    是否输出 HTML
     * @return {@link String} 变量输出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private String renderVariable(String name, MessageRenderContext context, boolean html) {
        MessageSceneDefinition.Variable variable = findVariable(context.definition(), name);
        Object value = context.values().get(name);
        if (value == null) {
            if (MessageSceneRegistry.BUILT_IN_VARIABLES.contains(name)) {
                return Chars.EMPTY;
            }
            throw BizException.i18n("message.variable.missing", name);
        }
        if (variable.type() == MessageVariableType.TABLE) {
            MessageTableDTO table = messageVariableFormatter.toTable(variable, value);
            return html ? tableHtml(table, context) : tableText(table, context);
        }
        String text = messageVariableFormatter.format(variable, value, context.locale(), context.zone());
        return html ? escapeHtml(text) : text;
    }

    /**
     * 查找变量声明；内置变量按固定类型处理
     *
     * @param definition 场景定义
     * @param name       变量名
     * @return {@link MessageSceneDefinition.Variable} 变量声明
     * @throws BizException 变量既不是场景声明的变量也不是内置变量时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public static MessageSceneDefinition.Variable findVariable(MessageSceneDefinition definition, String name) {
        if (MessageSceneRegistry.BUILT_IN_VARIABLES.contains(name)) {
            MessageVariableType type = SENT_AT.equals(name) ? MessageVariableType.DATETIME : MessageVariableType.STRING;
            return MessageSceneDefinition.Variable.builder()
                .name(name)
                .type(type)
                .build();
        }
        return definition.variables().stream().filter(variable -> variable.name().equals(name)).findFirst()
            .orElseThrow(() -> BizException.i18n("message.template.variable.undeclared", name));
    }

    /**
     * 生成固定样式的 HTML 表格，表头和单元格都转义
     *
     * @param table   表格
     * @param context 取值和格式
     * @return {@link String} 表格 HTML
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private String tableHtml(MessageTableDTO table, MessageRenderContext context) {
        StringBuilder html = new StringBuilder("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" ")
            .append("style=\"border-collapse:collapse;width:100%;margin:8px 0;font-size:14px;\"><thead><tr>");
        for (String header : table.headers()) {
            html.append("<th style=\"").append(CELL_STYLE).append(HEADER_STYLE).append("\">")
                .append(escapeHtml(messageVariableFormatter.formatHeader(header, context.locale()))).append("</th>");
        }
        html.append("</tr></thead><tbody>");
        for (List<Object> row : table.rows()) {
            html.append("<tr>");
            for (Object cell : row) {
                html.append("<td style=\"").append(CELL_STYLE).append("\">")
                    .append(escapeHtml(messageVariableFormatter.formatCell(cell, context.locale(), context.zone())))
                    .append("</td>");
            }
            html.append("</tr>");
        }
        return html.append("</tbody></table>").toString();
    }

    /**
     * 纯文本表格：第一行为表头，之后每行一条数据，列之间用竖线分隔
     *
     * @param table   表格
     * @param context 取值和格式
     * @return {@link String} 多行文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private String tableText(MessageTableDTO table, MessageRenderContext context) {
        StringBuilder text = new StringBuilder(table.headers().stream()
            .map(header -> messageVariableFormatter.formatHeader(header, context.locale()))
            .collect(Collectors.joining(TEXT_CELL_SEPARATOR)));
        for (List<Object> row : table.rows()) {
            text.append('\n').append(row.stream()
                .map(cell -> messageVariableFormatter.formatCell(cell, context.locale(), context.zone()))
                .collect(Collectors.joining(TEXT_CELL_SEPARATOR)));
        }
        return text.toString();
    }
}
