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

package cn.zclabs.panova.modules.system.infrastructure.exports;

import cn.zclabs.panova.modules.system.infrastructure.exports.ExportArchiveWriter.ArchivePart;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 {@link ExportArchiveWriter} 在文件数或预计压缩包大小达到上限时另开分包
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class ExportArchiveWriterTest {

    @Test
    void createsSingleZipWithNullRangeWhenWithinLimits(@TempDir Path tempDir) throws Exception {
        List<ArchivePart> parts;
        try (var writer = new ExportArchiveWriter(tempDir, "销售订单", "order", 10, 1024 * 1024L)) {
            writer.addEntry("001-SO-01.pdf", "doc-1".getBytes(StandardCharsets.UTF_8), 1);
            writer.addEntry("002-SO-02.pdf", "doc-2".getBytes(StandardCharsets.UTF_8), 2);
            parts = writer.finish();
        }

        assertThat(parts).hasSize(1);
        assertThat(parts.getFirst().name()).isEqualTo("销售订单.zip");
        assertThat(parts.getFirst().range()).isNull();
        try (ZipFile zip = new ZipFile(parts.getFirst().path().toFile())) {
            assertThat(zip.stream().map(ZipEntry::getName)).containsExactly("001-SO-01.pdf", "002-SO-02.pdf");
        }
    }

    @Test
    void rollsOverByMaxFilesLimitWithSequenceRanges(@TempDir Path tempDir) throws Exception {
        List<ArchivePart> parts;
        try (var writer = new ExportArchiveWriter(tempDir, "", "order-export", 2, 10 * 1024 * 1024L)) {
            for (int i = 1; i <= 5; i++) {
                writer.addEntry("%03d-SO-%02d.pdf".formatted(i, i), ("content-" + i).getBytes(StandardCharsets.UTF_8), i);
            }
            parts = writer.finish();
        }

        assertThat(parts).hasSize(3);
        assertThat(parts).extracting(ArchivePart::name)
            .containsExactly("order-export_01.zip", "order-export_02.zip", "order-export_03.zip");
        assertThat(parts).extracting(ArchivePart::range)
            .containsExactly("1-2", "3-4", "5-5");

        List<String> allEntries = new ArrayList<>();
        for (ArchivePart part : parts) {
            try (ZipFile zip = new ZipFile(part.path().toFile())) {
                List<String> names = zip.stream().map(ZipEntry::getName).toList();
                assertThat(names.size()).isLessThanOrEqualTo(2);
                allEntries.addAll(names);
            }
        }
        assertThat(allEntries).containsExactly(
            "001-SO-01.pdf", "002-SO-02.pdf", "003-SO-03.pdf", "004-SO-04.pdf", "005-SO-05.pdf");
    }

    @Test
    void rollsOverByMaxBytesLimitWithoutSplittingInsideSingleLargeEntry(@TempDir Path tempDir) throws Exception {
        Random random = new Random(42L);
        byte[] blobA = new byte[1_800];
        byte[] blobB = new byte[1_800];
        byte[] blobC = new byte[1_800];
        random.nextBytes(blobA);
        random.nextBytes(blobB);
        random.nextBytes(blobC);

        // 每个压缩包上限为 2500 字节，两个各占 1800 字节且无法压缩的文件需要分包
        List<ArchivePart> parts;
        try (var writer = new ExportArchiveWriter(tempDir, "分包测试", "fallback", 100, 2_500L)) {
            writer.addEntry("001-A.bin", blobA, 1);
            writer.addEntry("002-B.bin", blobB, 2);
            writer.addEntry("003-C.bin", blobC, 3);
            parts = writer.finish();
        }

        assertThat(parts).hasSize(3);
        assertThat(parts).allSatisfy(part -> assertThat(part.size()).isLessThanOrEqualTo(2_500L));
        assertThat(parts).extracting(ArchivePart::range).containsExactly("1-1", "2-2", "3-3");
    }
}
