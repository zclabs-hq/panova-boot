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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * 读取 PDF 页面树统计页数，同时检查使用 FlateDecode 压缩的对象流
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public final class PdfPageCounter {

    /**
     * PDF 文件头标识
     */
    private static final String PDF_HEADER = "%PDF-";

    /**
     * 对象流解压后的大小上限，防止异常输入耗尽内存
     */
    private static final int MAX_DECOMPRESSED_BYTES = 16 * 1024 * 1024;

    /**
     * 每次解压读取的字节数
     */
    private static final int INFLATE_BUFFER_SIZE = 8192;

    /**
     * PDF 字典中的类型字段（页面树节点或单页）
     */
    private static final Pattern PAGES_TYPE = Pattern.compile("/Type\\s*/Pages\\b");

    /**
     * PDF 单页字典标记
     */
    private static final Pattern SINGLE_PAGE_TYPE = Pattern.compile("/Type\\s*/Page\\b(?![sS])");

    /**
     * 页面树节点里的页数声明
     */
    private static final Pattern PAGES_COUNT = Pattern.compile("/Count\\s+(\\d+)");

    /**
     * 压缩对象流标记
     */
    private static final Pattern OBJ_STREAM_TYPE = Pattern.compile("/Type\\s*/ObjStm\\b");

    /**
     * Flate 压缩过滤标记
     */
    private static final Pattern FLATE_FILTER = Pattern.compile("/Filter\\s*(?:\\[[^\\]]*)?/FlateDecode\\b");

    /**
     * 流起始关键词与随后的换行
     */
    private static final Pattern STREAM_START = Pattern.compile("stream\\r?\\n");

    /**
     * 流结束关键词
     */
    private static final Pattern STREAM_END = Pattern.compile("endstream");

    /**
     * 禁止实例化工具类
     */
    private PdfPageCounter() {
    }

    /**
     * 统计指定 PDF 文件的页数
     *
     * @param path PDF 文件路径
     * @return {@code int} 页数，非 PDF 输入返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static int countPages(Path path) {
        if (path == null) {
            return 0;
        }
        try {
            return countPages(Files.readAllBytes(path));
        } catch (IOException ex) {
            throw new IllegalStateException("无法读取 PDF 文件: %s".formatted(path), ex);
        }
    }

    /**
     * 统计 PDF 字节内容的页数
     *
     * @param pdf PDF 文件字节
     * @return {@code int} 页数，非 PDF 输入返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static int countPages(byte[] pdf) {
        if (pdf == null || pdf.length < PDF_HEADER.length()) {
            return 0;
        }
        String content = new String(pdf, StandardCharsets.ISO_8859_1);
        if (!content.startsWith(PDF_HEADER)) {
            return 0;
        }

        ScanStats stats = new ScanStats();
        scanSegment(content, stats);
        scanObjectStreams(pdf, content, stats);

        if (stats.hasPagesCount) {
            return stats.maxPagesCount;
        }
        if (stats.singlePageCount > 0) {
            return stats.singlePageCount;
        }
        // 文件头有效但未找到页数或单页标记时按 1 页计
        return 1;
    }

    /**
     * 解压 PDF 对象流，在解压内容中查找页面树字典
     *
     * @param rawBytes 原始 PDF 字节
     * @param content  以 ISO-8859-1 映射的文本视图
     * @param stats    累计统计结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void scanObjectStreams(byte[] rawBytes, String content, ScanStats stats) {
        Matcher startMatcher = STREAM_START.matcher(content);
        Matcher endMatcher = STREAM_END.matcher(content);
        int cursor = 0;
        while (startMatcher.find(cursor)) {
            int dataStart = startMatcher.end();
            if (!endMatcher.find(dataStart)) {
                break;
            }
            int dataEnd = endMatcher.start();
            // 检查 stream 前的对象字典，只处理标为 /ObjStm 的流
            int headerStart = Math.max(0, startMatcher.start() - 512);
            String header = content.substring(headerStart, startMatcher.start());
            if (OBJ_STREAM_TYPE.matcher(header).find()) {
                byte[] streamBytes = sliceStreamBytes(rawBytes, dataStart, dataEnd);
                byte[] decoded = FLATE_FILTER.matcher(header).find() ? inflate(streamBytes) : streamBytes;
                if (decoded != null && decoded.length > 0) {
                    scanSegment(new String(decoded, StandardCharsets.ISO_8859_1), stats);
                }
            }
            cursor = endMatcher.end();
        }
    }

    /**
     * 查找 PDF 中由 {@code << ... >>} 包围的完整字典并统计页数
     *
     * @param text  待扫描文本
     * @param stats 累计统计结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void scanSegment(String text, ScanStats stats) {
        int index = 0;
        int length = text.length();
        while (index < length) {
            int open = text.indexOf("<<", index);
            if (open < 0) {
                break;
            }
            // 找不到与起始标记匹配的字典结尾时停止扫描
            if (open + 2 <= length) {
                int end = findBalancedDictEnd(text, open);
                if (end < 0) {
                    break;
                }
                String dict = text.substring(open, end);
                inspectDictionary(dict, stats);
                index = end;
            } else {
                break;
            }
        }
    }

    /**
     * 检查单个字典是否为 {@code /Pages} 或 {@code /Page} 节点并更新计数
     *
     * @param dict  由 {@code << ... >>} 包围的完整字典文本
     * @param stats 累计统计结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void inspectDictionary(String dict, ScanStats stats) {
        if (PAGES_TYPE.matcher(dict).find()) {
            Matcher countMatcher = PAGES_COUNT.matcher(dict);
            if (countMatcher.find()) {
                try {
                    int count = Integer.parseInt(countMatcher.group(1));
                    stats.hasPagesCount = true;
                    stats.maxPagesCount = Math.max(stats.maxPagesCount, count);
                } catch (NumberFormatException ignored) {
                    // 忽略超出范围或无法解析的页数，继续检查其他节点
                }
            }
        } else if (SINGLE_PAGE_TYPE.matcher(dict).find()) {
            stats.singlePageCount++;
        }
    }

    /**
     * 从 {@code open} 处的 {@code <<} 开始查找匹配的闭合 {@code >>}
     *
     * @param text 文本
     * @param open 起始下标
     * @return {@code int} 闭合 {@code >>} 之后的下标，找不到返回 -1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static int findBalancedDictEnd(String text, int open) {
        int depth = 0;
        int length = text.length();
        int i = open;
        while (i + 1 < length) {
            char first = text.charAt(i);
            char second = text.charAt(i + 1);
            if (first == '<' && second == '<') {
                depth++;
                i += 2;
                continue;
            }
            if (first == '>' && second == '>') {
                depth--;
                i += 2;
                if (depth == 0) {
                    return i;
                }
                continue;
            }
            i++;
        }
        return -1;
    }

    /**
     * 截取流数据，去掉 {@code endstream} 前的换行符
     *
     * @param raw   PDF 原始字节
     * @param start 流起始下标
     * @param end   {@code endstream} 起始下标
     * @return {@code byte[]} 流数据切片
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static byte[] sliceStreamBytes(byte[] raw, int start, int end) {
        int actualEnd = end;
        while (actualEnd > start && (raw[actualEnd - 1] == '\n' || raw[actualEnd - 1] == '\r')) {
            actualEnd--;
        }
        int length = Math.max(0, actualEnd - start);
        byte[] result = new byte[length];
        System.arraycopy(raw, start, result, 0, length);
        return result;
    }

    /**
     * 解压 FlateDecode 对象流，数据损坏或解压大小超限时返回空数组
     *
     * @param compressed 压缩字节
     * @return {@code byte[]} 解压后的文本字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static byte[] inflate(byte[] compressed) {
        Inflater inflater = new Inflater();
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            inflater.setInput(compressed);
            byte[] buffer = new byte[INFLATE_BUFFER_SIZE];
            while (!inflater.finished()) {
                int count = inflater.inflate(buffer);
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) {
                        break;
                    }
                    continue;
                }
                if (output.size() + count > MAX_DECOMPRESSED_BYTES) {
                    return new byte[0];
                }
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } catch (DataFormatException | IOException ignored) {
            return new byte[0];
        } finally {
            inflater.end();
        }
    }

    /**
     * PDF 页数统计结果
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static final class ScanStats {

        /**
         * 是否出现过带计数的页面树节点
         */
        private boolean hasPagesCount;

        /**
         * 页面树节点中最大的页数，根节点通常记录整份文档的页数
         */
        private int maxPagesCount;

        /**
         * 未找到页面树总页数时，改用单页字典的数量
         */
        private int singlePageCount;
    }
}
