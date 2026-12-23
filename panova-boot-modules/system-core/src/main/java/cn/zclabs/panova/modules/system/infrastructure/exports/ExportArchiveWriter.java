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

import cn.zclabs.panova.common.util.FileNameUtils;
import cn.zclabs.panova.modules.system.infrastructure.template.TemplateRenderer;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 批量导出单据时逐个写入 ZIP，按文件数或预计压缩包大小分包
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public final class ExportArchiveWriter implements Closeable {

    /**
     * 每个 ZIP 条目为文件头和中央目录预留的字节数
     */
    private static final long ZIP_ENTRY_OVERHEAD_BYTES = 128L;

    /**
     * 试压缩时使用的缓冲区大小
     */
    private static final int DEFLATE_BUFFER_SIZE = 4096;

    /**
     * 临时输出目录
     */
    private final Path directory;

    /**
     * 不含扩展名的压缩包名称
     */
    private final String baseName;

    /**
     * 单个压缩包允许写入的最大条目数
     */
    private final int maxFilesPerPart;

    /**
     * 单个压缩包允许写入的最大字节数
     */
    private final long maxBytesPerPart;

    /**
     * 已写完的分包记录
     */
    private final List<PartState> closedParts = new ArrayList<>();

    /**
     * 当前正在写入的分包状态
     */
    private ActivePart activePart;

    /**
     * 已创建的分包数，用作分包序号，首包为 1
     */
    private int partCounter;

    /**
     * 创建流式 ZIP 分包写入器
     *
     * @param directory       临时工作目录
     * @param name            模板名称，可为空
     * @param fallback        名称为空时的回退编码
     * @param maxFilesPerPart 单包最大条目数（须大于 0）
     * @param maxBytesPerPart 单包最大字节数（须大于 0）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public ExportArchiveWriter(Path directory, String name, String fallback, int maxFilesPerPart, long maxBytesPerPart) {
        if (maxFilesPerPart <= 0 || maxBytesPerPart <= 0) {
            throw new IllegalArgumentException("ZIP 分包上限必须为正数: files=%d, bytes=%d"
                .formatted(maxFilesPerPart, maxBytesPerPart));
        }
        this.directory = directory;
        this.baseName = FileNameUtils.stripSuffix(TemplateRenderer.productName(name, fallback, "zip"), ".zip");
        this.maxFilesPerPart = maxFilesPerPart;
        this.maxBytesPerPart = maxBytesPerPart;
    }

    /**
     * 写入一份单据文件，当前包的文件数或预计大小超限时另建分包
     *
     * @param entryName        ZIP 内相对文件名
     * @param content          文件字节内容
     * @param documentSequence 单据在本次导出中的序号，从 1 开始，用于统计每个分包的单据范围
     * @throws IOException 写入临时分包失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public void addEntry(String entryName, byte[] content, int documentSequence) throws IOException {
        if (activePart == null) {
            openNextPart();
        } else if (shouldRolloverBefore(content)) {
            closeActivePart();
            openNextPart();
        }

        activePart.zipOut.putNextEntry(new ZipEntry(entryName));
        activePart.zipOut.write(content);
        activePart.zipOut.closeEntry();
        activePart.zipOut.flush();
        activePart.recordEntry(documentSequence);
    }

    /**
     * 关闭最后一个压缩包并按顺序命名，只有一个包时文件名不加序号
     *
     * @return {@link List} 有序的成品 ZIP 分包列表
     * @throws IOException 封包或重命名失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public List<ArchivePart> finish() throws IOException {
        closeActivePart();
        if (closedParts.isEmpty()) {
            return List.of();
        }

        int totalParts = closedParts.size();
        if (totalParts == 1) {
            PartState only = closedParts.getFirst();
            Path target = Path.of(directory.toString(), baseName + ".zip");
            if (!only.tempPath.equals(target)) {
                Files.move(only.tempPath, target);
            }
            return List.of(new ArchivePart(target, target.getFileName().toString(), Files.size(target), null));
        }

        int width = Math.max(2, String.valueOf(totalParts).length());
        String partPattern = "%s_%0" + width + "d.zip";
        List<ArchivePart> result = new ArrayList<>(totalParts);
        for (int index = 0; index < totalParts; index++) {
            PartState part = closedParts.get(index);
            String finalName = partPattern.formatted(baseName, index + 1);
            Path target = Path.of(directory.toString(), finalName);
            Files.move(part.tempPath, target);
            String range = part.firstDocSeq > 0 ? "%d-%d".formatted(part.firstDocSeq, part.lastDocSeq) : null;
            result.add(new ArchivePart(target, finalName, Files.size(target), range));
        }
        return List.copyOf(result);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public void close() throws IOException {
        if (activePart != null) {
            activePart.zipOut.close();
            activePart = null;
        }
    }

    /**
     * 首个文件直接写入空包，后续文件按条目数和预计压缩后的大小决定是否另开一包
     *
     * @param content 待写入的文件字节
     * @return {@code boolean} 需要新建分包时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private boolean shouldRolloverBefore(byte[] content) {
        if (activePart.entryCount == 0) {
            return false;
        }
        if (activePart.entryCount >= maxFilesPerPart) {
            return true;
        }
        long currentBytes = activePart.countingOut.bytesWritten();
        if (currentBytes >= maxBytesPerPart) {
            return true;
        }
        // 先按原始大小估算，可能超限时再试压缩，避免 HTML 等文件过早分包
        if (currentBytes + content.length + ZIP_ENTRY_OVERHEAD_BYTES <= maxBytesPerPart) {
            return false;
        }
        long compressedSize = measureCompressedSize(content);
        return currentBytes + compressedSize + ZIP_ENTRY_OVERHEAD_BYTES > maxBytesPerPart;
    }

    /**
     * 打开新的临时 ZIP 分包输出流
     *
     * @throws IOException 文件创建失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void openNextPart() throws IOException {
        partCounter++;
        Path tempPath = Path.of(directory.toString(), ".part-%d.zip.tmp".formatted(partCounter));
        CountingOutputStream countingOut = new CountingOutputStream(new BufferedOutputStream(Files.newOutputStream(tempPath)));
        ZipOutputStream zipOut = new ZipOutputStream(countingOut);
        activePart = new ActivePart(tempPath, countingOut, zipOut);
    }

    /**
     * 关闭当前分包并写完 ZIP 中央目录
     *
     * @throws IOException 关闭流失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void closeActivePart() throws IOException {
        if (activePart == null) {
            return;
        }
        activePart.zipOut.close();
        closedParts.add(new PartState(activePart.tempPath, activePart.firstDocSeq, activePart.lastDocSeq));
        activePart = null;
    }

    /**
     * 试算单个文件经 Deflate 压缩后的大小，判断当前分包能否容纳
     *
     * @param content 原始内容
     * @return {@code long} 压缩后字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static long measureCompressedSize(byte[] content) {
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        try {
            deflater.setInput(content);
            deflater.finish();
            byte[] buffer = new byte[DEFLATE_BUFFER_SIZE];
            long total = 0L;
            while (!deflater.finished()) {
                total += deflater.deflate(buffer);
            }
            return total;
        } finally {
            deflater.end();
        }
    }

    /**
     * 单个压缩包的文件信息和单据范围
     *
     * @param path  临时文件完整路径
     * @param name  成品压缩包名称
     * @param size  压缩包实际字节数
     * @param range 本包内单据序号区间（如 1-1000），单包时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public record ArchivePart(Path path, String name, long size, String range) {
    }

    /**
     * 已写完的分包信息
     *
     * @param tempPath    临时分包文件路径
     * @param firstDocSeq 第一张单据的序号
     * @param lastDocSeq  最后一张单据的序号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record PartState(Path tempPath, int firstDocSeq, int lastDocSeq) {
    }

    /**
     * 当前正在写入的压缩包
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static final class ActivePart {

        /**
         * 临时分包文件路径
         */
        private final Path tempPath;

        /**
         * 统计已写入字节数的输出流
         */
        private final CountingOutputStream countingOut;

        /**
         * ZIP 输出流
         */
        private final ZipOutputStream zipOut;

        /**
         * 当前包内条目数
         */
        private int entryCount;

        /**
         * 本包内第一张单据的序号
         */
        private int firstDocSeq;

        /**
         * 本包内最后一张单据的序号
         */
        private int lastDocSeq;

        /**
         * 初始化当前分包
         *
         * @param tempPath    临时分包文件路径
         * @param countingOut 字节计数流
         * @param zipOut      ZIP 输出流
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        private ActivePart(Path tempPath, CountingOutputStream countingOut, ZipOutputStream zipOut) {
            this.tempPath = tempPath;
            this.countingOut = countingOut;
            this.zipOut = zipOut;
        }

        /**
         * 每写入一个文件，更新包内的文件数和单据序号范围
         *
         * @param documentSequence 单据序号
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        private void recordEntry(int documentSequence) {
            entryCount++;
            if (firstDocSeq == 0) {
                firstDocSeq = documentSequence;
            }
            lastDocSeq = Math.max(lastDocSeq, documentSequence);
        }
    }

    /**
     * 统计累计写入字节数的输出流
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static final class CountingOutputStream extends FilterOutputStream {

        /**
         * 已累计写入的字节数
         */
        private long count;

        /**
         * 构造计数输出流
         *
         * @param out 底层输出流
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        private CountingOutputStream(OutputStream out) {
            super(out);
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        @Override
        public void write(int b) throws IOException {
            out.write(b);
            count++;
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            count += len;
        }

        /**
         * 返回已写入的累计字节数
         *
         * @return {@code long} 累计字节数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        private long bytesWritten() {
            return count;
        }
    }
}
