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

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.dto.MessageMoneyDTO;
import cn.zclabs.panova.modules.system.api.message.dto.MessageTableDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.model.MessageEmailBrand;
import cn.zclabs.panova.modules.system.domain.model.MessageRenderContext;
import cn.zclabs.panova.modules.system.domain.policy.MessageContentPolicy;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageSceneChannel;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateContent;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateText;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAuthMessageSceneProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.StaticMessageSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 模板语法、变量格式化、转义、表格、脱敏、HTML 清洗和内容规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
class MessageTemplateRenderingTest {

    /** 上海时区 */
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    /** 纽约时区 */
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    /** 测试场景：覆盖全部变量类型 */
    private static final MessageSceneDefinition SCENE = MessageSceneDefinition.builder("test.order.shipped")
        .nameKey("test.order").category(MessageCategory.BUSINESS)
        .variable("orderNo", MessageVariableType.STRING, 16, "SO1")
        .variable("quantity", MessageVariableType.NUMBER, "1280")
        .variable("amount", MessageVariableType.MONEY, "12800.00")
        .variable("shipDate", MessageVariableType.DATE, "2026-10-11")
        .variable("shippedAt", MessageVariableType.DATETIME, "2026-10-11T06:30:00Z")
        .variable("urgent", MessageVariableType.BOOLEAN, "true")
        .enumVariable("status", "test.status", "SHIPPED")
        .variable("items", MessageVariableType.TABLE, "商品|数量\n螺丝|10")
        .variable("code", MessageVariableType.STRING, 6, "123456")
        .defaultChannels(MessageChannel.IN_APP)
        .build();

    /** i18n 资源，登记布尔、枚举和邮件按钮的中英文文案 */
    private final StaticMessageSource messageSource = new StaticMessageSource();

    /** 模板渲染器 */
    private MessageTemplateRenderer renderer;

    /** 邮件 HTML 清理器 */
    private MessageHtmlSanitizer sanitizer;

    /** 模板保存规则校验 */
    private MessageTemplateGuard guard;

    @BeforeEach
    void setUp() {
        messageSource.setUseCodeAsDefaultMessage(true);
        messageSource.addMessage("message.variable.boolean.true", Locale.SIMPLIFIED_CHINESE, "是");
        messageSource.addMessage("message.variable.boolean.true", Locale.US, "Yes");
        messageSource.addMessage("test.status.SHIPPED", Locale.SIMPLIFIED_CHINESE, "已发货");
        messageSource.addMessage("test.status.SHIPPED", Locale.US, "Shipped");
        messageSource.addMessage("message.email.action", Locale.SIMPLIFIED_CHINESE, "查看详情");
        messageSource.addMessage("message.email.auto-sent", Locale.SIMPLIFIED_CHINESE, "此邮件由系统自动发送，请勿直接回复。");
        messageSource.addMessage("message.email.auto-sent", Locale.US, "This email was sent automatically. Please do not reply.");
        new I18nUtils(messageSource);
        guard = new MessageTemplateGuard(messageSource);
        sanitizer = new MessageHtmlSanitizer(guard);
        renderer = new MessageTemplateRenderer(messageSource, new MessageVariableFormatter(messageSource));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{{>partial}}", "{{&raw}}", "{{!comment}}", "{{{raw}}}", "{{=<% %>=}}"})
    void partialsUnescapedOutputDelimitersAndCommentsAreRejected(String source) {
        BizException ex = assertThrows(BizException.class, () -> MessageTemplateText.parse(source));

        assertEquals("message.template.syntax.forbidden", ex.getMessageKey());
    }

    @Test
    void sectionsParseIntoNestedSegments() {
        List<MessageTemplateText.Segment> segments = MessageTemplateText.parse(
            "单号{{orderNo}}{{# urgent }}加急{{^code}}无码{{/code}}{{/urgent}}").segments();

        assertEquals(3, segments.size());
        MessageTemplateText.Section urgent = (MessageTemplateText.Section) segments.get(2);
        assertEquals("urgent", urgent.name());
        assertFalse(urgent.inverted());
        assertEquals("{{#urgent}}", urgent.openTag());
        MessageTemplateText.Section code = (MessageTemplateText.Section) urgent.children().get(1);
        assertTrue(code.inverted());
        assertEquals(List.of(new MessageTemplateText.Literal("无码")), code.children());
        assertEquals(1, MessageTemplateText.parse("{{#a}}{{#b}}{{#c}}x{{/c}}{{/b}}{{/a}}").segments().size());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "{{/orderNo}}|message.template.section.unexpected-close",
        "{{#orderNo}}单号|message.template.section.unclosed",
        "{{#orderNo}}{{^code}}{{/orderNo}}{{/code}}|message.template.section.mismatched",
        "{{#a}}{{#b}}{{#c}}{{#d}}x{{/d}}{{/c}}{{/b}}{{/a}}|message.template.section.too-deep",
        "{{#order no}}x{{/order no}}|message.template.syntax.name-invalid",
        "{{#}}x{{/}}|message.template.syntax.name-invalid"})
    void unpairedOrTooDeepSectionsAreRejected(String source, String key) {
        assertEquals(key, assertThrows(BizException.class, () -> MessageTemplateText.parse(source)).getMessageKey());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "{{#customerName}}x{{/customerName}}|message.template.variable.undeclared",
        "{{#urgent}}客户 {{customerName}}{{/urgent}}|message.template.variable.undeclared",
        "{{^orderNo}}单号 {{orderNo}}{{/orderNo}}|message.template.section.inverted-reference",
        "{{^orderNo}}{{#urgent}}{{#orderNo}}x{{/orderNo}}{{/urgent}}{{/orderNo}}|message.template.section.inverted-reference",
        "{{#items}}{{items}}{{/items}}|message.template.table.not-allowed"})
    void sectionNamesAndReferencesAreCheckedOnSave(String title, String key) {
        SysMessageTemplate template = template(MessageChannel.IN_APP, MessageTemplateContent.of(title, "正文"));

        BizException ex = assertThrows(BizException.class, () -> guard.checkTemplate(SCENE, template));

        assertEquals(key, ((BizException) ex.getCause()).getMessageKey());
    }

    @Test
    void tableCanBeASectionConditionOutsideTheBody() {
        SysMessageTemplate template = template(MessageChannel.IN_APP,
            MessageTemplateContent.of("{{#items}}有明细{{/items}}{{^items}}无明细{{/items}}", "正文"));

        guard.checkTemplate(SCENE, template);
    }

    @Test
    void sectionsFollowTruthRules() {
        Map<String, Object> values = new HashMap<>();
        values.put("orderNo", "  ");
        values.put("code", null);
        values.put("urgent", "false");
        values.put("quantity", 0);
        values.put("items", "商品|数量");
        values.put("status", "SHIPPED");
        String source = "{{#orderNo}}A{{/orderNo}}{{^orderNo}}a{{/orderNo}}|{{#code}}B{{/code}}{{^code}}b{{/code}}|"
            + "{{#urgent}}C{{/urgent}}{{^urgent}}c{{/urgent}}|{{#quantity}}D{{/quantity}}{{^quantity}}d{{/quantity}}|"
            + "{{#items}}E{{/items}}{{^items}}e{{/items}}|{{#status}}F{{/status}}{{^status}}f{{/status}}|"
            + "{{#actionUrl}}G{{/actionUrl}}{{^actionUrl}}g{{/actionUrl}}";

        assertEquals("a|b|c|D|e|F|g", renderer.renderText(source, context(values, Locale.SIMPLIFIED_CHINESE, SHANGHAI)));

        values.put("orderNo", "SO1");
        values.put("code", "123456");
        values.put("urgent", true);
        values.put("items", "商品|数量\n螺丝|10");
        assertEquals("单号 SO1 加急 码 123456", renderer.renderText(
            "{{#orderNo}}单号 {{orderNo}}{{/orderNo}}{{#urgent}} 加急{{#code}} 码 {{code}}{{/code}}{{/urgent}}",
            context(values, Locale.SIMPLIFIED_CHINESE, SHANGHAI)));
        assertEquals("ACE", renderer.renderText("{{#orderNo}}A{{/orderNo}}{{#urgent}}C{{/urgent}}{{#items}}E{{/items}}",
            context(values, Locale.SIMPLIFIED_CHINESE, SHANGHAI)));
    }

    @Test
    void unrecognizedBooleanInSectionIsRejected() {
        MessageRenderContext context = context(Map.of("urgent", "maybe"), Locale.SIMPLIFIED_CHINESE, SHANGHAI);

        assertEquals("message.variable.invalid", assertThrows(BizException.class,
            () -> renderer.renderText("{{#urgent}}加急{{/urgent}}", context)).getMessageKey());
    }

    @Test
    void valuesInsideSectionsAreStillEscaped() {
        MessageRenderContext context = context(Map.of("orderNo", "<b>{{code}}</b>", "code", "1"),
            Locale.SIMPLIFIED_CHINESE, SHANGHAI);

        assertEquals("<p>单号 &lt;b&gt;{{code}}&lt;/b&gt;</p>",
            renderer.renderHtml("<p>{{#orderNo}}单号 {{orderNo}}{{/orderNo}}</p>", context));
        assertEquals("单号 <b>{{code}}</b>", renderer.renderText("{{#orderNo}}单号 {{orderNo}}{{/orderNo}}", context));
    }

    @Test
    void sectionTagsBetweenTableRowsOrListItemsAreRejected() {
        assertEquals("message.template.section.position", assertThrows(BizException.class,
            () -> sanitizer.sanitizeTemplate(
                "<table><tr><td>单号</td></tr>{{#urgent}}<tr><td>加急</td></tr>{{/urgent}}</table>", Set.of()))
            .getMessageKey());
        assertEquals("message.template.section.position", assertThrows(BizException.class,
            () -> sanitizer.sanitizeTemplate("<ul>{{#urgent}}<li>加急</li>{{/urgent}}</ul>", Set.of()))
            .getMessageKey());
    }

    @Test
    void sectionTagsMustStayAtTheSameLevel() {
        assertEquals("message.template.section.unbalanced", assertThrows(BizException.class,
            () -> sanitizer.sanitizeTemplate("<div><p>{{#urgent}}加急</p></div><p>{{/urgent}}</p>", Set.of()))
            .getMessageKey());
        assertEquals("message.template.section.unbalanced", assertThrows(BizException.class,
            () -> sanitizer.sanitizeTemplate("<p>{{#urgent}}</p><p>加急{{/urgent}}</p>", Set.of())).getMessageKey());
        assertEquals("message.template.html.variable-in-tag", assertThrows(BizException.class,
            () -> sanitizer.sanitizeTemplate("<a href=\"https://example.com/{{#urgent}}x{{/urgent}}\">查看</a>",
                Set.of())).getMessageKey());
    }

    @Test
    void sanitizerKeepsSectionsInsideBlocksAndUnwrapsStandaloneTags() {
        assertEquals("<p>单号 {{orderNo}}{{#urgent}} <strong>加急</strong>{{/urgent}}</p>",
            sanitizer.sanitizeTemplate("<p>单号 {{orderNo}}{{# urgent }} <strong>加急</strong>{{/urgent}}</p>",
                Set.of()));
        assertEquals("<table><tbody><tr><td>{{#urgent}}加急{{/urgent}}{{^urgent}}普通{{/urgent}}</td></tr></tbody></table>",
            sanitizer.sanitizeTemplate("<table><tr><td>{{#urgent}}加急{{/urgent}}{{^urgent}}普通{{/urgent}}</td></tr></table>",
                Set.of()));
        assertEquals("<p>a{{#urgent}}b</p><p>c{{/urgent}}d</p>",
            sanitizer.sanitizeTemplate("<p>a{{#urgent}}b</p><p>c{{/urgent}}d</p>", Set.of()));
        assertEquals("{{#items}}<p>明细</p><div>{{items}}</div>{{/items}}",
            sanitizer.sanitizeTemplate("<p>{{#items}}</p><p>明细</p><p>{{items}}</p><p style=\"color:red\">{{/items}}</p>",
                Set.of("items")));
    }

    @Test
    void sanitizedSectionsRenderWithoutBreakingHtml() {
        String body = sanitizer.sanitizeTemplate("<p>{{^urgent}}</p><p>普通</p><p>{{/urgent}}</p><p>结束</p>", Set.of());
        Map<String, Object> values = new HashMap<>();
        values.put("urgent", true);

        assertEquals("<p>结束</p>", renderer.renderHtml(body, context(values, Locale.SIMPLIFIED_CHINESE, SHANGHAI)));
        values.put("urgent", false);
        assertEquals("<p>普通</p><p>结束</p>",
            renderer.renderHtml(body, context(values, Locale.SIMPLIFIED_CHINESE, SHANGHAI)));
    }

    @Test
    void unclosedPlaceholderAndBadNameAreRejected() {
        assertEquals("message.template.syntax.unclosed",
            assertThrows(BizException.class, () -> MessageTemplateText.parse("订单 {{orderNo")).getMessageKey());
        assertEquals("message.template.syntax.name-invalid",
            assertThrows(BizException.class, () -> MessageTemplateText.parse("{{order no}}")).getMessageKey());
    }

    @Test
    void undeclaredVariableIsRejectedOnSave() {
        SysMessageTemplate template = template(MessageChannel.IN_APP,
            MessageTemplateContent.of("订单 {{orderNo}}", "客户 {{customerName}}"));

        BizException ex = assertThrows(BizException.class, () -> guard.checkTemplate(SCENE, template));

        assertEquals("message.template.field.error", ex.getMessageKey());
        assertEquals("message.template.variable.undeclared", ((BizException) ex.getCause()).getMessageKey());
    }

    @Test
    void missingValueIsRejectedButMissingBuiltInRendersEmpty() {
        MessageRenderContext context = context(Map.of(), Locale.SIMPLIFIED_CHINESE, SHANGHAI);

        assertEquals("message.variable.missing",
            assertThrows(BizException.class, () -> renderer.renderText("{{orderNo}}", context)).getMessageKey());
        assertEquals("链接：", renderer.renderText("链接：{{actionUrl}}", context));
    }

    @Test
    void htmlEscapesValuesWhilePlainTextKeepsThem() {
        MessageRenderContext context = context(Map.of("orderNo", "<b>&\"'"), Locale.SIMPLIFIED_CHINESE, SHANGHAI);

        assertEquals("<p>&lt;b&gt;&amp;&quot;&#39;</p>", renderer.renderHtml("<p>{{orderNo}}</p>", context));
        assertEquals("单号 <b>&\"'", renderer.renderText("单号 {{orderNo}}", context));
    }

    @Test
    void placeholdersInsideValuesAreNotParsedAgain() {
        MessageRenderContext context = context(Map.of("orderNo", "{{code}}", "code", "123456"),
            Locale.SIMPLIFIED_CHINESE, SHANGHAI);

        assertEquals("{{code}}", renderer.renderText("{{orderNo}}", context));
    }

    @Test
    void unusualLoginAlertPreserves256CharacterRegion() {
        String region = "长".repeat(256);
        MessageRenderContext context = new MessageRenderContext(SysAuthMessageSceneProvider.LOGIN_UNUSUAL,
            Map.of("clientRegion", region), Locale.SIMPLIFIED_CHINESE, SHANGHAI);

        assertEquals(region, renderer.renderText("{{clientRegion}}", context));
    }

    @Test
    void stringLongerThanDeclaredIsRejected() {
        MessageRenderContext context = context(Map.of("orderNo", "SO-0123456789-ABCDEF"), Locale.SIMPLIFIED_CHINESE,
            SHANGHAI);

        assertEquals("message.variable.too-long",
            assertThrows(BizException.class, () -> renderer.renderText("{{orderNo}}", context)).getMessageKey());
    }

    @Test
    void valuesAreFormattedByReceiverLocaleAndTimeZone() {
        Map<String, Object> values = new HashMap<>();
        values.put("quantity", 1280);
        values.put("amount", MessageMoneyDTO.of(new BigDecimal("12800"), "CNY"));
        values.put("shipDate", LocalDate.of(2026, 10, 11));
        values.put("shippedAt", Instant.parse("2026-10-11T06:30:00Z"));
        values.put("urgent", true);
        values.put("status", "SHIPPED");
        String source = "{{quantity}}|{{amount}}|{{shipDate}}|{{shippedAt}}|{{urgent}}|{{status}}";

        assertEquals("1,280|¥12,800.00|2026-10-11|2026-10-11 14:30|是|已发货",
            renderer.renderText(source, context(values, Locale.SIMPLIFIED_CHINESE, SHANGHAI)));
        assertEquals("1,280|CN¥12,800.00|Oct 11, 2026|Oct 11, 2026, 2:30 AM|Yes|Shipped",
            renderer.renderText(source, context(values, Locale.US, NEW_YORK)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void valuesReadBackFromStoredJsonRenderTheSame() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("amount", MessageMoneyDTO.of(new BigDecimal("12800"), "CNY"));
        values.put("shipDate", LocalDate.of(2026, 10, 11));
        values.put("shippedAt", Instant.parse("2026-10-11T06:30:00Z"));
        values.put("items", MessageTableDTO.of(List.of("商品", "数量"), List.of(List.of("螺丝", 10))));
        String source = "{{amount}}|{{shipDate}}|{{shippedAt}}\n{{items}}";
        Map<String, Object> stored = JsonUtils.fromJson(JsonUtils.toJson(values), LinkedHashMap.class);

        assertEquals(renderer.renderText(source, context(values, Locale.SIMPLIFIED_CHINESE, SHANGHAI)),
            renderer.renderText(source, context(stored, Locale.SIMPLIFIED_CHINESE, SHANGHAI)));
    }

    @Test
    void manualContentSummaryKeepsTextOnly() {
        String html = sanitizer.sanitize("<p>维护&amp;升级</p><ul><li>时间：今晚</li></ul><p>请 <b>提前</b>保存<br>谢谢</p>");

        assertEquals("维护&升级 时间：今晚 请 提前保存 谢谢", MessageHtmlSanitizer.toPlainText(html));
    }


    @Test
    void tableRendersEscapedCellsInHtmlAndLinesInText() {
        List<List<Object>> rows = new ArrayList<>();
        rows.add(List.of("<script>", 10));
        rows.add(new ArrayList<>(java.util.Arrays.asList("螺母", null)));
        MessageTableDTO table = MessageTableDTO.of(List.of("商品", "数量"), rows);
        MessageRenderContext context = context(Map.of("items", table), Locale.SIMPLIFIED_CHINESE, SHANGHAI);

        String html = renderer.renderHtml("<div>{{items}}</div>", context);
        assertTrue(html.startsWith("<div><table"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertFalse(html.contains("<script>"));
        assertEquals("商品 | 数量\n<script> | 10\n螺母 | ", renderer.renderText("{{items}}", context));
    }

    @Test
    void tableCannotBeUsedInTitlesAndMustStandAloneInEmailBody() {
        SysMessageTemplate titled = template(MessageChannel.IN_APP, MessageTemplateContent.of("{{items}}", "正文"));
        assertEquals("message.template.table.not-allowed",
            ((BizException) assertThrows(BizException.class, () -> guard.checkTemplate(SCENE, titled)).getCause())
                .getMessageKey());

        assertEquals("message.template.table.position", assertThrows(BizException.class,
            () -> sanitizer.sanitizeTemplate("<p>明细：{{items}}</p>", Set.of("items"))).getMessageKey());
        assertEquals("<p>您好</p><div>{{items}}</div>",
            sanitizer.sanitizeTemplate("<p>您好</p><p style=\"text-align:center\">{{items}}</p>", Set.of("items")));
    }

    @Test
    void sanitizerKeepsPlaceholdersAndRemovesScripts() {
        String cleaned = sanitizer.sanitizeTemplate(
            "<p onclick=\"x()\">{{receiverName}}，您好</p><script>alert(1)</script><a href=\"https://example.com\">链接</a>",
            Set.of());

        assertTrue(cleaned.startsWith("<p>{{receiverName}}"), cleaned);
        assertTrue(cleaned.contains("您好</p>"), cleaned);
        assertFalse(cleaned.contains("script"));
        assertFalse(cleaned.contains("onclick"));
        assertTrue(cleaned.contains("href=\"https://example.com\""));
    }

    @Test
    void placeholdersInAttributesOrRemovedContentAreRejected() {
        assertEquals("message.template.html.variable-in-tag", assertThrows(BizException.class,
            () -> sanitizer.sanitizeTemplate("<a href=\"https://example.com/{{orderNo}}\">查看</a>", Set.of()))
            .getMessageKey());
        assertEquals("message.template.html.variable-removed", assertThrows(BizException.class,
            () -> sanitizer.sanitizeTemplate("<script>{{orderNo}}</script>", Set.of())).getMessageKey());
    }

    @Test
    void emailLayoutAddsButtonOnlyForHttpLinks() {
        String withButton = renderer.layoutEmail("<p>正文</p>", MessageEmailBrand.of("某某科技 & 公司"), "https://example.com/a?b=1&c=2",
            Locale.SIMPLIFIED_CHINESE);
        String withoutButton = renderer.layoutEmail("<p>正文</p>", MessageEmailBrand.of(null), "javascript:alert(1)",
            Locale.SIMPLIFIED_CHINESE);

        assertTrue(withButton.contains("某某科技 &amp; 公司"));
        assertTrue(withButton.contains("href=\"https://example.com/a?b=1&amp;c=2\""));
        assertTrue(withButton.contains("查看详情"));
        assertFalse(withoutButton.contains("javascript"));
    }

    @Test
    void emailFooterAlwaysShowsAutoSentNoticeBeforeConfiguredFooter() {
        String plain = renderer.layoutEmail("<p>正文</p>", MessageEmailBrand.of(null), null, Locale.US);
        String withFooter = renderer.layoutEmail("<p>正文</p>", new MessageEmailBrand(null, false, "客服电话 400-000-0000 <b>"),
            null, Locale.SIMPLIFIED_CHINESE);

        assertTrue(plain.contains("This email was sent automatically. Please do not reply."));
        int notice = withFooter.indexOf("此邮件由系统自动发送，请勿直接回复。");
        int footer = withFooter.indexOf("客服电话 400-000-0000 &lt;b&gt;");
        assertTrue(notice > 0 && footer > notice);
        assertEquals(1, withFooter.split("border-top:", -1).length - 1);
    }

    @Test
    void everySelectedLocaleMustHaveContentForEachEnabledChannel() {
        SysMessageTemplate template = template(MessageChannel.IN_APP, MessageTemplateContent.of("标题", "正文"));
        template.setLocales(List.of("zh-CN", "en-US"));

        BizException ex = assertThrows(BizException.class, () -> guard.checkCoverage(template,
            List.of(new MessageSceneChannel(MessageChannel.IN_APP, null))));
        BizException missingChannel = assertThrows(BizException.class, () -> guard.checkCoverage(template,
            List.of(new MessageSceneChannel(MessageChannel.EMAIL, null))));

        assertEquals("message.template.content.missing", ex.getMessageKey());
        assertEquals("message.template.channel.missing", missingChannel.getMessageKey());
    }

    @Test
    void emailSubjectCannotContainLineBreaks() {
        SysMessageTemplate template = template(MessageChannel.EMAIL,
            MessageTemplateContent.of("订单\n{{orderNo}}", "<p>正文</p>"));

        BizException ex = assertThrows(BizException.class, () -> guard.checkTemplate(SCENE, template));

        assertEquals("message.template.subject.line-break", ((BizException) ex.getCause()).getMessageKey());
    }

    @Test
    void smsSegmentsAndTruncationFollowTheChannelRules() {
        assertEquals(0, MessageContentPolicy.smsSegments(0));
        assertEquals(1, MessageContentPolicy.smsSegments(70));
        assertEquals(2, MessageContentPolicy.smsSegments(71));
        assertEquals(2, MessageContentPolicy.smsSegments(134));
        assertEquals(3, MessageContentPolicy.smsSegments(135));
        assertEquals("一二…", MessageContentPolicy.truncate("一二三四", 3));
        assertEquals("一二三", MessageContentPolicy.truncate("一二三", 3));
    }

    private static MessageRenderContext context(Map<String, Object> values, Locale locale, ZoneId zone) {
        return new MessageRenderContext(SCENE, new LinkedHashMap<>(values), locale, zone);
    }

    private static SysMessageTemplate template(MessageChannel channel, MessageTemplateContent content) {
        SysMessageTemplate template = new SysMessageTemplate();
        template.setLocales(List.of("zh-CN"));
        template.setDefaultLocale("zh-CN");
        Map<MessageChannel, Map<String, MessageTemplateContent>> contents = new EnumMap<>(MessageChannel.class);
        contents.put(channel, new LinkedHashMap<>(Map.of("zh-CN", content)));
        template.setContents(contents);
        return template;
    }
}
