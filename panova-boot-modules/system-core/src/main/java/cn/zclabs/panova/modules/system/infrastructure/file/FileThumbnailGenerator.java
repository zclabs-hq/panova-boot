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

package cn.zclabs.panova.modules.system.infrastructure.file;

import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Optional;

/**
 * 先检查像素上限再抽样解码，将 PNG、JPEG、GIF 或 WebP 缩放为 JPEG 缩略图
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
public final class FileThumbnailGenerator {

    /**
     * 缩略图使用的输出格式
     */
    public static final String MIME_TYPE = "image/jpeg";

    /**
     * JPEG 压缩质量
     */
    private static final float JPEG_QUALITY = 0.8f;

    static {
        // Spring Boot 可执行 jar 中的解码器不一定被 ImageIO 自动发现，启动时主动扫描一次
        ImageIO.scanForPlugins();
    }

    private FileThumbnailGenerator() {
    }

    /**
     * 读取原图并生成缩略图；格式无法识别或像素超出上限时返回空
     *
     * @param source    原图内容流，由调用方关闭
     * @param edge      缩略图最长边的像素数
     * @param maxPixels 允许解码的原图像素上限
     * @return {@link Optional} JPEG 字节；不能生成时为空
     * @throws IOException 原图读取或解码失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public static Optional<byte[]> generate(InputStream source, int edge, long maxPixels) throws IOException {
        try (ImageInputStream input = new MemoryCacheImageInputStream(source)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return Optional.empty();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * height > maxPixels) {
                    return Optional.empty();
                }
                // 步长向下取整，抽样后的长边仍不小于目标尺寸，再由 scale 精确缩放
                int step = Math.max(1, Math.max(width, height) / edge);
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                return Optional.of(encode(scale(reader.read(0, param), edge)));
            } finally {
                reader.dispose();
            }
        }
    }

    /**
     * 按比例缩放到目标尺寸内，透明区域填充白色，不放大小图
     *
     * @param image 抽样解码后的图片
     * @param edge  最长边的像素数
     * @return {@link BufferedImage} 不带透明通道的缩放结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    private static BufferedImage scale(BufferedImage image, int edge) {
        double ratio = Math.min(1, (double) edge / Math.max(image.getWidth(), image.getHeight()));
        int width = Math.max(1, (int) Math.round(image.getWidth() * ratio));
        int height = Math.max(1, (int) Math.round(image.getHeight() * ratio));
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(image, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    /**
     * 编码为固定质量的 JPEG
     *
     * @param image 缩放后的图片
     * @return {@code byte[]} JPEG 字节
     * @throws IOException 编码失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    private static byte[] encode(BufferedImage image) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByMIMEType(MIME_TYPE).next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(JPEG_QUALITY);
            writer.setOutput(output);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
