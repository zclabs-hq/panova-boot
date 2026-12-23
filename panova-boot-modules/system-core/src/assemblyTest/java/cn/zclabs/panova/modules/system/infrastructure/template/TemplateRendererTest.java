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

package cn.zclabs.panova.modules.system.infrastructure.template;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.exports.dto.TemplatePageDTO;
import cn.zclabs.panova.modules.system.application.dto.template.TemplateSnapshotDTO;
import org.apache.fesod.sheet.FesodSheet;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.io.ClassPathResource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 用销售订单测试模板验证导出格式与记录顺序
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-13
 */
class TemplateRendererTest {
    /** 原件生成不调用转换服务 */
    private final TemplateRenderer renderer = new TemplateRenderer(mock(GotenbergClient.class));

    @Test
    void shouldNameFilesAfterTheTemplateAndFallBackToTheCode() {
        assertThat(TemplateRenderer.downloadName("装箱单", "SO/01", 7L, FileFormat.DOCX)).isEqualTo("装箱单-SO_01.docx");
        assertThat(TemplateRenderer.downloadName(null, null, 7L, FileFormat.XLSX)).isEqualTo("7.xlsx");
        assertThat(TemplateRenderer.fileName("SO-01", 7L, FileFormat.HTML)).isEqualTo("SO-01.html");
        assertThat(TemplateRenderer.productName("订单 列表", "order-list", "xlsx")).isEqualTo("订单_列表.xlsx");
        assertThat(TemplateRenderer.productName(" ", "packing-list", "zip")).isEqualTo("packing-list.zip");
    }

    @Test
    void shouldPreserveWorkbookSheetsAndWriteNumericAmounts() throws Exception {
        var bytes = render(FileFormat.XLSX, false);
        assertThat(part(bytes, "xl/workbook.xml")).contains("汇总", "装箱明细", "hidden");
        assertThat(part(bytes, "xl/worksheets/sheet1.xml")).contains("1280.5");
    }

    @Test
    void shouldRejectUnknownFieldInWorkbookRows() {
        var source = workbookWithField("records.order.unknown");
        var data = Map.<String, Object>of("records", List.of(Map.of("order", Map.of("billNo", "SO-12"))));

        assertThatThrownBy(() -> renderer.render(FileFormat.XLSX, source, data))
            .isInstanceOfSatisfying(BizException.class, error ->
                assertThat(error.getMessageKey()).isEqualTo("file.template.field.unknown"));
    }

    @Test
    void shouldRenderWorkbookWhenRepeatingGroupHasNoRows() throws Exception {
        var source = workbookWithField("records.order.billNo");
        var data = Map.<String, Object>of("records", List.of());

        var bytes = renderer.render(FileFormat.XLSX, source, data);

        assertThat(part(bytes, "xl/workbook.xml")).contains("Orders");
    }

    @Test
    void shouldFillWordControlsAndRepeatOrdersInSelectionOrder() throws Exception {
        assertThat(part(render(FileFormat.DOCX, false), "word/document.xml")).contains("SO-12", "1280.50");
        assertThat(part(render(FileFormat.DOCX, true), "word/document.xml")).containsSubsequence("SO-12", "SO-02");
    }

    @Test
    void shouldRejectWordRepeatingRowsThatAreNotRecords() throws Exception {
        var source = new ClassPathResource("file-templates-test/packing-list-records.docx");
        var data = Map.<String, Object>of(
            "records", List.of("invalid"),
            "brand", Map.of("companyName", "公司", "logoDataUri", Chars.EMPTY, "footer", "签收"),
            "custom", Map.of("packingNote", "请核对箱号"));

        assertThatThrownBy(() -> renderer.render(FileFormat.DOCX, source.getContentAsByteArray(), data))
            .isInstanceOfSatisfying(BizException.class, error ->
                assertThat(error.getMessageKey()).isEqualTo("file.template.variable.invalid"));
    }

    @Test
    void shouldLimitPortraitLogoByHeightAndPreserveAspectRatio() throws Exception {
        var source = new ClassPathResource("file-templates-test/sales-contract.docx").getContentAsByteArray();
        var image = new BufferedImage(20, 40, BufferedImage.TYPE_INT_RGB);
        var encoded = new ByteArrayOutputStream();
        ImageIO.write(image, "png", encoded);
        String logo = "data:image/png;base64," + Base64.getEncoder().encodeToString(encoded.toByteArray());
        var data = Map.<String, Object>of(
            "brand", Map.of("logoDataUri", logo, "companyName", "公司", "footer", "签收"),
            "order", Map.of("billNo", "SO-12", "deptName", "销售部", "amount", new BigDecimal("1280.50")),
            "custom", Map.of("packingNote", "请核对箱号"));

        String header = part(renderer.render(FileFormat.DOCX, source, data), "word/header1.xml");

        assertThat(header).contains("<wp:extent cx=\"180975\" cy=\"361950\"", "<a:ext cx=\"180975\" cy=\"361950\"");
    }

    @Test
    void shouldEscapeHtmlAndFillHeaderAndFooter() throws Exception {
        var html = new String(render(FileFormat.HTML, false), StandardCharsets.UTF_8);
        assertThat(html).contains("SO-12", "公司", "签收", "&lt;客户&gt;").doesNotContain("<客户>");
        assertThat(html).contains("td,th{border:1px solid #aaa;padding:2px}", "td>p,th>p{margin:0}");
    }

    @Test
    void htmlToPdfUsesRequestLanguageAndOneSimplifiedChineseFont() {
        var previous = LocaleContextHolder.getLocaleContext();
        var sources = Map.of(FileFormat.HTML, "<p>部门 SO-12</p>".getBytes(StandardCharsets.UTF_8));
        var snapshot = TemplateSnapshotDTO.builder().sources(sources).pdfSource(FileFormat.HTML).build();
        try {
            for (Locale locale : List.of(Locale.SIMPLIFIED_CHINESE, Locale.US)) {
                LocaleContextHolder.setLocale(locale);
                var converter = mock(GotenbergClient.class);
                var subject = new TemplateRenderer(converter);
                subject.renderFormat(FileFormat.PDF, snapshot, Map.of("brand", Map.of()), new HashMap<>());

                var body = ArgumentCaptor.forClass(byte[].class);
                verify(converter).convert(eq(FileFormat.HTML), body.capture(), anyString(), anyString(), isNull());
                String document = new String(body.getValue(), StandardCharsets.UTF_8);
                assertThat(document).contains("<html lang=\"" + locale.toLanguageTag() + "\">", "部门 SO-12");
                assertThat(document.contains("'Noto Sans CJK SC'")).isEqualTo(Locale.SIMPLIFIED_CHINESE.equals(locale));
            }
        } finally {
            LocaleContextHolder.setLocaleContext(previous);
        }
    }

    @Test
    void htmlAndPdfUseOnlyTheStylesFromTheirOwnSnapshot() {
        var converter = mock(GotenbergClient.class);
        var styledRenderer = new TemplateRenderer(converter);
        var model = Map.<String, Object>of("order", Map.of("billNo", "SO-12"), "brand", Map.of());
        String source = "<div id='packing-summary'><h1 class='packing-title'>{{order.billNo}}</h1></div>";
        var sources = Map.of(FileFormat.HTML, source.getBytes(StandardCharsets.UTF_8));
        for (String css : List.of("#packing-summary .packing-title { margin-bottom: 7px; }", "th, td { padding: 6px 10px; }")) {
            var page = TemplatePageDTO.builder().paper("A4").customCss(css).build();
            var snapshot = TemplateSnapshotDTO.builder().sources(sources).page(page).pdfSource(FileFormat.HTML).build();
            String html = new String(styledRenderer.renderFormat(FileFormat.HTML, snapshot, model, new HashMap<>()),
                StandardCharsets.UTF_8);
            assertThat(html).contains(css, "<main id='template-body'>", "id=\"packing-summary\"",
                "class=\"packing-title\"", "SO-12");

            styledRenderer.renderFormat(FileFormat.PDF, snapshot, model, new HashMap<>());
            var bytes = ArgumentCaptor.forClass(byte[].class);
            verify(converter).convert(eq(FileFormat.HTML), bytes.capture(), anyString(), anyString(), eq(page));
            assertThat(new String(bytes.getValue(), StandardCharsets.UTF_8)).contains(css, "SO-12",
                    "id=\"packing-summary\"", "class=\"packing-title\"")
                .doesNotContain("<header", "<footer");
        }
        var legacy = TemplateSnapshotDTO.builder().sources(sources).build();
        assertThat(new String(styledRenderer.renderFormat(FileFormat.HTML, legacy, model, new HashMap<>()),
            StandardCharsets.UTF_8)).doesNotContain("@scope", "6px 10px", "7px");
    }

    @Test
    void htmlAndPdfRenderTheSameIndependentHeaderAndFooterOverrides() {
        var sources = Map.of(FileFormat.HTML, "<p>正文</p>".getBytes(StandardCharsets.UTF_8));
        var model = Map.<String, Object>of("order", Map.of("billNo", "SO-12", "deptName", "公共部门"),
            "brand", Map.of("footer", "公共签收"));
        var hidden = new TemplatePageDTO.Band("");
        var customHeader = new TemplatePageDTO.Band("<h2>页眉 {{order.billNo}}</h2>");
        var customFooter = new TemplatePageDTO.Band("<p>页脚 {{order.billNo}}</p>");
        for (var header : java.util.Arrays.asList(null, hidden, customHeader)) {
            for (var footer : java.util.Arrays.asList(null, hidden, customFooter)) {
                var converter = mock(GotenbergClient.class);
                var subject = new TemplateRenderer(converter);
                var page = TemplatePageDTO.builder().paper("A4").header(header).footer(footer).build();
                var snapshot = TemplateSnapshotDTO.builder().sources(sources).page(page).pdfSource(FileFormat.HTML).build();
                String html = new String(subject.renderFormat(FileFormat.HTML, snapshot, model, new HashMap<>()),
                    StandardCharsets.UTF_8);
                assertThat(html.contains("公共部门")).isEqualTo(header == null);
                assertThat(html.contains("公共签收")).isEqualTo(footer == null);
                assertThat(html.contains("页眉 SO-12")).isEqualTo(header == customHeader);
                assertThat(html.contains("页脚 SO-12")).isEqualTo(footer == customFooter);

                subject.renderFormat(FileFormat.PDF, snapshot, model, new HashMap<>());
                var index = ArgumentCaptor.forClass(byte[].class);
                var top = ArgumentCaptor.forClass(String.class);
                var bottom = ArgumentCaptor.forClass(String.class);
                verify(converter).convert(eq(FileFormat.HTML), index.capture(), top.capture(), bottom.capture(), eq(page));
                assertThat(new String(index.getValue(), StandardCharsets.UTF_8)).contains("正文")
                    .doesNotContain("公共部门", "公共签收", "页眉 SO-12", "页脚 SO-12");
                assertThat(top.getValue().isEmpty()).isEqualTo(header == hidden);
                assertThat(bottom.getValue().isEmpty()).isEqualTo(footer == hidden);
                assertThat(top.getValue().contains("公共部门")).isEqualTo(header == null);
                assertThat(top.getValue().contains("页眉 SO-12")).isEqualTo(header == customHeader);
                assertThat(bottom.getValue().contains("公共签收")).isEqualTo(footer == null);
                assertThat(bottom.getValue().contains("页脚 SO-12")).isEqualTo(footer == customFooter);
                assertThat(bottom.getValue().contains("pageNumber")).isEqualTo(footer == null);
            }
        }
    }

    @Test
    void customBandsValidateFieldsAndSanitizeMarkup() {
        String unsafe = "<p onclick='invalid'>{{order.billNo}}</p><script>unsafe()</script>"
            + "<img src='https://example.org/untrusted.png'><img src='{{brand.logoDataUri}}'>";
        var model = Map.<String, Object>of("brand", Map.of("logoDataUri", "data:image/png;base64,YWJj"),
            "order", Map.of("billNo", "SO-12"));
        for (String source : List.of(unsafe, "{{order.missing}}")) {
            var page = TemplatePageDTO.builder().header(new TemplatePageDTO.Band(source)).build();
            var snapshot = TemplateSnapshotDTO.builder().page(page)
                .sources(Map.of(FileFormat.HTML, "<p>正文</p>".getBytes(StandardCharsets.UTF_8))).build();
            if (source.equals(unsafe)) {
                assertThat(new String(renderer.renderFormat(FileFormat.HTML, snapshot, model, new HashMap<>()),
                    StandardCharsets.UTF_8)).contains("SO-12", "data:image/png;base64,YWJj")
                    .doesNotContain("onclick", "<script", "unsafe()", "untrusted.png");
            } else {
                assertThatThrownBy(() -> renderer.renderFormat(FileFormat.HTML, snapshot, model, new HashMap<>()))
                    .isInstanceOfSatisfying(BizException.class,
                        error -> assertThat(error.getMessageKey()).isEqualTo("file.template.field.unknown"));
            }
        }
    }

    @Test
    void templateStylesRejectExternalResourcesAndMarkupBeforeRendering() {
        for (String invalid : List.of("p { margin: 2px", "@import 'other.css';",
            "p { background-image: url(https://example.org/image); }", "p { color: red }</style>")) {
            assertThatThrownBy(() -> TemplateStylesheet.validate(invalid)).isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getMessageKey()).isEqualTo("file.template.css.invalid"));
        }
    }

    @Test
    void shouldValidateEachElseAgainstTheOuterFields() throws Exception {
        byte[] source = """
            {{#each records}}<p>{{order.billNo}}</p>{{else}}<p>{{emptyMessage}}</p>{{/each}}
            """.getBytes(StandardCharsets.UTF_8);
        var withRows = Map.<String, Object>of(
            "records", List.of(Map.of("order", Map.of("billNo", "SO-12"))), "emptyMessage", "没有订单");
        var withoutRows = Map.<String, Object>of("records", List.of(), "emptyMessage", "没有订单");

        assertThat(renderer.html(source, withRows, false)).contains("SO-12");
        assertThat(renderer.html(source, withoutRows, false)).contains("没有订单");
        assertThatThrownBy(() -> renderer.html(source, Map.of("records", List.of()), false))
            .isInstanceOfSatisfying(BizException.class, error ->
                assertThat(error.getMessageKey()).isEqualTo("file.template.field.unknown"));
    }

    @Test
    void shouldRenderNestedEachAndIfElseInTheirOwnScopes() throws Exception {
        byte[] source = """
            {{#each records}}<section><h2>{{billNo}}</h2>
            {{#if showItems}}{{#each items}}<p>{{name}}</p>{{else}}<p>{{emptyItems}}</p>{{/each}}
            {{else}}<p>{{hiddenItems}}</p>{{/if}}</section>{{/each}}
            """.getBytes(StandardCharsets.UTF_8);
        var records = List.of(
            Map.of("billNo", "SO-01", "showItems", true, "items", List.of(Map.of("name", "明细甲")),
                "emptyItems", "订单一无明细", "hiddenItems", "订单一已隐藏"),
            Map.of("billNo", "SO-02", "showItems", true, "items", List.of(),
                "emptyItems", "订单二无明细", "hiddenItems", "订单二已隐藏"),
            Map.of("billNo", "SO-03", "showItems", false, "items", List.of(),
                "emptyItems", "订单三无明细", "hiddenItems", "订单三已隐藏"));

        assertThat(renderer.html(source, Map.of("records", records), false))
            .containsSubsequence("SO-01", "明细甲", "SO-02", "订单二无明细", "SO-03", "订单三已隐藏")
            .doesNotContain("订单一无明细", "订单二已隐藏", "订单三无明细");
    }

    @Test
    void shouldRejectMissingFieldsInLaterRowsWithoutFallingBackToTheOuterScope() {
        byte[] source = """
            {{#each items}}<p>{{name}}</p>{{/each}}
            """.getBytes(StandardCharsets.UTF_8);
        var data = Map.<String, Object>of("name", "外层名称",
            "items", List.of(Map.of("name", "首条名称"), Map.of("amount", 2)));

        assertThatThrownBy(() -> renderer.html(source, data, false))
            .isInstanceOfSatisfying(BizException.class, error ->
                assertThat(error.getMessageKey()).isEqualTo("file.template.field.unknown"));
    }

    @Test
    void shouldUseTheElseBranchWhenTheDeclaredDetailsAreEmpty() throws Exception {
        byte[] source = """
            {{#each items}}<p>{{name}}</p>{{else}}<p>{{emptyItems}}</p>{{/each}}
            """.getBytes(StandardCharsets.UTF_8);
        var data = new HashMap<String, Object>();
        data.put("items", null);
        data.put("emptyItems", "没有明细");

        assertThat(renderer.html(source, data, false)).contains("<p>没有明细</p>");
        data.put("items", Map.of());
        assertThat(renderer.html(source, data, false)).contains("<p>没有明细</p>");
        data.put("items", Map.of("first", Map.of("name", "一条明细")));
        assertThat(renderer.html(source, data, false)).contains("<p>一条明细</p>");
    }

    @Test
    void shouldAllowConditionalsToGuardADeclaredNullGroup() throws Exception {
        byte[] source = """
            {{#if customer}}<p>{{customer.name}}</p>{{else}}<p>{{fallback}}</p>{{/if}}
            {{#if customer.name}}<p>已填写客户名称</p>{{/if}}
            """.getBytes(StandardCharsets.UTF_8);
        var data = new HashMap<String, Object>();
        data.put("customer", null);
        data.put("fallback", "没有客户资料");

        assertThat(renderer.html(source, data, false)).contains("<p>没有客户资料</p>")
            .doesNotContain("已填写客户名称");
        data.put("customer", Map.of("code", "A"));
        assertThatThrownBy(() -> renderer.html(source, data, false))
            .isInstanceOfSatisfying(BizException.class, error ->
                assertThat(error.getMessageKey()).isEqualTo("file.template.field.unknown"));
    }

    @Test
    void shouldCheckBothConditionalBranchesAndAcceptDeclaredNullFields() throws Exception {
        byte[] source = """
            {{#each items}}{{#unless amount}}<p>{{summary}}</p>{{else}}<p>{{amount}}</p>{{/unless}}{{/each}}
            """.getBytes(StandardCharsets.UTF_8);
        var data = new HashMap<String, Object>();
        data.put("amount", null);
        data.put("summary", "待确认金额");

        assertThat(renderer.html(source, Map.of("items", List.of(data)), false)).contains("<p>待确认金额</p>");
        var laterRow = Map.of("amount", 20);
        assertThatThrownBy(() -> renderer.html(source, Map.of("items", List.of(data, laterRow)), false))
            .isInstanceOfSatisfying(BizException.class, error ->
                assertThat(error.getMessageKey()).isEqualTo("file.template.field.unknown"));
    }

    @Test
    void shouldReadFieldNamesThatMatchHelpersOrBooleanLiterals() throws Exception {
        byte[] source = """
            <p>{{lookup}}</p>{{#if true}}<p>已确认</p>{{else}}<p>待确认</p>{{/if}}
            """.getBytes(StandardCharsets.UTF_8);
        var data = Map.<String, Object>of("lookup", "字段值", "true", false);

        assertThat(renderer.html(source, data, false)).contains("<p>字段值</p>", "<p>待确认</p>")
            .doesNotContain("已确认");
    }

    @Test
    void shouldRejectMismatchedSectionsAndUnsupportedTemplateTags() {
        var data = Map.<String, Object>of("show", true, "name", "样例");
        var templates = List.of("{{#if show}}{{name}}{{/each}}", "{{{name}}}", "{{> templateHeader}}");

        for (String source : templates) {
            assertThatThrownBy(() -> renderer.html(source.getBytes(StandardCharsets.UTF_8), data, false))
                .isInstanceOfSatisfying(BizException.class, error ->
                    assertThat(error.getMessageKey()).isEqualTo("file.template.variable.invalid"));
        }
    }

    @Test
    void shouldKeepEscapedTemplateTagsAsText() throws Exception {
        byte[] source = "<p>\\{{example}}</p>".getBytes(StandardCharsets.UTF_8);

        // HTML 清洗器可能在花括号之间插入空注释，此处核对页面显示的文字
        assertThat(renderer.html(source, Map.of(), false).replace("<!-- -->", Chars.EMPTY))
            .contains("<p>{{example}}</p>");
    }

    @Test
    void shouldPreserveFirstLineIndentFromHtmlSource() throws Exception {
        String html = "<p style='text-indent:2em'>请核对箱号</p>";
        var rendered = renderer.html(html.getBytes(StandardCharsets.UTF_8), Map.of(), false);
        assertThat(rendered).contains("text-indent:2em", "请核对箱号");
    }

    private byte[] render(FileFormat format, boolean list) throws Exception {
        String suffix = format == FileFormat.HTML ? "hbs" : format.extension();
        var source = list
            ? new ClassPathResource("file-templates-test/packing-list-records.docx")
            : new ClassPathResource("file-templates-test/packing-list.%s".formatted(suffix));
        var order = Map.of("order", Map.of(
            "billNo", "SO-12", "billType", "STANDARD", "deptName", "销售部", "orgName", "总部",
            "status", "DRAFT", "amount", new BigDecimal("1280.50"), "remark", "<客户>"));
        Map<String, Object> model = new HashMap<>(order);
        model.put("brand", Map.of("companyName", "公司", "footer", "签收", "logoDataUri", Chars.EMPTY));
        model.put("custom", Map.of("packingNote", "请核对箱号"));
        var second = new HashMap<String, Object>(order.get("order"));
        second.put("billNo", "SO-02");
        model.put("records", List.of(order, Map.of("order", second)));
        return renderer.render(format, source.getContentAsByteArray(), model);
    }

    private byte[] workbookWithField(String path) {
        var output = new ByteArrayOutputStream();
        FesodSheet.write(output).sheet("Orders").doWrite(List.of(List.of("{%s}".formatted(path))));
        return output.toByteArray();
    }

    private String part(byte[] bytes, String name) throws Exception {
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.getName().equals(name)) {
                    return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new AssertionError(name);
    }
}
