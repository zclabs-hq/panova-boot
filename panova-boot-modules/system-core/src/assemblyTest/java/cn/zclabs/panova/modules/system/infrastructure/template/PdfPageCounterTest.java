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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.Deflater;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 纯 Java PDF 页数统计单元测试，覆盖常规页面树、倒序键、对象流及测试桩兜底逻辑
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class PdfPageCounterTest {

    @Test
    void countsStandardAndNestedPagesNodes() {
        byte[] singleTree = ("%PDF-1.7\n1 0 obj\n<< /Type /Pages /Kids [2 0 R] /Count 7 >>\nendobj\n%%EOF")
            .getBytes(StandardCharsets.ISO_8859_1);
        assertThat(PdfPageCounter.countPages(singleTree)).isEqualTo(7);

        byte[] reverseOrderTree = ("%PDF-1.7\n1 0 obj\n<< /Count 4 /Kids [2 0 R] /Type /Pages >>\nendobj\n%%EOF")
            .getBytes(StandardCharsets.ISO_8859_1);
        assertThat(PdfPageCounter.countPages(reverseOrderTree)).isEqualTo(4);

        byte[] multiLevelTree = ("%PDF-1.7\n"
            + "1 0 obj\n<< /Type /Pages /Kids [2 0 R 3 0 R] /Count 15 >>\nendobj\n"
            + "2 0 obj\n<< /Type /Pages /Kids [4 0 R] /Count 5 >>\nendobj\n%%EOF")
            .getBytes(StandardCharsets.ISO_8859_1);
        assertThat(PdfPageCounter.countPages(multiLevelTree)).isEqualTo(15);
    }

    @Test
    void countsPagesInsideCompressedObjectStream() throws Exception {
        byte[] objectStreamBody = "10 0 obj << /Type /Pages /Kids [11 0 R] /Count 12 >> endobj"
            .getBytes(StandardCharsets.ISO_8859_1);
        byte[] compressed = deflate(objectStreamBody);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("%PDF-1.5\n5 0 obj\n<< /Type /ObjStm /Filter /FlateDecode /Length ".getBytes(StandardCharsets.ISO_8859_1));
        out.write(Integer.toString(compressed.length).getBytes(StandardCharsets.ISO_8859_1));
        out.write(" >>\nstream\n".getBytes(StandardCharsets.ISO_8859_1));
        out.write(compressed);
        out.write("\nendstream\nendobj\n%%EOF".getBytes(StandardCharsets.ISO_8859_1));

        assertThat(PdfPageCounter.countPages(out.toByteArray())).isEqualTo(12);
    }

    @Test
    void fallsBackToIndividualPagesOrStubMinimum(@TempDir Path tempDir) throws Exception {
        byte[] singlePagesOnly = ("%PDF-1.4\n"
            + "2 0 obj << /Type /Page /MediaBox [0 0 595 842] >> endobj\n"
            + "3 0 obj << /Type /Page /MediaBox [0 0 595 842] >> endobj\n%%EOF")
            .getBytes(StandardCharsets.ISO_8859_1);
        assertThat(PdfPageCounter.countPages(singlePagesOnly)).isEqualTo(2);

        Path stubPath = Path.of(tempDir.toString(), "stub.pdf");
        Files.write(stubPath, "%PDF-1.4\nstub-body".getBytes(StandardCharsets.ISO_8859_1));
        assertThat(PdfPageCounter.countPages(stubPath)).isEqualTo(1);
        assertThat(PdfPageCounter.countPages("not-a-pdf".getBytes(StandardCharsets.UTF_8))).isZero();
    }

    /**
     * 用 Flate 压缩数据，模拟 PDF 对象流
     *
     * @param input 原始字节
     * @return {@code byte[]} 经 zlib 压缩的字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static byte[] deflate(byte[] input) {
        Deflater deflater = new Deflater();
        deflater.setInput(input);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        while (!deflater.finished()) {
            int n = deflater.deflate(buf);
            out.write(buf, 0, n);
        }
        deflater.end();
        return out.toByteArray();
    }
}
