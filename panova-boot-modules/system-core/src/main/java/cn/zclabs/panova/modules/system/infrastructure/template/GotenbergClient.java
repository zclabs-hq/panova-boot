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
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.web.client.HttpHealthProbe;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.MonitorDependencyStatus;
import cn.zclabs.panova.modules.system.api.enums.WatermarkLayout;
import cn.zclabs.panova.modules.system.api.exports.dto.TemplatePageDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.WatermarkDTO;
import cn.zclabs.panova.modules.system.api.monitor.dto.MonitorDependencyHealthDTO;
import cn.zclabs.panova.modules.system.api.monitor.spi.MonitorDependencyHealthProvider;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;

/**
 * 向内网 Gotenberg 提交原件，合并后再为最终 PDF 加水印和打开密码，并实现系统监控依赖探针
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-13
 */
@Component
public class GotenbergClient implements MonitorDependencyHealthProvider {

    /**
     * PDF 转换服务在系统监控中的依赖标识
     */
    public static final String DEPENDENCY_CODE = "pdf-conversion";

    /**
     * 一英寸对应的毫米数，用于转换打印边距
     */
    private static final double MILLIMETERS_PER_INCH = 25.4;

    /**
     * 未填写打印配置时使用的上下边距，单位为毫米
     */
    private static final int DEFAULT_MARGIN_MM = 25;

    /**
     * 未填写打印配置时使用 A4 纵向和默认边距
     */
    private static final TemplatePageDTO DEFAULT_PAGE = TemplatePageDTO.builder().build();

    /**
     * Chromium 单独排版页眉和页脚，须显式指定字号和可用宽度
     */
    private static final String PAGE_BAND = """
        <style>
        html,body{width:100%;margin:0;font:10px sans-serif;color:#444}
        .band{box-sizing:border-box;width:100%;padding:0 12mm;font:10px sans-serif}
        .band.shared header,.band.shared footer{width:100%;box-sizing:border-box;margin:0!important;padding:4px 0!important}
        .band.shared header strong{font-size:14px!important}
        .band.shared header img{width:24px!important;height:24px!important}
        .shared .bottom{display:flex;align-items:center;gap:12px}
        .shared .bottom footer{flex:1}
        .shared .pages{white-space:nowrap}
        .band.custom{font:14px sans-serif;color:#000}
        </style>
        """;

    /**
     * 健康检查的连接与读取超时
     */
    private static final Duration HEALTH_PROBE_TIMEOUT = Duration.ofSeconds(2);

    /**
     * 居中水印字号（磅）
     */
    private static final int CENTER_WATERMARK_FONT_SIZE = 48;

    /**
     * 平铺水印字号（磅）
     */
    private static final int TILE_WATERMARK_FONT_SIZE = 36;

    /**
     * 平铺水印的 3×3 定位点和向内偏移量（磅）
     */
    private static final List<TileAnchor> TILE_ANCHORS = List.of(
        new TileAnchor("top-left", 72, -72),
        new TileAnchor("top", 0, -72),
        new TileAnchor("top-right", -72, -72),
        new TileAnchor("left", 72, 0),
        new TileAnchor("center", 0, 0),
        new TileAnchor("right", -72, 0),
        new TileAnchor("bottom-left", 72, 72),
        new TileAnchor("bottom", 0, 72),
        new TileAnchor("bottom-right", -72, 72)
    );

    /**
     * 配置的内网转换服务地址
     */
    private final String serviceUrl;

    /**
     * 仅向部署时配置的内网地址请求转换
     */
    private final RestClient client;

    /**
     * 用于健康检查的短超时客户端
     */
    private final RestClient probeClient;

    /**
     * 按部署配置创建连接和请求超时
     *
     * @param address 内网服务地址
     * @param timeout 转换超时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public GotenbergClient(
        @Value("${panova.pdf-conversion.gotenberg-url:http://127.0.0.1:3000}") String address,
        @Value("${panova.pdf-conversion.timeout:60s}") Duration timeout) {
        serviceUrl = StringUtils.trimToEmpty(address);
        client = HttpHealthProbe.newRestClient(timeout, serviceUrl);
        probeClient = HttpHealthProbe.newRestClient(HEALTH_PROBE_TIMEOUT, serviceUrl);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Override
    public MonitorDependencyHealthDTO checkHealth() {
        if (StringUtils.isBlank(serviceUrl)) {
            return MonitorDependencyHealthDTO.builder()
                .code(DEPENDENCY_CODE)
                .status(MonitorDependencyStatus.DISABLED)
                .build();
        }
        HttpHealthProbe.ProbeResult result = HttpHealthProbe.probe(probeClient, "/health", serviceUrl);
        return MonitorDependencyHealthDTO.builder()
            .code(DEPENDENCY_CODE)
            .status(result.isUp() ? MonitorDependencyStatus.UP : MonitorDependencyStatus.DOWN)
            .detail(result.elapsedDetail())
            .build();
    }

    /**
     * 将单份 HTML 或 Office 原件转换为 PDF
     *
     * @param format   源文件格式
     * @param original 源文件
     * @param header   页眉片段
     * @param footer   页脚片段
     * @param page     模板的纸张、方向和边距
     * @return {@code byte[]} 转换后生成的 PDF
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public byte[] convert(FileFormat format, byte[] original, String header, String footer, TemplatePageDTO page) {
        return convert(format, original, header, footer, page, LocaleContextHolder.getLocale());
    }

    /**
     * 按指定文档语言将单份 HTML 或 Office 原件转换为 PDF
     *
     * @param format   源文件格式
     * @param original 源文件
     * @param header   页眉片段
     * @param footer   页脚片段
     * @param page     模板的纸张、方向和边距
     * @param locale   目标文档语言
     * @return {@code byte[]} 转换后生成的 PDF
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public byte[] convert(FileFormat format, byte[] original, String header, String footer,
                          TemplatePageDTO page, Locale locale) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        if (format == FileFormat.HTML) {
            // 正文、页眉和页脚分别提交，Chromium 才能在每页重复排版页眉和页脚
            add(form, "index.html", original);
            var pageSettings = Objects.requireNonNullElse(page, DEFAULT_PAGE);
            var targetLocale = Objects.requireNonNullElseGet(locale, LocaleContextHolder::getLocale);
            add(form, "header.html", bandDocument(header, pageSettings.header(), targetLocale));
            add(form, "footer.html", bandDocument(footer, pageSettings.footer(), targetLocale));
            var size = switch (pageSettings.paper()) {
                case "A5" -> new PaperSize("5.83", "8.27");
                case "Letter" -> new PaperSize("8.5", "11");
                case null, default -> new PaperSize("8.27", "11.69");
            };

            form.add("paperWidth", size.width());
            form.add("paperHeight", size.height());
            form.add("landscape", Boolean.toString(pageSettings.landscape()));
            form.add("marginTop", marginInches(pageSettings.marginTop()));
            form.add("marginBottom", marginInches(pageSettings.marginBottom()));
            form.add("printBackground", "true");
            return post("/forms/chromium/convert/html", form);
        }

        // LibreOffice 按 Office 原件中的分节和打印设置排版
        add(form, "source." + format.extension(), original);
        return post("/forms/libreoffice/convert", form);
    }

    /**
     * 关闭的片段发送空文档，避免 Chromium 补入默认日期或地址
     *
     * @param fragment 已渲染的片段
     * @param override 当前模板的覆盖，缺省时保留公共打印样式
     * @param locale   当前请求或导出任务的语言
     * @return {@code byte[]} 独立的页眉或页脚文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static byte[] bandDocument(String fragment, TemplatePageDTO.Band override, Locale locale) {
        if (StringUtils.isBlank(fragment)) {
            return TemplateRenderer.pdfHtmlDocument(Chars.EMPTY, Chars.EMPTY, locale);
        }
        String style = override == null ? PAGE_BAND : TemplateRenderer.STYLE + PAGE_BAND;
        String kind = override == null ? "shared" : "custom";
        String body = "<div class=\"band %s\" lang=\"%s\">%s</div>".formatted(kind, locale.toLanguageTag(), fragment);
        return TemplateRenderer.pdfHtmlDocument(style, body, locale);
    }

    /**
     * 将边距换算为转换接口接受的英寸
     *
     * @param millimeters 模板设置的边距，未填写时采用默认值
     * @return {@link String} 英寸数值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static String marginInches(Integer millimeters) {
        return String.valueOf(Objects.requireNonNullElse(millimeters, DEFAULT_MARGIN_MM) / MILLIMETERS_PER_INCH);
    }

    /**
     * 按文件顺序合并 PDF
     *
     * @param files 按顺序排列的文件
     * @return {@code byte[]} 按传入顺序合并的 PDF
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public byte[] merge(List<Path> files) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        files.forEach(path -> form.add("files", new FileSystemResource(path)));
        return post("/forms/pdf/merge", form);
    }

    /**
     * 为 PDF 添加水印或设置打开密码，两者都设置时先加水印，再加密
     *
     * @param pdf       待处理的 PDF 文件
     * @param watermark 结构化水印参数（文本为空时不加水印）
     * @param password  打开密码
     * @return {@code byte[]} 已添加所选水印和密码的 PDF
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public byte[] protect(byte[] pdf, WatermarkDTO watermark, String password) {
        // 1. 先给未加密的 PDF 添加水印
        byte[] result = applyWatermark(pdf, watermark);

        // 2. 对最终 PDF 设置打开密码，保留上一步添加的水印
        if (StringUtils.isNotEmpty(password)) {
            MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
            add(form, "source.pdf", result);
            form.add("userPassword", password);
            result = post("/forms/pdf/encrypt", form);
        }
        return result;
    }

    /**
     * 水印文字不为空时，旋转角度只能为 0、30 或 45 度
     *
     * @param watermark 水印参数，可为空
     * @throws BizException 旋转角度不在允许集合内时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static void validateWatermark(WatermarkDTO watermark) {
        if (watermark != null && !watermark.hasValidAngle()) {
            throw BizException.i18n("export.watermark.angle.invalid");
        }
    }

    /**
     * 按版式与角度参数为 PDF 添加居中或平铺水印
     *
     * @param pdf       未加密 PDF 字节
     * @param watermark 水印参数
     * @return {@code byte[]} 处理后的 PDF 字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private byte[] applyWatermark(byte[] pdf, WatermarkDTO watermark) {
        // 1. 校验水印文本及旋转角度参数
        if (watermark == null || !watermark.hasText()) {
            return pdf;
        }
        validateWatermark(watermark);
        String text = watermark.text().trim();
        WatermarkLayout layout = Objects.requireNonNullElse(watermark.layout(), WatermarkLayout.TILE);
        int angle = watermark.effectiveAngle();

        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        add(form, "source.pdf", pdf);
        // 2. 居中水印直接加在页面中心
        if (layout == WatermarkLayout.CENTER) {
            form.setAll(Map.of(
                "text", text,
                "position", "center",
                "fontSize", Integer.toString(CENTER_WATERMARK_FONT_SIZE),
                "rotation", Integer.toString(angle),
                "opacity", "0.2"
            ));
            return post("/forms/pdf/stamp-text", form);
        }

        // 3. 平铺时按 3×3 的布局设置水印位置，一次提交全部处理步骤
        List<Map<String, Object>> stages = new ArrayList<>(TILE_ANCHORS.size());
        for (TileAnchor anchor : TILE_ANCHORS) {
            stages.add(Map.of(
                "op", "stamp-text",
                "text", text,
                "position", anchor.position(),
                "x", anchor.x(),
                "y", anchor.y(),
                "fontSize", TILE_WATERMARK_FONT_SIZE,
                "opacity", 0.18,
                "rotation", angle
            ));
        }
        form.add("stages", JsonUtils.toJson(stages, "[]"));
        return post("/forms/pdf/pipe", form);
    }

    /**
     * 将带文件名的原件加入表单
     *
     * @param form  转换表单
     * @param name  文件名
     * @param bytes 文件字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static void add(MultiValueMap<String, Object> form, String name, byte[] bytes) {
        form.add("files", new ByteArrayResource(bytes) {
            /**
             * {@inheritDoc}
             *
             * @author payne.zhuang
             * @since 1.0.0 - 2026-09-13
             */
            @Override
            public String getFilename() {
                return name;
            }
        });
    }

    /**
     * 调用转换服务并核对 PDF 文件头
     *
     * @param route Gotenberg 转换接口路径
     * @param form  转换表单
     * @return {@code byte[]} 已确认带有 PDF 文件头的响应内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private byte[] post(String route, MultiValueMap<String, Object> form) {
        try {
            var bytes = client.post()
                .uri(route)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(byte[].class);
            if (bytes == null || bytes.length < 5
                || !"%PDF-".equals(new String(bytes, 0, 5, StandardCharsets.US_ASCII))) {
                throw BizException.i18n("export.pdf.unavailable");
            }
            return bytes;
        } catch (RestClientException ex) {
            throw BizException.i18n("export.pdf.unavailable");
        }
    }

    /**
     * 转换接口使用的纸张尺寸，方向由请求单独指定
     *
     * @param width  纸张宽度，单位为英寸
     * @param height 纸张高度，单位为英寸
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private record PaperSize(String width, String height) {
    }

    /**
     * 平铺水印在页面上的定位锚点与内缩偏移
     *
     * @param position Gotenberg stamp-text 位置名称
     * @param x        水平偏移（磅）
     * @param y        垂直偏移（磅）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record TileAnchor(String position, int x, int y) {
    }
}
