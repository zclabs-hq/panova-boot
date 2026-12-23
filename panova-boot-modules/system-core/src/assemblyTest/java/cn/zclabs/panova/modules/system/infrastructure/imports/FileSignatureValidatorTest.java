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

package cn.zclabs.panova.modules.system.infrastructure.imports;

import cn.zclabs.panova.common.exception.BizException;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link FileSignatureValidator} 单元测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@DisplayName("文件签名校验测试")
class FileSignatureValidatorTest {

    /**
     * 被测签名校验器实例
     */
    private final FileSignatureValidator validator = new FileSignatureValidator();

    @Test
    @DisplayName("合法 XLSX 文件通过校验")
    void shouldAcceptValidXlsx() throws IOException {
        byte[] xlsxBytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            workbook.createSheet("Sheet1").createRow(0).createCell(0).setCellValue("Header");
            workbook.write(out);
            xlsxBytes = out.toByteArray();
        }
        validator.validate("orders.xlsx", "xlsx", xlsxBytes);
    }

    @Test
    @DisplayName("按 DOCX 校验时通过，改用 XLSX 扩展名后校验失败")
    void shouldDistinguishDocxFromXlsx() throws IOException {
        byte[] docxBytes = zipEntries(new EntrySpec(
            "[Content_Types].xml",
            """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Override PartName="/word/document.xml"
                    ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                </Types>
                """.getBytes(StandardCharsets.UTF_8)
        ));

        validator.validate("contract.docx", "docx", docxBytes);

        assertThatThrownBy(() -> validator.validate("disguised.xlsx", "xlsx", docxBytes))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "import.signature.invalid");
    }

    @Test
    @DisplayName("拒绝将纯文本或 PNG 文件当作 XLSX 上传")
    void shouldRejectNonZipAsXlsx() {
        byte[] plainText = "a,b,c\n1,2,3\n".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> validator.validate("plain.xlsx", "xlsx", plainText))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "import.signature.invalid");

        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        assertThatThrownBy(() -> validator.validate("img.xlsx", "xlsx", pngBytes))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "import.signature.invalid");
    }

    @Test
    @DisplayName("拒绝 ContentTypes 中含 DOCTYPE 的 OOXML 文件")
    void shouldRejectXxeInContentTypes() throws IOException {
        byte[] maliciousXlsx = zipEntries(new EntrySpec(
            "[Content_Types].xml",
            """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE Types [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Override PartName="/xl/workbook.xml"
                    ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                </Types>
                """.getBytes(StandardCharsets.UTF_8)
        ));

        assertThatThrownBy(() -> validator.validate("xxe.xlsx", "xlsx", maliciousXlsx))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "import.signature.invalid");
    }

    @Test
    @DisplayName("接受 UTF-8（可带 BOM）和 GB18030 编码的 CSV，允许数据行以 BM 或 MZ 开头")
    void shouldAcceptValidCsvCharsets() {
        validator.validate("utf8.csv", "csv", "单据号,客户\nBM01,张三\nMZ-02,李四\n".getBytes(StandardCharsets.UTF_8));

        byte[] bomPrefix = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] body = "orderNo,amount\nSO-1,99.50\n".getBytes(StandardCharsets.UTF_8);
        byte[] bomCsv = new byte[bomPrefix.length + body.length];
        System.arraycopy(bomPrefix, 0, bomCsv, 0, bomPrefix.length);
        System.arraycopy(body, 0, bomCsv, bomPrefix.length, body.length);
        validator.validate("utf8-bom.csv", "csv", bomCsv);

        byte[] gbCsv = "单据类型,备注\r\n标准订单,中文测试\r\n".getBytes(Charset.forName("GB18030"));
        validator.validate("gbk.csv", "csv", gbCsv);
    }

    @Test
    @DisplayName("拒绝将二进制文件或空文件当作 CSV 上传")
    void shouldRejectBinaryAndEmptyAsCsv() throws IOException {
        byte[] empty = new byte[0];
        assertThatThrownBy(() -> validator.validate("empty.csv", "csv", empty))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "import.signature.invalid");

        byte[] pdfStub = "%PDF-1.7\n1 0 obj\n".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> validator.validate("doc.csv", "csv", pdfStub))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "import.signature.invalid");

        byte[] controlBytes = new byte[]{'a', ',', 'b', 0x00, 'c'};
        assertThatThrownBy(() -> validator.validate("bin.csv", "csv", controlBytes))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "import.signature.invalid");

        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            workbook.createSheet("S").createRow(0).createCell(0).setCellValue("X");
            workbook.write(out);
            assertThatThrownBy(() -> validator.validate("renamed.csv", "csv", out.toByteArray()))
                .isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("messageKey", "import.signature.invalid");
        }
    }

    @Test
    @DisplayName("按文件签名区分 PDF、PNG、XLS 和 ZIP，拒绝格式不匹配的文件")
    void shouldValidateCommonBinarySignatures() throws IOException {
        validator.validate("a.pdf", "pdf", "%PDF-1.4\n...".getBytes(StandardCharsets.US_ASCII));
        validator.validate("a.png", "png", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01});
        validator.validate("a.xls", "xls",
            new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1});
        validator.validate("a.zip", "zip", zipEntries(new EntrySpec("hello.txt", "hi".getBytes(StandardCharsets.UTF_8))));

        assertThatThrownBy(() -> validator.validate("fake.png", "png", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00}))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "import.signature.invalid");
    }

    @Test
    @DisplayName("ZIP 压缩比或解压后的大小超过上限时拒绝上传")
    void shouldBlockZipBombByRatioAndSize() throws IOException {
        byte[] twoMbZeros = new byte[2 * 1024 * 1024];
        byte[] bombXlsx = zipEntries(
            new EntrySpec(
                "[Content_Types].xml",
                """
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                      <Override PartName="/xl/workbook.xml"
                        ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                    </Types>
                    """.getBytes(StandardCharsets.UTF_8)
            ),
            new EntrySpec("xl/sheet1.xml", twoMbZeros)
        );

        // 2 MiB 全零数据的压缩比远高于默认上限 200 倍
        assertThatThrownBy(() -> validator.validate("bomb.xlsx", "xlsx", bombXlsx))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "import.signature.archive-exceeded");

        // 调低条目数上限以验证超限处理
        FileSignatureValidator strictEntries = new FileSignatureValidator(1, 1024 * 1024, 1024 * 1024, 200);
        byte[] multiEntry = zipEntries(
            new EntrySpec("a.txt", "1".getBytes(StandardCharsets.UTF_8)),
            new EntrySpec("b.txt", "2".getBytes(StandardCharsets.UTF_8))
        );
        assertThatThrownBy(() -> strictEntries.validate("many.zip", "zip", multiEntry))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "import.signature.archive-exceeded");
    }

    private byte[] zipEntries(EntrySpec... specs) throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            for (EntrySpec spec : specs) {
                zos.putNextEntry(new ZipEntry(spec.name()));
                zos.write(spec.data());
                zos.closeEntry();
            }
            zos.finish();
            return baos.toByteArray();
        }
    }

    /**
     * 测试用压缩条目定义
     *
     * @param name 条目名称
     * @param data 条目字节内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record EntrySpec(String name, byte[] data) {
    }
}
