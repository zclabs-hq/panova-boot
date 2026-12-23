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
import cn.zclabs.panova.common.util.Utf8Utils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.*;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 检查上传文件的内容是否与扩展名一致
 * <p>
 * 按文件头识别二进制格式，检查 OOXML 包中的 {@code [Content_Types].xml}，或校验纯文本编码
 * 读取 ZIP 时限制条目数、解压后的总大小和压缩比，避免压缩包耗尽资源
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Component
public class FileSignatureValidator {

    /**
     * 每次读取的缓冲区大小（字节）
     */
    private static final int BUFFER_SIZE = 8192;

    /**
     * 识别文件格式时最多读取的文件头字节数
     */
    private static final int HEADER_PEEK_BYTES = 16;

    /**
     * OOXML 文档 {@code [Content_Types].xml} 条目名
     */
    private static final String OOXML_CONTENT_TYPES_ENTRY = "[Content_Types].xml";

    /**
     * {@code [Content_Types].xml} 允许读取的最大字节数
     */
    private static final int MAX_CONTENT_TYPES_BYTES = 1024 * 1024;

    /**
     * 压缩包默认最大条目数
     */
    private static final int DEFAULT_MAX_ZIP_ENTRIES = 10_000;

    /**
     * 压缩包解压后的总大小上限，默认 256 MiB
     */
    private static final long DEFAULT_MAX_UNCOMPRESSED_BYTES = 256L * 1024 * 1024;

    /**
     * 开始检查压缩比时的解压字节数，默认 1 MiB
     */
    private static final long DEFAULT_RATIO_CHECK_THRESHOLD_BYTES = 1024L * 1024;

    /**
     * 默认允许的最大压缩比
     */
    private static final long DEFAULT_MAX_COMPRESSION_RATIO = 200L;

    /**
     * ZIP 文件头魔数
     */
    private static final byte[] ZIP_HEADER = {0x50, 0x4B, 0x03, 0x04};

    /**
     * 空 ZIP 文件尾魔数
     */
    private static final byte[] EMPTY_ZIP_HEADER = {0x50, 0x4B, 0x05, 0x06};

    /**
     * OOXML 扩展名对应的主内容类型声明
     */
    private static final Map<String, String> OOXML_CONTENT_TYPES = Map.of(
        "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml",
        "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml",
        "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"
    );

    /**
     * 纯文本格式白名单
     */
    private static final Set<String> PLAIN_TEXT_EXTENSIONS = Set.of(
        "csv", "tsv", "txt", "md", "json", "xml", "html", "htm", "yaml", "yml", "log", "properties"
    );

    /**
     * 识别伪装成纯文本的二进制文件所用的文件头特征
     */
    private static final List<byte[]> BINARY_MAGIC_BLACKLIST = List.of(
        new byte[]{0x50, 0x4B, 0x03, 0x04},
        new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1},
        new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A},
        new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
        new byte[]{0x47, 0x49, 0x46, 0x38, 0x37, 0x61},
        new byte[]{0x47, 0x49, 0x46, 0x38, 0x39, 0x61},
        new byte[]{0x25, 0x50, 0x44, 0x46, 0x2D, 0x31, 0x2E},
        new byte[]{0x25, 0x50, 0x44, 0x46, 0x2D, 0x32, 0x2E},
        new byte[]{0x7F, 0x45, 0x4C, 0x46},
        new byte[]{0x1F, (byte) 0x8B},
        new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF, 0x27, 0x1C},
        new byte[]{0x52, 0x61, 0x72, 0x21, 0x1A, 0x07}
    );

    /**
     * 常见二进制文件的魔数表
     */
    private static final Map<String, List<SignatureRule>> BINARY_SIGNATURES = buildBinarySignatures();

    /**
     * 检查非 UTF-8 中文文本时使用的 GB18030 字符集
     */
    private static final Charset GB18030 = Charset.forName("GB18030");

    /**
     * 压缩包允许的最大条目数
     */
    private final int maxZipEntries;

    /**
     * 压缩包允许的最大解压总字节数
     */
    private final long maxUncompressedBytes;

    /**
     * 开始检查压缩比时的解压字节数
     */
    private final long ratioCheckThresholdBytes;

    /**
     * 允许的最大压缩比
     */
    private final long maxCompressionRatio;

    /**
     * 使用默认安全阈值构造校验器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public FileSignatureValidator() {
        this(
            DEFAULT_MAX_ZIP_ENTRIES,
            DEFAULT_MAX_UNCOMPRESSED_BYTES,
            DEFAULT_RATIO_CHECK_THRESHOLD_BYTES,
            DEFAULT_MAX_COMPRESSION_RATIO
        );
    }

    /**
     * 按指定的解压限制创建校验器，便于测试边界条件
     *
     * @param maxZipEntries            最大条目数
     * @param maxUncompressedBytes     最大解压字节数
     * @param ratioCheckThresholdBytes 开始检查压缩比时的解压字节数
     * @param maxCompressionRatio      最大允许压缩比
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    FileSignatureValidator(int maxZipEntries, long maxUncompressedBytes,
                           long ratioCheckThresholdBytes, long maxCompressionRatio) {
        this.maxZipEntries = maxZipEntries;
        this.maxUncompressedBytes = maxUncompressedBytes;
        this.ratioCheckThresholdBytes = ratioCheckThresholdBytes;
        this.maxCompressionRatio = maxCompressionRatio;
    }

    /**
     * 校验字节数组内容是否与声明的文件扩展名一致
     *
     * @param fileName  原始文件名
     * @param extension 声明的文件扩展名
     * @param bytes     文件字节内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public void validate(String fileName, String extension, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }
        try (InputStream input = new ByteArrayInputStream(bytes)) {
            validate(fileName, extension, input);
        } catch (IOException ex) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }
    }

    /**
     * 校验输入流内容是否与声明的文件扩展名一致
     *
     * @param fileName  原始文件名
     * @param extension 声明的文件扩展名
     * @param input     文件输入流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public void validate(String fileName, String extension, InputStream input) {
        if (StringUtils.isBlank(extension) || null == input) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }
        String normalizedExt = extension.trim().toLowerCase(Locale.ROOT);
        if (OOXML_CONTENT_TYPES.containsKey(normalizedExt)) {
            validateOoxml(fileName, OOXML_CONTENT_TYPES.get(normalizedExt), input);
            return;
        }
        if ("zip".equals(normalizedExt)) {
            validateZip(fileName, input);
            return;
        }
        if (PLAIN_TEXT_EXTENSIONS.contains(normalizedExt)) {
            validatePlainText(fileName, input);
            return;
        }
        List<SignatureRule> rules = BINARY_SIGNATURES.get(normalizedExt);
        if (rules == null) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }
        validateBinaryMagic(fileName, rules, input);
    }

    /**
     * 检查 OOXML 文件的 ZIP 文件头和解压限制，并核对声明的文档类型
     *
     * @param fileName            原始文件名
     * @param expectedContentType 期望的主文档 ContentType
     * @param input               文件输入流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void validateOoxml(String fileName, String expectedContentType, InputStream input) {
        String contentTypesXml = scanZipArchive(fileName, input, false, true);
        if (StringUtils.isNotBlank(contentTypesXml)
            && containsOoxmlContentType(contentTypesXml, expectedContentType)) {
            return;
        }
        throw BizException.i18n("import.signature.invalid", fileName);
    }

    /**
     * 检查普通 ZIP 文件的文件头和解压限制
     *
     * @param fileName 原始文件名
     * @param input    文件输入流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void validateZip(String fileName, InputStream input) {
        scanZipArchive(fileName, input, true, false);
    }

    /**
     * 逐项读取 ZIP 并检查解压限制，按需提取 {@code [Content_Types].xml}
     *
     * @param fileName         原始文件名
     * @param input            文件输入流
     * @param allowEmptyZip    是否允许空 ZIP 归档头
     * @param readContentTypes 是否提取 {@code [Content_Types].xml}
     * @return {@link String} {@code [Content_Types].xml} 文本内容，未要求或不存在时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private String scanZipArchive(String fileName, InputStream input, boolean allowEmptyZip, boolean readContentTypes) {
        // 1. 检查 ZIP 文件头后将已读字节放回输入流，按参数决定是否接受空 ZIP
        CountingInputStream counting = new CountingInputStream(input);
        PushbackInputStream pushback = new PushbackInputStream(counting, HEADER_PEEK_BYTES);
        byte[] head = readUpTo(fileName, pushback, ZIP_HEADER.length);
        boolean isZipHead = matchesAt(head, head.length, 0, ZIP_HEADER);
        boolean isEmptyZipHead = allowEmptyZip && matchesAt(head, head.length, 0, EMPTY_ZIP_HEADER);
        if (!isZipHead && !isEmptyZipHead) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }
        try {
            pushback.unread(head);
        } catch (IOException ex) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }

        // 2. 逐项检查条目数、解压后的总大小和压缩比，按需读取内容类型声明
        byte[] buffer = new byte[BUFFER_SIZE];
        int entryCount = 0;
        long totalUncompressed = 0L;
        String contentTypesXml = null;

        try (ZipInputStream zip = new ZipInputStream(pushback, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > maxZipEntries) {
                    throw BizException.i18n("import.signature.archive-exceeded", fileName);
                }
                boolean captureContentTypes = readContentTypes && isContentTypesEntry(entry.getName());
                ByteArrayOutputStream captured = captureContentTypes ? new ByteArrayOutputStream() : null;

                int read;
                while ((read = zip.read(buffer)) != -1) {
                    totalUncompressed += read;
                    if (totalUncompressed > maxUncompressedBytes) {
                        throw BizException.i18n("import.signature.archive-exceeded", fileName);
                    }
                    if (totalUncompressed >= ratioCheckThresholdBytes) {
                        long compressed = Math.max(1L, counting.bytesRead());
                        if (totalUncompressed > compressed * maxCompressionRatio) {
                            throw BizException.i18n("import.signature.archive-exceeded", fileName);
                        }
                    }
                    if (captured != null) {
                        if (captured.size() + read > MAX_CONTENT_TYPES_BYTES) {
                            throw BizException.i18n("import.signature.archive-exceeded", fileName);
                        }
                        captured.write(buffer, 0, read);
                    }
                }
                if (captured != null) {
                    contentTypesXml = captured.toString(StandardCharsets.UTF_8);
                }
                zip.closeEntry();
            }
        } catch (BizException ex) {
            throw ex;
        } catch (IOException ex) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }

        if (!allowEmptyZip && entryCount == 0) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }
        return contentTypesXml;
    }

    /**
     * 安全解析 {@code [Content_Types].xml} 并检查是否包含期望的 OOXML 内容类型
     *
     * @param xml                 XML 文本
     * @param expectedContentType 期望的 ContentType 字符串
     * @return {@code boolean} 类型匹配时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean containsOoxmlContentType(String xml, String expectedContentType) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setNamespaceAware(true);

            Document doc = factory.newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            Element root = doc.getDocumentElement();
            if (root == null) {
                return false;
            }
            return matchesContentTypeElements(root.getElementsByTagName("*"), expectedContentType);
        } catch (Exception ex) {
            return false;
        }
    }

    /**
     * 遍历 {@code [Content_Types].xml} 节点检查 {@code ContentType} 属性
     *
     * @param nodes               元素节点列表
     * @param expectedContentType 期望的 ContentType
     * @return {@code boolean} 存在匹配元素时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean matchesContentTypeElements(NodeList nodes, String expectedContentType) {
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element element) {
                String contentType = element.getAttribute("ContentType");
                if (expectedContentType.equalsIgnoreCase(contentType.trim())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 校验 CSV 等纯文本文件，只接受 UTF-8 或 GB18030 编码，拒绝二进制文件头和异常控制字符
     *
     * @param fileName 原始文件名
     * @param input    文件输入流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void validatePlainText(String fileName, InputStream input) {
        // 1. 分块读取文本样本，检查二进制文件头和异常控制字符
        byte[] buffer = new byte[BUFFER_SIZE];
        ByteArrayOutputStream collected = new ByteArrayOutputStream();
        boolean sawBytes = false;
        try {
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (read == 0) {
                    continue;
                }
                if (!sawBytes) {
                    sawBytes = true;
                    if (startsWithBlacklistedBinary(buffer, read)) {
                        throw BizException.i18n("import.signature.invalid", fileName);
                    }
                }
                assertNoControlBytes(fileName, buffer, read);
                if (collected.size() < DEFAULT_RATIO_CHECK_THRESHOLD_BYTES) {
                    int remaining = (int) (DEFAULT_RATIO_CHECK_THRESHOLD_BYTES - collected.size());
                    collected.write(buffer, 0, Math.min(read, remaining));
                }
            }
        } catch (BizException ex) {
            throw ex;
        } catch (IOException ex) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }

        // 2. 跳过 UTF-8 BOM，确认样本非空且能按 UTF-8 或 GB18030 解码
        if (!sawBytes) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }
        byte[] sample = collected.toByteArray();
        if (startsWithBlacklistedBinary(sample, sample.length)) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }
        int bomOffset = Utf8Utils.hasBom(sample) ? Utf8Utils.BOM_LENGTH : 0;
        if (sample.length == bomOffset) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }
        boolean fullStreamSampled = sample.length < DEFAULT_RATIO_CHECK_THRESHOLD_BYTES;
        if (isDecodableAs(sample, bomOffset, StandardCharsets.UTF_8, fullStreamSampled)
            || isDecodableAs(sample, bomOffset, GB18030, fullStreamSampled)) {
            return;
        }
        throw BizException.i18n("import.signature.invalid", fileName);
    }

    /**
     * 校验普通二进制格式的魔数前缀
     *
     * @param fileName 原始文件名
     * @param rules    允许匹配的签名规则列表
     * @param input    文件输入流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void validateBinaryMagic(String fileName, List<SignatureRule> rules, InputStream input) {
        int maxHeaderLength = rules.stream()
            .mapToInt(rule -> rule.offset() + rule.magic().length)
            .max()
            .orElse(HEADER_PEEK_BYTES);
        byte[] header = readUpTo(fileName, input, maxHeaderLength);
        boolean matched = rules.stream().anyMatch(rule -> matchesRule(header, header.length, rule));
        if (!matched) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }
    }

    /**
     * 读取指定长度的文件头字节
     *
     * @param fileName 原始文件名
     * @param input    输入流
     * @param maxBytes 最多读取字节数
     * @return {@code byte[]} 实际读取到的文件头字节数组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static byte[] readUpTo(String fileName, InputStream input, int maxBytes) {
        byte[] target = new byte[maxBytes];
        int totalRead = 0;
        try {
            while (totalRead < maxBytes) {
                int read = input.read(target, totalRead, maxBytes - totalRead);
                if (read == -1) {
                    break;
                }
                totalRead += read;
            }
        } catch (IOException ex) {
            throw BizException.i18n("import.signature.invalid", fileName);
        }
        if (totalRead == maxBytes) {
            return target;
        }
        byte[] exact = new byte[totalRead];
        System.arraycopy(target, 0, exact, 0, totalRead);
        return exact;
    }

    /**
     * 检查数据块是否包含 NUL 或非空白 ASCII 控制字符
     *
     * @param fileName 原始文件名
     * @param buffer   字节缓冲
     * @param length   有效长度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void assertNoControlBytes(String fileName, byte[] buffer, int length) {
        for (int i = 0; i < length; i++) {
            int unsigned = buffer[i] & 0xFF;
            if (unsigned < 0x20 && unsigned != '\t' && unsigned != '\n' && unsigned != '\r') {
                throw BizException.i18n("import.signature.invalid", fileName);
            }
        }
    }

    /**
     * 检查文件头是否匹配已知二进制格式的魔数
     *
     * @param bytes  待检查字节数组
     * @param length 有效长度
     * @return {@code boolean} 命中黑名单签名时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean startsWithBlacklistedBinary(byte[] bytes, int length) {
        for (byte[] signature : BINARY_MAGIC_BLACKLIST) {
            if (matchesAt(bytes, length, 0, signature)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断字节片段是否可按指定字符集无损解码
     *
     * @param bytes      字节数组
     * @param offset     起始偏移
     * @param charset    目标字符集
     * @param endOfInput 是否覆盖完整输入流
     * @return {@code boolean} 无畸形或不可映射序列时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean isDecodableAs(byte[] bytes, int offset, Charset charset, boolean endOfInput) {
        CharsetDecoder decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);
        ByteBuffer inputBuffer = ByteBuffer.wrap(bytes, offset, bytes.length - offset);
        if (endOfInput) {
            try {
                decoder.decode(inputBuffer);
                return true;
            } catch (CharacterCodingException ex) {
                return false;
            }
        }
        CharBuffer out = CharBuffer.allocate(Math.max(16, bytes.length - offset));
        return !decoder.decode(inputBuffer, out, false).isError();
    }

    /**
     * 判断归档条目名称是否为 OOXML {@code [Content_Types].xml}
     *
     * @param entryName 压缩条目名称
     * @return {@code boolean} 匹配根目录 {@code [Content_Types].xml} 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean isContentTypesEntry(String entryName) {
        if (entryName == null) {
            return false;
        }
        String normalized = entryName.startsWith("/") ? entryName.substring(1) : entryName;
        return OOXML_CONTENT_TYPES_ENTRY.equals(normalized);
    }

    /**
     * 检查文件头字节是否符合单条签名规则
     *
     * @param bytes  文件头字节
     * @param length 有效长度
     * @param rule   魔数规则
     * @return {@code boolean} 匹配成功时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean matchesRule(byte[] bytes, int length, SignatureRule rule) {
        if (!matchesAt(bytes, length, rule.offset(), rule.magic())) {
            return false;
        }
        if (rule.secondaryMagic() == null) {
            return true;
        }
        return matchesAt(bytes, length, rule.secondaryOffset(), rule.secondaryMagic());
    }

    /**
     * 检查指定偏移处的字节是否与预期的魔数一致
     *
     * @param bytes    字节数组
     * @param length   有效长度
     * @param offset   检查起始偏移
     * @param expected 期望字节序列
     * @return {@code boolean} 完全一致时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean matchesAt(byte[] bytes, int length, int offset, byte[] expected) {
        if (offset < 0 || length < offset + expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (bytes[offset + i] != expected[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 建立常见二进制格式与文件魔数的对应关系
     *
     * @return {@link Map} 扩展名与签名规则列表的不可变映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Map<String, List<SignatureRule>> buildBinarySignatures() {
        SignatureRule ole2 = SignatureRule.atStart(
            (byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1
        );
        SignatureRule jpeg = SignatureRule.atStart((byte) 0xFF, (byte) 0xD8, (byte) 0xFF);
        return Map.ofEntries(
            Map.entry("xls", List.of(ole2)),
            Map.entry("doc", List.of(ole2)),
            Map.entry("ppt", List.of(ole2)),
            Map.entry("pdf", List.of(SignatureRule.atStart(0x25, 0x50, 0x44, 0x46, 0x2D))),
            Map.entry("png", List.of(SignatureRule.atStart(
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
            ))),
            Map.entry("jpg", List.of(jpeg)),
            Map.entry("jpeg", List.of(jpeg)),
            Map.entry("gif", List.of(
                SignatureRule.atStart(0x47, 0x49, 0x46, 0x38, 0x37, 0x61),
                SignatureRule.atStart(0x47, 0x49, 0x46, 0x38, 0x39, 0x61)
            )),
            Map.entry("bmp", List.of(SignatureRule.atStart(0x42, 0x4D))),
            Map.entry("webp", List.of(new SignatureRule(
                0,
                new byte[]{0x52, 0x49, 0x46, 0x46},
                8,
                new byte[]{0x57, 0x45, 0x42, 0x50}
            ))),
            Map.entry("tif", List.of(
                SignatureRule.atStart(0x49, 0x49, 0x2A, 0x00),
                SignatureRule.atStart(0x4D, 0x4D, 0x00, 0x2A)
            )),
            Map.entry("tiff", List.of(
                SignatureRule.atStart(0x49, 0x49, 0x2A, 0x00),
                SignatureRule.atStart(0x4D, 0x4D, 0x00, 0x2A)
            )),
            Map.entry("gz", List.of(SignatureRule.atStart(0x1F, (byte) 0x8B))),
            Map.entry("7z", List.of(SignatureRule.atStart(
                0x37, 0x7A, (byte) 0xBC, (byte) 0xAF, 0x27, 0x1C
            ))),
            Map.entry("rar", List.of(
                SignatureRule.atStart(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00),
                SignatureRule.atStart(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
            )),
            Map.entry("mp3", List.of(
                SignatureRule.atStart(0x49, 0x44, 0x33),
                SignatureRule.atStart((byte) 0xFF, (byte) 0xFB),
                SignatureRule.atStart((byte) 0xFF, (byte) 0xF3),
                SignatureRule.atStart((byte) 0xFF, (byte) 0xF2)
            )),
            Map.entry("wav", List.of(new SignatureRule(
                0,
                new byte[]{0x52, 0x49, 0x46, 0x46},
                8,
                new byte[]{0x57, 0x41, 0x56, 0x45}
            ))),
            Map.entry("mp4", List.of(new SignatureRule(4, new byte[]{0x66, 0x74, 0x79, 0x70}, 0, null))),
            Map.entry("rtf", List.of(SignatureRule.atStart(0x7B, 0x5C, 0x72, 0x74, 0x66)))
        );
    }

    /**
     * 二进制魔数匹配规则
     *
     * @param offset          主魔数偏移量
     * @param magic           主魔数字节序列
     * @param secondaryOffset 附加魔数偏移量
     * @param secondaryMagic  附加魔数字节序列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record SignatureRule(int offset, byte[] magic, int secondaryOffset, byte[] secondaryMagic) {

        /**
         * 构造从文件起始位置匹配的魔数规则
         *
         * @param values 无符号字节值序列
         * @return {@link SignatureRule} 起始偏移为 0 的规则对象
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        static SignatureRule atStart(int... values) {
            byte[] bytes = new byte[values.length];
            for (int i = 0; i < values.length; i++) {
                bytes[i] = (byte) values[i];
            }
            return new SignatureRule(0, bytes, 0, null);
        }
    }

    /**
     * 统计已读取压缩字节数的输入流
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static final class CountingInputStream extends FilterInputStream {

        /**
         * 已读取的压缩字节数
         */
        private long count;

        /**
         * 包装压缩输入流
         *
         * @param in 原始输入流
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        private CountingInputStream(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value != -1) {
                count++;
            }
            return value;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int read = super.read(b, off, len);
            if (read > 0) {
                count += read;
            }
            return read;
        }

        /**
         * 返回已读取的压缩字节总数
         *
         * @return {@code long} 已读取字节数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        long bytesRead() {
            return count;
        }
    }
}
