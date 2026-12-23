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
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.enums.ExportOutputMode;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.WatermarkLayout;
import cn.zclabs.panova.modules.system.api.exports.dto.TemplatePageDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.WatermarkDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.application.dto.exports.ExportTaskPayloadDTO;
import cn.zclabs.panova.modules.system.application.dto.template.TemplateSnapshotDTO;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportTestOrder;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExporterRegistry;
import cn.zclabs.panova.modules.system.infrastructure.task.ExportTaskHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 用本机 Gotenberg 逐项核对批量导出的 ZIP、合并 PDF 和列表文件，设置 PANOVA_EXPORT_ACCEPTANCE_DIR 后运行
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-27
 */
@EnabledIfEnvironmentVariable(named = "PANOVA_EXPORT_ACCEPTANCE_DIR", matches = ".+")
class ExportAcceptanceTest {

    /**
     * 刻意打乱单号，防止错误地按单号排序
     */
    private static final List<Long> IDS = List.of(12L, 3L, 10L, 1L, 7L, 5L, 11L, 4L, 9L, 2L, 8L, 6L);

    @Test
    void shouldDeliverTwelveOrdersInRequestedOrder() throws Exception {
        Path directory = Path.of(System.getenv("PANOVA_EXPORT_ACCEPTANCE_DIR"));
        Files.createDirectories(directory);
        var pdf = new GotenbergClient(System.getenv("PANOVA_PDF_CONVERSION_GOTENBERG_URL"), Duration.ofSeconds(60));
        var renderer = new TemplateRenderer(pdf);
        var files = mock(SysFileService.class);
        var cipher = mock(SecretCipher.class);
        when(cipher.decrypt("test-cipher")).thenReturn("sample-open");
        var handler = new ExportTaskHandler(mock(SysTaskRepository.class), files,
            new ExporterRegistry(List.of(ExportTestOrder.exporter())), renderer, pdf, cipher,
            ExportTestOrder.modelBuilder(mock(SysDictApi.class)),
            mock(OperationLogRecorder.class, RETURNS_MOCKS), new StaticMessageSource());

        // 按单据分别生成文件并打包为 ZIP，或在只选 PDF 时合并为一份
        Map<FileFormat, byte[]> singles = new EnumMap<>(FileFormat.class);
        for (var format : List.of(FileFormat.HTML, FileFormat.DOCX, FileFormat.XLSX)) {
            String extension = format == FileFormat.HTML ? "hbs" : format.extension();
            singles.put(format, new ClassPathResource("file-templates-test/packing-list.%s".formatted(extension))
                .getContentAsByteArray());
        }
        var single = snapshot(singles);
        List<List<FileFormat>> zipChoices = List.of(
            List.of(FileFormat.PDF),
            List.of(FileFormat.DOCX),
            List.of(FileFormat.DOCX, FileFormat.PDF));
        for (var formats : zipChoices) {
            Path result = run(handler, files, directory, single, formats, ExportOutputMode.EACH);
            try (var zip = new ZipFile(result.toFile())) {
                var entries = zip.stream().map(ZipEntry::getName).toList();
                var expected = IntStream.range(0, IDS.size()).boxed()
                    .flatMap(index -> formats.stream().map(format ->
                        "%03d-SO-%02d.%s".formatted(index + 1, IDS.get(index), format.extension())))
                    .toList();
                assertThat(entries).containsExactlyElementsOf(expected);
            }
        }
        run(handler, files, directory, single, List.of(FileFormat.PDF), ExportOutputMode.MERGED_PDF);

        byte[] html = ("<h1>多页中文销售订单</h1><table><thead><tr><th>装箱明细</th></tr></thead><tbody>"
            + "<tr><td>订单明细行</td></tr>".repeat(160) + "</tbody></table><p>末页合计 1280.50 · 签字栏</p>")
            .getBytes(StandardCharsets.UTF_8);
        var one = TemplateSnapshotDTO.builder()
            .pdfSource(FileFormat.HTML)
            .sources(Map.of(FileFormat.HTML, html))
            .build();
        var model = new HashMap<String, Object>(order(12L));
        model.put("brand", Map.of("companyName", "样张贸易", "footer", "签收页脚", "logoDataUri", Chars.EMPTY));
        byte[] multipage = renderer.renderFormat(FileFormat.PDF, one, model, new EnumMap<>(FileFormat.class));
        Files.write(Path.of(directory.toString(), "multipage.pdf"), multipage);
    }

    @Test
    void shouldRepeatOnlyTheSelectedBandsAcrossPdfPages() throws Exception {
        Path directory = Path.of(System.getenv("PANOVA_EXPORT_ACCEPTANCE_DIR"));
        Files.createDirectories(directory);
        var converter = new GotenbergClient(System.getenv("PANOVA_PDF_CONVERSION_GOTENBERG_URL"), Duration.ofSeconds(60));
        var renderer = new TemplateRenderer(converter);
        var model = new HashMap<String, Object>(order(12L));
        model.put("brand", Map.of("companyName", "PUBLIC-HEAD", "footer", "PUBLIC-FOOT"));
        var hidden = new TemplatePageDTO.Band("");
        var customHeader = new TemplatePageDTO.Band("<p>TOP-{{order.billNo}}</p>");
        var customFooter = new TemplatePageDTO.Band("<p>BOTTOM-{{order.billNo}}</p>");
        var samples = Map.of("shared", TemplatePageDTO.builder().build(),
            "custom", TemplatePageDTO.builder().header(customHeader).footer(customFooter).build(),
            "hidden", TemplatePageDTO.builder().header(hidden).footer(hidden).build(),
            "mixed", TemplatePageDTO.builder().header(hidden).footer(customFooter).build());
        String body = "<section>BODY-ONE</section><section>BODY-TWO</section>";
        for (var sample : samples.entrySet()) {
            var snapshot = TemplateSnapshotDTO.builder().pdfSource(FileFormat.HTML).page(sample.getValue())
                .sources(Map.of(FileFormat.HTML, body.getBytes(StandardCharsets.UTF_8))).build();
            for (var format : List.of(FileFormat.HTML, FileFormat.PDF)) {
                byte[] result = renderer.renderFormat(format, snapshot, model, new EnumMap<>(FileFormat.class));
                Files.write(Path.of(directory.toString(), sample.getKey() + "." + format.extension()), result);
            }
        }
    }

    @Test
    void shouldPrintEachHtmlTemplateWithItsOwnParagraphAndCellSpacing() throws Exception {
        Path directory = Path.of(System.getenv("PANOVA_EXPORT_ACCEPTANCE_DIR"));
        Files.createDirectories(directory);
        var converter = new GotenbergClient(System.getenv("PANOVA_PDF_CONVERSION_GOTENBERG_URL"), Duration.ofSeconds(60));
        var renderer = new TemplateRenderer(converter);
        String body = "<p>Order</p><table><tr><td><p>CellOne</p></td></tr><tr><td><p>CellTwo</p></td></tr></table>";
        var data = new HashMap<String, Object>(order(12L));
        data.put("brand", Map.of());
        var samples = Map.of("compact", "p:has(+ table) { margin-bottom: 1px; } td { padding: 2px 10px; }",
            "spacious", "p:has(+ table) { margin-bottom: 7px; } td { padding: 6px 10px; }");
        for (var sample : samples.entrySet()) {
            var snapshot = TemplateSnapshotDTO.builder()
                .sources(Map.of(FileFormat.HTML, body.getBytes(StandardCharsets.UTF_8))).pdfSource(FileFormat.HTML)
                .page(TemplatePageDTO.builder().paper("A4").customCss(sample.getValue() + " p { line-height: 20px; }")
                    .build()).build();
            for (var format : List.of(FileFormat.HTML, FileFormat.PDF)) {
                byte[] result = renderer.renderFormat(format, snapshot, data, new EnumMap<>(FileFormat.class));
                assertThat(result).isNotEmpty();
                Files.write(Path.of(directory.toString(), sample.getKey() + "." + format.extension()), result);
            }
        }
    }

    @Test
    void shouldPrintContractSectionsWithBoundedLogo() throws Exception {
        Path directory = Path.of(System.getenv("PANOVA_EXPORT_ACCEPTANCE_DIR"));
        Files.createDirectories(directory);
        var pdf = new GotenbergClient(System.getenv("PANOVA_PDF_CONVERSION_GOTENBERG_URL"), Duration.ofSeconds(60));
        var renderer = new TemplateRenderer(pdf);
        var source = new ClassPathResource("file-templates-test/sales-contract.docx").getContentAsByteArray();
        var model = new HashMap<String, Object>(order(12L));
        String image = "data:image/png;base64,"
            + "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jG+kAAAAASUVORK5CYII=";
        model.put("brand", Map.of("companyName", "样张贸易", "footer", "签收页脚", "logoDataUri", image));
        model.put("custom", Map.of("packingNote", "随箱附明细"));
        byte[] word = renderer.render(FileFormat.DOCX, source, model);
        Files.write(Path.of(directory.toString(), "contract-final.docx"), word);
        byte[] converted = pdf.convert(FileFormat.DOCX, word, Chars.EMPTY, Chars.EMPTY, null);
        Files.write(Path.of(directory.toString(), "contract-final.pdf"), converted);
    }

    /**
     * 执行一次批量导出，成品写到验收目录
     *
     * @param handler   任务处理器
     * @param files     文件服务替身，把成品写到验收目录
     * @param directory 验收目录
     * @param snapshot  固定的模板
     * @param formats   格式
     * @param outputMode 输出方式，列表模板为空
     * @return {@link Path} 成品
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private static Path run(ExportTaskHandler handler, SysFileService files, Path directory,
                            TemplateSnapshotDTO snapshot, List<FileFormat> formats, ExportOutputMode outputMode) {
        var payload = ExportTaskPayloadDTO.builder()
            .template(snapshot)
            .formats(formats)
            .recordIds(IDS)
            .maxBytes(50_000_000)
            .outputMode(outputMode)
            .locale("zh-CN")
            .timeZone("Asia/Taipei")
            .watermark(WatermarkDTO.builder().text("验收").layout(WatermarkLayout.CENTER).angle(45).build())
            .passwordCipher(outputMode == null ? null : "test-cipher")
            .build();
        var task = TaskExecutionDTO.builder().id(91L).ownerId(1L).payload(JsonUtils.toJson(payload)).build();
        String stem = String.join(Chars.HYPHEN, String.valueOf(outputMode),
            String.join(Chars.HYPHEN, formats.stream().map(Enum::name).toList()));
        String extension = outputMode == ExportOutputMode.EACH ? "zip" : formats.getFirst().extension();
        Path result = Path.of(directory.toString(), stem + Chars.DOT + extension);
        when(files.createTaskResult(eq(91L), anyString(), any(InputStream.class))).thenAnswer(call -> {
            Files.write(result, call.<InputStream>getArgument(2).readAllBytes());
            return SysFileVO.builder().id(91L).build();
        });
        var progress = mock(TaskProgress.class, CALLS_REAL_METHODS);
        assertThat(handler.handle(task, progress).resultFileId()).isEqualTo(91L);
        return result;
    }

    /**
     * 验收用的模板快照，PDF 由 DOCX 转换
     *
     * @param sources 各格式原件
     * @return {@link TemplateSnapshotDTO} 模板快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private static TemplateSnapshotDTO snapshot(Map<FileFormat, byte[]> sources) {
        return TemplateSnapshotDTO.builder()
            .businessModule("sales")
            .businessType("order")
            .code("packing-list")
            .versions(Map.of())
            .sources(sources)
            .pdfSource(FileFormat.DOCX)
            .brand(Map.of("companyName", "样张贸易", "footer", "签收页脚", "logoDataUri", Chars.EMPTY))
            .custom(Map.of("packingNote", "随箱附明细"))
            .build();
    }

    /**
     * 验收用的订单字段
     *
     * @param id 订单 ID
     * @return {@link Map} 订单字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private static Map<String, Object> order(long id) {
        return Map.of("order", Map.of("billNo", "SO-%02d".formatted(id), "orgName", "总部", "deptName", "销售部",
            "billType", "STANDARD", "amount", BigDecimal.valueOf(id, 2), "status", "DRAFT", "remark", "中文验收"));
    }
}
