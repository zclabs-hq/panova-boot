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
import com.github.jknack.handlebars.*;
import com.github.jknack.handlebars.helper.EachHelper;
import com.github.jknack.handlebars.helper.IfHelper;
import com.github.jknack.handlebars.helper.UnlessHelper;
import com.google.common.base.Splitter;
import com.google.common.collect.Streams;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.function.Failable;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.metadata.data.WriteCellData;
import org.apache.fesod.sheet.write.metadata.fill.FillConfig;
import org.apache.fesod.sheet.write.metadata.fill.FillWrapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.docx4j.XmlUtils;
import org.docx4j.dml.wordprocessingDrawing.Inline;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.wml.*;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.docx4j.jaxb.Context.getWmlObjectFactory;

/**
 * 用同一份已授权的数据填充 HTML、工作簿和 Word 原件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-13
 */
@Component
@RequiredArgsConstructor
public class TemplateRenderer {

    /**
     * 单据正文允许保留的 HTML 标签、属性和样式
     */
    private static final PolicyFactory BODY = new HtmlPolicyBuilder()
        .allowElements("section", "p", "pre", "code", "br", "hr", "h1", "h2", "h3", "h4", "h5", "h6",
            "strong", "em", "u", "s", "ul", "ol", "li", "table", "thead", "tbody", "tr", "th", "td",
            "span", "div", "blockquote")
        .allowAttributes("colspan", "rowspan").onElements("th", "td")
        .allowAttributes("id", "class").globally()
        .allowStyling()
        .toFactory();

    /**
     * 自定义页眉页脚可以使用内嵌的品牌图片
     */
    private static final PolicyFactory BAND = BODY.and(new HtmlPolicyBuilder()
        .allowElements("header", "footer", "img")
        .allowUrlProtocols("data")
        .allowAttributes("src").matching(Pattern.compile("data:image/(?:png|jpeg|gif);base64,[A-Za-z0-9+/=]+"))
        .onElements("img")
        .allowAttributes("alt", "width", "height").onElements("img")
        .toFactory());

    /**
     * XLSX 单元格中的字段占位符
     */
    private static final Pattern CELL_FIELD = Pattern.compile("\\{([A-Za-z][A-Za-z0-9_.]*)}");

    /**
     * 字段路径按点号逐级读取
     */
    private static final Splitter FIELD_PATH = Splitter.on(Chars.DOT);

    /**
     * 单据号中不能直接用作文件名的字符
     */
    private static final Pattern FILE_NAME_SPECIAL_CHARACTERS = Pattern.compile("[^\\p{L}\\p{N}_.-]");

    /**
     * 单据页眉 Logo 使用的内嵌图片地址字段
     */
    private static final String LOGO_PROPERTY = "logoDataUri";

    /**
     * Word 内容控件使用的 Logo 字段路径
     */
    private static final String LOGO_FIELD = "brand" + Chars.DOT + LOGO_PROPERTY;

    /**
     * Logo 最长边的上限，单位为二十分之一磅
     */
    private static final long WORD_LOGO_MAX_SIDE_TWIPS = 570;

    /**
     * Word 模板中用于标记重复内容控件的前缀
     */
    private static final String REPEAT_PREFIX = "each" + Chars.SPACE;

    /**
     * 管理员正文允许使用的表达式，区段配对由 Handlebars 检查
     */
    private static final Pattern EXPRESSION = Pattern.compile(
        "\\{\\{\\s*(?:/(?:each|if|unless)|else|(?:(?<block>#(?:each|if|unless))\\s+)?(?<field>"
            + "[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)*))\\s*}}");

    /**
     * 从当前单据或明细读取字段的内部函数，正文通过字段表达式取值
     */
    private static final String FIELD_HELPER = "templateField";

    /**
     * 标记本次只校验字段，区段处理函数会检查所有分支
     */
    private static final String CHECK_HTML_FIELDS = "checkTemplateHtmlFields";

    /**
     * 用同一份编译结果校验和渲染单据正文
     */
    private static final Handlebars HTML_TEMPLATES = htmlTemplates();

    /**
     * 打印时保留表头和明细行，批量版式可用 section 指定换页
     */
    static final String STYLE = """
        <style>
        body{font:14px sans-serif}
        table{width:100%;border-collapse:collapse}
        td,th{border:1px solid #aaa;padding:2px}
        td>p,th>p{margin:0}
        thead{display:table-header-group}
        tr{break-inside:avoid}
        section+section{break-before:page}
        </style>
        """;

    /**
     * 简中 PDF 的正文和页眉页脚共用同一字体，中英文沿用各自的字重
     */
    private static final String SIMPLIFIED_CHINESE_PDF_FONT = """
        <style>
        @layer pdf-font {
          body, body * { font-family: 'Noto Sans CJK SC', sans-serif !important; }
        }
        </style>
        """;

    private final GotenbergClient gotenbergClient;

    /**
     * 生成可编辑或可直接阅读的原件
     *
     * @param format 原件格式
     * @param source 模板内容
     * @param model  场景数据
     * @return {@code byte[]} 文件内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public byte[] render(FileFormat format, byte[] source, Map<String, Object> model) {
        try {
            return switch (format) {
                case HTML -> html(source, model, true).getBytes(StandardCharsets.UTF_8);
                case DOCX -> word(source, model);
                case XLSX -> workbook(source, model);
                case PDF, CSV -> throw BizException.i18n("export.format.invalid");
            };
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("无法填充 %s 模板".formatted(format), ex);
        }
    }

    /**
     * 渲染 HTML 正文，按需要拼上显示公司名称、Logo 和页脚文字的系统版式
     *
     * @param source              正文模板
     * @param model               场景数据
     * @param includeHeaderFooter 是否将页眉和页脚一并写入 HTML 文件
     * @return {@link String} 静态页面
     * @throws IOException 模板读取或渲染失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public String html(byte[] source, Map<String, Object> model, boolean includeHeaderFooter) throws IOException {
        return renderHtmlDocument(source, model, null).document(includeHeaderFooter);
    }

    /**
     * 将模板专属样式应用到正文，页眉页脚独立排版
     *
     * @param source 正文模板
     * @param model  填充数据
     * @param page   当前模板的版式设置，旧模板可为空
     * @return {@link HtmlDocument} 已填充的正文和独立页眉页脚
     * @throws IOException 模板读取或渲染失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private HtmlDocument renderHtmlDocument(byte[] source, Map<String, Object> model, TemplatePageDTO page)
        throws IOException {
        // 1. 填充并清洗正文
        String body = BODY.sanitize(renderHtmlBody(new String(source, StandardCharsets.UTF_8), model));

        // 2. 校验自定义样式，并将其作用范围限制在正文
        String css = TemplateStylesheet.validate(page == null ? null : page.customCss());
        String style = STYLE;
        if (StringUtils.isNotBlank(css)) {
            body = "<main id='template-body'>" + body + "</main>";
            style += "<style>@scope (#template-body) { :scope#template-body { " + css + " } }</style>";
        }

        // 3. 分别生成页眉和页脚，供 HTML 和 PDF 使用
        return new HtmlDocument(style, body, renderBand("templateHeader", page == null ? null : page.header(), model),
            renderBand("templateFooter", page == null ? null : page.footer(), model));
    }

    /**
     * HTML 中合并显示三个片段，PDF 则把同样的页眉和页脚交给 Chromium 分页
     *
     * @param style  正文样式
     * @param body   正文
     * @param header 页眉
     * @param footer 页脚
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private record HtmlDocument(String style, String body, String header, String footer) {
        /**
         * 生成完整 HTML 文件
         *
         * @param includeBands 是否在正文两侧插入页眉和页脚
         * @return {@link String} 完整 HTML
         * @author payne.zhuang
         * @since 1.0.0 - 2026-09-13
         */
        private String document(boolean includeBands) {
            return htmlPage(Chars.EMPTY, style, includeBands ? header + body + footer : body);
        }
    }

    /**
     * 生成供 Chromium 转换为 PDF 的 HTML，按文档语言设置 lang 属性，简体中文另加字体样式
     *
     * @param style  正文或页眉页脚的样式
     * @param body   渲染后的片段
     * @param locale 当前请求或导出任务的语言
     * @return {@code byte[]} 带语言标记的 UTF-8 文档
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    static byte[] pdfHtmlDocument(String style, String body, Locale locale) {
        Locale targetLocale = Objects.requireNonNullElseGet(locale, LocaleContextHolder::getLocale);
        String pdfStyle = isSimplifiedChinese(targetLocale) ? style + SIMPLIFIED_CHINESE_PDF_FONT : style;
        return htmlPage(" lang=\"" + targetLocale.toLanguageTag() + "\"", pdfStyle, body)
            .getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 判断语言是否属于简体中文，以便加载对应的中文字体样式
     *
     * @param locale 语言环境
     * @return {@code boolean} 属于简体中文时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean isSimplifiedChinese(Locale locale) {
        if (Locale.SIMPLIFIED_CHINESE.equals(locale)) {
            return true;
        }
        return "zh".equalsIgnoreCase(locale.getLanguage())
            && (locale.getCountry().isEmpty() || "CN".equalsIgnoreCase(locale.getCountry()))
            && !"Hant".equalsIgnoreCase(locale.getScript());
    }

    /**
     * 将样式和正文片段拼成完整的 HTML 文档，并声明 UTF-8 编码
     *
     * @param attributes HTML 根节点属性
     * @param style      文档样式
     * @param body       文档正文
     * @return {@link String} 完整文档
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static String htmlPage(String attributes, String style, String body) {
        return "<!doctype html><html" + attributes + "><head><meta charset=\"utf-8\">" + style
            + "</head><body>" + body + "</body></html>";
    }

    /**
     * 将正文引用转换为严格的字段读取，区段结构交给 Handlebars 编译
     *
     * @param source 原始模板
     * @return {@link String} 可交给 Handlebars 编译的正文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static String prepareHtmlBody(String source) {
        // 1. 拒绝未转义输出、模板片段引用和正文不支持的辅助函数
        String literal = EXPRESSION.matcher(source).replaceAll(Chars.EMPTY);
        if (literal.contains("{{") || literal.contains("}}") || source.contains("{{{")) {
            throw BizException.i18n("file.template.variable.invalid");
        }

        // 2. 将字段名当作读取路径传入，lookup 和 true 这类名称也会从单据数据中取值
        return EXPRESSION.matcher(source).replaceAll(match -> {
            String path = match.group("field");
            if (path == null || source.startsWith(Chars.BACKSLASH, match.start() - 1)) {
                // 区段结束标记、else 和转义后的字面文本交给 Handlebars 处理
                return Matcher.quoteReplacement(match.group());
            }
            String block = match.group("block");
            return block == null
                ? "{{%s \"%s\"}}".formatted(FIELD_HELPER, path)
                : "{{%s (%s \"%s\")}}".formatted(block, FIELD_HELPER, path);
        });
    }

    /**
     * 先检查真实明细及区段的各分支，再按实际条件生成正文
     *
     * @param source 正文模板
     * @param model  本次填充的数据
     * @return {@link String} 渲染后的正文
     * @throws IOException 模板读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static String renderHtmlBody(String source, Map<String, Object> model) throws IOException {
        // 1. 检查表达式并编译模板
        Template template;
        try {
            template = HTML_TEMPLATES.compileInline(prepareHtmlBody(source));
        } catch (HandlebarsException ex) {
            throw BizException.i18n("file.template.variable.invalid");
        }

        try {
            // 2. 校验所有字段和分支，校验过程不保存 HTML
            var checking = Context.newContext(model).data(CHECK_HTML_FIELDS, true);
            template.apply(checking, Writer.nullWriter());

            // 3. 使用独立上下文按实际条件生成正文
            return template.apply(Context.newContext(model));
        } catch (HandlebarsException ex) {
            // 从 Handlebars 包装的异常中取出原始异常，保留字段校验提示
            if (ex.getCause() instanceof BizException businessError) {
                throw businessError;
            }
            throw ex;
        }
    }

    /**
     * 配置正文的字段读取和区段校验，正式渲染由 Handlebars 内置函数选择输出的分支
     *
     * @return {@link Handlebars} 正文模板引擎
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static Handlebars htmlTemplates() {
        return new Handlebars().parentScopeResolution(false)
            .registerHelper(FIELD_HELPER, (String path, Options options) -> {
                if (!(options.context.model() instanceof Map<?, ?> scope)) {
                    throw BizException.i18n("file.template.field.unknown", path);
                }
                Object value = field(scope, path, true);

                // 校验占位符时只核对字段是否存在，区段的参数仍需传入列表或条件值
                if (options.tagType == TagType.VAR && Boolean.TRUE.equals(options.data(CHECK_HTML_FIELDS))) {
                    return null;
                }
                return value;
            })
            .registerHelper(EachHelper.NAME, TemplateRenderer::renderEach)
            .registerHelper(IfHelper.NAME, (value, options) -> renderCondition(value, options, IfHelper.INSTANCE))
            .registerHelper(UnlessHelper.NAME, (value, options) -> renderCondition(value, options, UnlessHelper.INSTANCE));
    }

    /**
     * 用内置 each 逐条进入明细，校验时另外检查使用外层数据的 else
     *
     * @param value   明细集合，空集合或空值可能进入 else
     * @param options 当前区段
     * @return {@link Object} 渲染结果，校验时为空
     * @throws IOException 处理子区段失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static Object renderEach(Object value, Options options) throws IOException {
        // 分组只遍历各项的值，避免把 Map 自带的属性当成额外明细
        Object records = switch (value) {
            case Map<?, ?> group -> group.values();
            case Iterable<?> items -> items;
            case null, default -> null;
        };
        if (!Boolean.TRUE.equals(options.data(CHECK_HTML_FIELDS))) {
            return EachHelper.INSTANCE.apply(records, options);
        }

        // 逐行检查明细字段，列表为空时由保存模板时的示例数据检查字段
        var rows = new Options.Builder(options.handlebars, options.helperName, options.tagType, options.context, options.fn)
            .setInverse(Template.EMPTY)
            .setWriter(Writer.nullWriter())
            .build();
        EachHelper.INSTANCE.apply(records, rows);

        // 单独用外层数据检查 else，空列表时也只检查一次
        options.inverse.apply(options.context, Writer.nullWriter());
        return null;
    }

    /**
     * 校验时用同一份数据检查条件的两个分支，渲染时仅输出条件选中的分支
     *
     * @param value   用于判断条件的字段值
     * @param options 当前区段
     * @param helper  Handlebars 内置的 if 或 unless
     * @return {@link Object} 渲染结果，校验时为空
     * @throws IOException 处理子区段失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static Object renderCondition(Object value, Options options, Helper<Object> helper) throws IOException {
        if (!Boolean.TRUE.equals(options.data(CHECK_HTML_FIELDS))) {
            return helper.apply(value, options);
        }

        options.fn.apply(options.context, Writer.nullWriter());
        options.inverse.apply(options.context, Writer.nullWriter());
        return null;
    }

    /**
     * 沿用公共片段、隐藏片段或以正文相同的规则校验并填充自定义 HTML
     *
     * @param name     公共片段名
     * @param override 当前模板的覆盖，缺省表示沿用公共片段
     * @param model    场景数据
     * @return {@link String} 填充后的页眉或页脚
     * @throws IOException 读取或渲染失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private String renderBand(String name, TemplatePageDTO.Band override, Map<String, Object> model) throws IOException {
        if (override != null) {
            return StringUtils.isBlank(override.html()) ? Chars.EMPTY : BAND.sanitize(renderHtmlBody(override.html(), model));
        }
        String source = new ClassPathResource("file-templates/shared/%s.hbs".formatted(name))
            .getContentAsString(StandardCharsets.UTF_8);
        return new Handlebars().compileInline(source).apply(Context.newContext(model));
    }

    /**
     * 填充工作簿的全部工作表
     *
     * @param source 原始模板
     * @param model  模板数据
     * @return {@code byte[]} 保留工作表结构和格式的 XLSX 文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private byte[] workbook(byte[] source, Map<String, Object> model) {
        var fields = new WorkbookFields(model);
        var output = new ByteArrayOutputStream();
        try (var writer = FesodSheet.write(output)
            .inMemory(true)
            .withTemplate(new ByteArrayInputStream(source))
            .build()) {
            // Fesod 会把当前单元格样式写入填充对象，每张表分别创建这些对象
            var workbook = writer.writeContext().writeWorkbookHolder().getCachedWorkbook();
            IntStream.range(0, workbook.getNumberOfSheets()).forEachOrdered(index -> {
                validateSheet(workbook.getSheetAt(index), fields);
                var sheet = FesodSheet.writerSheet(index).build();
                model.entrySet().stream()
                    .map(this::workbookFill)
                    .filter(Objects::nonNull)
                    .forEach(fill -> writer.fill(fill.data(), fill.config(), sheet));
            });
        }
        return output.toByteArray();
    }

    /**
     * 将字段分组或明细列表转换为工作表填充参数
     *
     * @param entry 模板中的一个顶层字段
     * @return {@link WorkbookFill} 填充的数据和配置，单个值没有分组时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private WorkbookFill workbookFill(Map.Entry<String, Object> entry) {
        return switch (entry.getValue()) {
            case Map<?, ?> group -> new WorkbookFill(
                new FillWrapper(entry.getKey(), List.of(flatten(group))), FillConfig.builder().build());
            case List<?> rows -> {
                var values = rows.stream().map(row -> row instanceof Map<?, ?> map ? flatten(map) : row).toList();
                yield new WorkbookFill(
                    new FillWrapper(entry.getKey(), values), FillConfig.builder().forceNewRow(true).build());
            }
            case null, default -> null;
        };
    }

    /**
     * 在填充前检查每个命名单元格，避免错别字静默变为空值
     *
     * @param sheet  待填充的工作表
     * @param fields 工作簿共用的字段索引
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private void validateSheet(Sheet sheet, WorkbookFields fields) {
        Streams.stream(sheet)
            .flatMap(Streams::stream)
            .filter(cell -> cell.getCellType() == CellType.STRING)
            .map(Cell::getStringCellValue)
            .flatMap(value -> CELL_FIELD.matcher(value).results())
            .map(match -> match.group(1))
            .filter(path -> !fields.contains(path))
            .findFirst()
            .ifPresent(path -> {
                throw BizException.i18n("file.template.field.unknown", path);
            });
    }

    /**
     * 保留字段路径并展开分组
     *
     * @param values 字段值
     * @return {@link Map} 以完整字段路径为键的单元格值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private Map<String, Object> flatten(Map<?, ?> values) {
        Map<String, Object> fields = new LinkedHashMap<>();
        values.forEach((key, value) -> {
            if (value instanceof Map<?, ?> nested) {
                flatten(nested).forEach((field, entry) -> fields.put("%s.%s".formatted(key, field), entry));
            } else {
                Object cell = LOGO_PROPERTY.equals(key) && value instanceof String uri && uri.startsWith("data:image/")
                    ? new WriteCellData<>(imageBytes(uri))
                    : value;
                fields.put(key.toString(), cell);
            }
        });
        return fields;
    }

    /**
     * 填充正文、页眉和页脚中的内容控件
     *
     * @param source 原始模板
     * @param model  模板数据
     * @return {@code byte[]} 保留原样式的 DOCX 文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private byte[] word(byte[] source, Map<String, Object> model) throws Exception {
        var wordPackage = WordprocessingMLPackage.load(new ByteArrayInputStream(source));
        var main = wordPackage.getMainDocumentPart();
        fillControls(main.getContent(), model, main);

        // 填充页眉或页脚里的 Logo 会新增图片部件，先复制部件列表再遍历
        for (var part : List.copyOf(wordPackage.getParts().getParts().values())) {
            if (part instanceof HeaderPart header) {
                fillControls(header.getContents().getContent(), model, header);
            } else if (part instanceof FooterPart footer) {
                fillControls(footer.getContents().getContent(), model, footer);
            }
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        wordPackage.save(output);
        return output.toByteArray();
    }

    /**
     * 替换字段并展开重复明细
     *
     * @param content 文档节点列表
     * @param model   模板数据
     * @param part    内容控件所在的文档部分
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private void fillControls(List<Object> content, Map<?, ?> model, Part part) throws Exception {
        // 在原有位置替换控件，保留同一段落和表格中的节点顺序
        var cursor = content.listIterator();
        while (cursor.hasNext()) {
            Object element = XmlUtils.unwrap(cursor.next());
            if (element instanceof SdtElement control && control.getSdtPr() != null
                && control.getSdtPr().getTag() != null && control.getSdtContent() != null) {
                controlContent(control, model, part).ifPresent(replacement -> {
                    cursor.remove();
                    replacement.forEach(cursor::add);
                });
            } else if (element instanceof ContentAccessor parent) {
                fillControls(parent.getContent(), model, part);
            }
        }
    }

    /**
     * 按标签将 Word 内容控件替换为明细节点、内嵌图片或文字
     *
     * @param control 带模板标签的内容控件
     * @param model   当前单据或当前明细的数据
     * @param part    控件所在的正文、页眉或页脚
     * @return {@link Optional} 替换节点，无文本的普通控件保留原样
     * @throws Exception 创建图片或填充子控件失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private Optional<List<Object>> controlContent(SdtElement control, Map<?, ?> model, Part part) throws Exception {
        // 1. 根据标签处理重复明细或 Logo，空标签不替换
        String path = control.getSdtPr().getTag().getVal();
        if (StringUtils.isBlank(path)) {
            return Optional.empty();
        }

        List<Object> children = control.getSdtContent().getContent();
        if (path.startsWith(REPEAT_PREFIX)) {
            return Optional.of(repeatControls(children, field(model, path.substring(REPEAT_PREFIX.length())), part));
        }
        if (LOGO_FIELD.equals(path)) {
            return Optional.of(logoContent(control, field(model, path), part));
        }

        // 2. 普通字段写入第一个文字节点并保留样式，清除其余节点中的占位符
        var texts = textNodes(children).toList();
        if (texts.isEmpty()) {
            return Optional.empty();
        }

        texts.getFirst().setValue(Objects.toString(field(model, path), Chars.EMPTY));
        texts.stream().skip(1).forEach(text -> text.setValue(Chars.EMPTY));
        return Optional.of(children);
    }

    /**
     * 按明细顺序展开 Word 的重复区段，明细为空时移除该区段
     *
     * @param children 重复区段的节点
     * @param value    应当包含明细的字段值
     * @param part     重复区段所在的文档部分
     * @return {@link List} 按输入顺序展开的节点
     * @throws BizException 明细结构或控件引用的字段无效
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private List<Object> repeatControls(List<Object> children, Object value, Part part) {
        if (!(value instanceof List<?> rows)) {
            throw BizException.i18n("file.template.variable.invalid");
        }

        return rows.stream()
            .flatMap(Failable.asFunction(row -> {
                if (!(row instanceof Map<?, ?> record)) {
                    throw BizException.i18n("file.template.variable.invalid");
                }

                // 填充会修改节点，因此每条明细都要复制一份未填充的模板
                var copy = children.stream()
                    .map(XmlUtils::deepCopy)
                    .collect(Collectors.toCollection(ArrayList::new));
                fillControls(copy, record, part);
                return copy.stream();
            }))
            .toList();
    }

    /**
     * 将 Logo 加入内容控件所在部分，块级控件使用段落包住图片
     *
     * @param control 待替换的控件
     * @param value   Logo 的内嵌地址
     * @param part    控件所在的正文、页眉或页脚
     * @return {@link List} 图片节点，未配置 Logo 时为空列表
     * @throws Exception 图片嵌入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private List<Object> logoContent(SdtElement control, Object value, Part part) throws Exception {
        if (!(value instanceof String image) || !image.startsWith("data:image/")) {
            return List.of();
        }

        R run = logoRun(image, part);
        if (!(control instanceof SdtBlock)) {
            return List.of(run);
        }

        P paragraph = control.getSdtContent().getContent().stream()
            .map(XmlUtils::unwrap)
            .filter(P.class::isInstance)
            .map(P.class::cast)
            .findFirst()
            .orElseGet(getWmlObjectFactory()::createP);
        paragraph.getContent().clear();
        paragraph.getContent().add(run);
        return List.of(paragraph);
    }

    /**
     * 按原比例生成 Logo，并限制图片的长边尺寸
     *
     * @param image Logo 的内嵌地址
     * @param part  图片关联到的文档部分
     * @return {@link R} 包含内嵌图片的文字节点
     * @throws Exception 图片或绘图节点创建失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private R logoRun(String image, Part part) throws Exception {
        // 1. 根据图片生成 Word 内嵌对象并取得宽高
        var picture = BinaryPartAbstractImage.createImagePart(part.getPackage(), part, imageBytes(image));
        var ids = part.getPackage().getDrawingPropsIdTracker();
        Inline inline = picture.createImageInline("logo", "Logo", ids.generateId(),
            Math.toIntExact(ids.generateId()), WORD_LOGO_MAX_SIDE_TWIPS, false);

        // 2. 竖图以高度为上限，同时调整 Word 布局尺寸与图片尺寸
        var extent = inline.getExtent();
        if (extent.getCy() > extent.getCx()) {
            long maxSide = extent.getCx();
            long width = Math.max(1, Math.round(maxSide * ((double) maxSide / extent.getCy())));
            extent.setCx(width);
            extent.setCy(maxSide);
            var pictureExtent = inline.getGraphic().getGraphicData().getPic().getSpPr().getXfrm().getExt();
            pictureExtent.setCx(width);
            pictureExtent.setCy(maxSide);
        }

        // 3. 包装为可写入正文、页眉或页脚的文字节点
        var drawing = getWmlObjectFactory().createDrawing();
        drawing.getAnchorOrInline().add(inline);
        var run = getWmlObjectFactory().createR();
        run.getContent().add(drawing);
        return run;
    }

    /**
     * 读取内嵌图片的字节
     *
     * @param uri 品牌设置生成的图片地址
     * @return {@code byte[]} 图片内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private byte[] imageBytes(String uri) {
        String base64 = StringUtils.substringAfter(uri, Chars.COMMA);
        if (StringUtils.isEmpty(base64)) {
            throw BizException.i18n("export.logo.invalid");
        }
        return Base64.getDecoder().decode(base64);
    }

    /**
     * 按声明的路径读取值
     *
     * @param model 模板数据
     * @param path  字段路径
     * @return {@link Object} 字段的值，已声明但未填写时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static Object field(Map<?, ?> model, String path) {
        return field(model, path, false);
    }

    /**
     * 逐段核对字段，HTML 的条件可以判断已声明但为空的分组
     *
     * @param model          当前单据或明细的数据
     * @param path           模板字段路径
     * @param allowNullGroup 是否把已声明的空分组下的字段读为空
     * @return {@link Object} 字段值或空值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static Object field(Map<?, ?> model, String path, boolean allowNullGroup) {
        Object value = model;
        for (String key : FIELD_PATH.split(path)) {
            if (value == null && allowNullGroup) {
                // 已声明的分组为空时由条件区段决定如何展示，有实际分组时再逐项核对字段名
                return null;
            }
            value = fieldValue(value, key, path);
        }
        return value;
    }

    /**
     * 从当前分组读取已声明的字段，字段值允许为空
     *
     * @param group 当前数据分组
     * @param key   当前路径段
     * @param path  完整路径，用于提示未声明的字段
     * @return {@link Object} 字段值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static Object fieldValue(Object group, String key, String path) {
        if (!(group instanceof Map<?, ?> fields) || !fields.containsKey(key)) {
            throw BizException.i18n("file.template.field.unknown", path);
        }
        return fields.get(key);
    }

    /**
     * 收集内容控件中的文字节点
     *
     * @param children 子节点
     * @return {@link Stream} 按文档顺序遍历的文字节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private Stream<Text> textNodes(List<Object> children) {
        return children.stream()
            .map(XmlUtils::unwrap)
            .flatMap(element -> switch (element) {
                case Text text -> Stream.of(text);
                case ContentAccessor parent -> textNodes(parent.getContent());
                case null, default -> Stream.empty();
            });
    }

    /**
     * 按目标格式生成原件或打印文件
     *
     * @param format    目标格式
     * @param snapshot  本次使用的模板内容与版式设置
     * @param model     模板数据
     * @param originals 本单据已生成的原件
     * @return {@code byte[]} 原件或转换后的 PDF 内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public byte[] renderFormat(FileFormat format, TemplateSnapshotDTO snapshot, Map<String, Object> model,
                               Map<FileFormat, byte[]> originals) {
        return renderFormatInternal(format, snapshot, model, originals, null);
    }

    /**
     * 按目标格式和指定文档语言生成原件或打印文件
     *
     * @param format    目标格式
     * @param snapshot  本次使用的模板内容与版式设置
     * @param model     模板数据
     * @param originals 本单据已生成的原件
     * @param locale    目标文档语言
     * @return {@code byte[]} 原件或转换后的 PDF 内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public byte[] renderFormat(FileFormat format, TemplateSnapshotDTO snapshot, Map<String, Object> model,
                               Map<FileFormat, byte[]> originals, Locale locale) {
        return renderFormatInternal(format, snapshot, model, originals, locale);
    }

    /**
     * 按目标格式生成原件或打印文件，未指定文档语言时沿用当前上下文的语言
     *
     * @param format    目标格式
     * @param snapshot  本次使用的模板内容与版式设置
     * @param model     模板数据
     * @param originals 本单据已生成的原件
     * @param locale    显式文档语言，可为空
     * @return {@code byte[]} 原件或转换后的 PDF 内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private byte[] renderFormatInternal(FileFormat format, TemplateSnapshotDTO snapshot, Map<String, Object> model,
                                        Map<FileFormat, byte[]> originals, Locale locale) {
        var source = format == FileFormat.PDF ? snapshot.pdfSource() : format;
        byte[] template = snapshot.sources().get(source);
        Locale targetLocale = Objects.requireNonNullElseGet(locale, LocaleContextHolder::getLocale);

        // 1. HTML 转 PDF 时单独渲染页眉和页脚，页码由 Chromium 按实际分页填入
        if (source == FileFormat.HTML) {
            try {
                var page = snapshot.page();
                var parts = renderHtmlDocument(template, model, page);
                if (format == FileFormat.HTML) {
                    return parts.document(true).getBytes(StandardCharsets.UTF_8);
                }
                byte[] document = pdfHtmlDocument(parts.style(), parts.body(), targetLocale);
                String footer = parts.footer();
                if (page == null || page.footer() == null) {
                    footer = """
                        <div class='bottom'>%s
                        <span class='pages'><span class='pageNumber'></span> / <span class='totalPages'></span></span>
                        </div>
                        """.formatted(footer);
                }
                return locale == null
                    ? gotenbergClient.convert(source, document, parts.header(), footer, page)
                    : gotenbergClient.convert(source, document, parts.header(), footer, page, targetLocale);
            } catch (IOException ex) {
                throw BizException.i18n("file.template.source.invalid");
            }
        }

        // 2. 同时导出 Office 原件和由它转换的 PDF 时，共用已填充的文件
        byte[] original = originals.computeIfAbsent(source, key -> render(key, template, model));
        if (format == FileFormat.PDF) {
            return locale == null
                ? gotenbergClient.convert(source, original, Chars.EMPTY, Chars.EMPTY, null)
                : gotenbergClient.convert(source, original, Chars.EMPTY, Chars.EMPTY, null, targetLocale);
        }
        return original;
    }

    /**
     * 生成单条记录的文件名，取单号，没有单号时用记录 ID
     *
     * @param recordNo 单号，可为空
     * @param id       记录 ID
     * @param format   目标格式
     * @return {@link String} 清理特殊字符后带有扩展名的文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public static String fileName(String recordNo, Long id, FileFormat format) {
        return productName(StringUtils.getIfBlank(recordNo, id::toString), null, format.extension());
    }

    /**
     * 生成单条下载的文件名：模板名称-单号，与导出抽屉显示的一致
     *
     * @param templateName 模板名称，为空时只用单号
     * @param recordNo     单号，可为空
     * @param id           记录 ID
     * @param format       目标格式
     * @return {@link String} 清理特殊字符后带有扩展名的文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public static String downloadName(String templateName, String recordNo, Long id, FileFormat format) {
        String record = StringUtils.getIfBlank(recordNo, id::toString);
        String name = StringUtils.isBlank(templateName) ? record : templateName + Chars.HYPHEN + record;
        return productName(name, null, format.extension());
    }

    /**
     * 生成成品的文件名，取模板名称，名称为空时用编码
     *
     * @param name      模板名称，可为空
     * @param fallback  名称为空时使用，例如模板编码
     * @param extension 不带点的扩展名
     * @return {@link String} 清理特殊字符后带有扩展名的文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public static String productName(String name, String fallback, String extension) {
        String base = StringUtils.defaultIfBlank(name, fallback);
        return FILE_NAME_SPECIAL_CHARACTERS.matcher(base).replaceAll(Chars.UNDERSCORE) + Chars.DOT + extension;
    }

    /**
     * 分批填充列表方式的 XLSX，每批读一页记录、填一次，填过的行写入临时文件，内存不随行数增长
     * <p>
     * 不使用 {@code forceNewRow}，所以列表行须是工作表最后一行，保存模板时由 {@link #assertListRowLast} 检查
     *
     * @param source  模板原件
     * @param model   列表以外的数据，例如品牌和自定义字段
     * @param listKey 列表在模板中的名称
     * @param batches 依次读取的各批记录，空批表示结束
     * @param output  成品输出，由调用方关闭
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public void fillWorkbookInBatches(byte[] source, Map<String, Object> model, String listKey,
                                      Iterator<List<Map<String, Object>>> batches, OutputStream output) {
        // 1. 按第一批记录的结构检查各工作表的占位符
        List<Map<String, Object>> first = batches.hasNext() ? batches.next() : List.of();
        Map<String, Object> shape = new LinkedHashMap<>(model);
        shape.put(listKey, first);
        var fields = new WorkbookFields(shape);
        try (var writer = FesodSheet.write(output).withTemplate(new ByteArrayInputStream(source)).build()) {
            var workbook = writer.writeContext().writeWorkbookHolder().getCachedWorkbook();
            var sheets = IntStream.range(0, workbook.getNumberOfSheets()).mapToObj(index -> {
                validateSheet(workbook.getSheetAt(index), fields);
                return FesodSheet.writerSheet(index).build();
            }).toList();

            // 2. 先填列表上方的单个值，再逐批向下填列表行
            sheets.forEach(sheet -> model.entrySet().stream()
                .map(this::workbookFill)
                .filter(Objects::nonNull)
                .forEach(fill -> writer.fill(fill.data(), fill.config(), sheet)));
            var listConfig = FillConfig.builder().forceNewRow(false).build();
            for (var batch = first; !batch.isEmpty(); batch = batches.hasNext() ? batches.next() : List.of()) {
                for (var sheet : sheets) {
                    var rows = batch.stream().map(this::flatten).toList();
                    writer.fill(new FillWrapper(listKey, rows), listConfig, sheet);
                }
            }
        }
    }

    /**
     * 列表方式的 XLSX 模板中，列表行下方不能再有内容，否则分批填充时会被覆盖
     *
     * @param source  模板原件
     * @param listKey 列表在模板中的名称
     * @throws BizException 列表行下方还有内容时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public static void assertListRowLast(byte[] source, String listKey) {
        String marker = "{%s.".formatted(listKey);
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(source))) {
            for (Sheet sheet : workbook) {
                int listRow = -1;
                int lastContent = -1;
                for (var row : sheet) {
                    for (var cell : row) {
                        String text = cell.getCellType() == CellType.STRING ? cell.getStringCellValue() : null;
                        if (cell.getCellType() == CellType.BLANK || (text != null && StringUtils.isBlank(text))) {
                            continue;
                        }
                        lastContent = Math.max(lastContent, row.getRowNum());
                        if (text != null && text.contains(marker)) {
                            listRow = Math.max(listRow, row.getRowNum());
                        }
                    }
                }
                if (listRow >= 0 && lastContent > listRow) {
                    throw BizException.i18n("file.template.list-row.not-last");
                }
            }
        } catch (IOException ex) {
            throw BizException.i18n("file.template.source.invalid");
        }
    }

    /**
     * 工作表中一组字段的填充参数
     *
     * @param data   Fesod 接收的字段值
     * @param config 控制明细填充时是否插入新行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private record WorkbookFill(FillWrapper data, FillConfig config) {
    }

    /**
     * 从模板数据一次性收集工作簿可以引用的字段
     *
     * @param paths         单个值、分组和明细中已经声明的字段路径
     * @param emptyPrefixes 没有数据行的明细分组路径，带末尾点号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private record WorkbookFields(Set<String> paths, Set<String> emptyPrefixes) {

        /**
         * 建立工作簿各工作表共用的字段索引
         *
         * @param model 本次填充的数据
         * @author payne.zhuang
         * @since 1.0.0 - 2026-09-13
         */
        private WorkbookFields(Map<String, Object> model) {
            this(new HashSet<>(), new HashSet<>());
            addFields(model, Chars.EMPTY);
        }

        /**
         * 收集字段路径，明细分组按第一行的结构展开
         *
         * @param fields 当前分组
         * @param prefix 上级分组路径
         * @author payne.zhuang
         * @since 1.0.0 - 2026-09-13
         */
        private void addFields(Map<?, ?> fields, String prefix) {
            fields.forEach((key, value) -> {
                // 点号表示字段层级，含点号的键不能作为单独字段
                if (!(key instanceof String name) || name.contains(Chars.DOT)) {
                    return;
                }

                String path = prefix + name;
                paths.add(path);
                String nestedPrefix = path + Chars.DOT;

                // 明细按首行展开，空列表只记分组前缀，实际字段已在保存模板时用示例检查
                switch (value) {
                    case Map<?, ?> group -> addFields(group, nestedPrefix);
                    case List<?> rows when rows.isEmpty() -> emptyPrefixes.add(nestedPrefix);
                    case List<?> rows -> {
                        if (rows.getFirst() instanceof Map<?, ?> first) {
                            addFields(first, nestedPrefix);
                        }
                    }
                    case null, default -> {
                    }
                }
            });
        }

        /**
         * 判断占位符是否有对应字段，空明细的字段已在保存模板时用示例检查
         *
         * @param path 占位符中的字段路径
         * @return {@code boolean} 有对应字段或属于空明细时为 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-09-13
         */
        private boolean contains(String path) {
            return paths.contains(path) || emptyPrefixes.stream().anyMatch(path::startsWith);
        }
    }
}
