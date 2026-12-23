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

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 缩略图生成：缩放比例、小图不放大、无法识别和超大图片不生成
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class FileThumbnailGeneratorTest {

    @Test
    void scalesTheLongEdgeAndKeepsTheAspectRatio() throws IOException {
        byte[] thumbnail = FileThumbnailGenerator.generate(png(2000, 1000), 320, 100_000_000L).orElseThrow();

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(thumbnail));
        assertThat(image.getWidth()).isEqualTo(320);
        assertThat(image.getHeight()).isEqualTo(160);
    }

    @Test
    void doesNotEnlargeSmallImages() throws IOException {
        byte[] thumbnail = FileThumbnailGenerator.generate(png(100, 50), 320, 100_000_000L).orElseThrow();

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(thumbnail));
        assertThat(image.getWidth()).isEqualTo(100);
        assertThat(image.getHeight()).isEqualTo(50);
    }

    @Test
    void skipsUnknownFormatsAndImagesOverThePixelLimit() throws IOException {
        assertThat(FileThumbnailGenerator.generate(new ByteArrayInputStream(new byte[]{1, 2, 3}), 320, 100L)).isEmpty();
        assertThat(FileThumbnailGenerator.generate(png(20, 20), 320, 399L)).isEmpty();
    }

    @Test
    void webpDecoderIsRegistered() throws IOException {
        FileThumbnailGenerator.generate(png(1, 1), 320, 100L);

        assertThat(ImageIO.getImageReadersByMIMEType("image/webp").hasNext()).isTrue();
    }

    /**
     * 生成指定尺寸的 PNG 原图
     *
     * @param width  宽度
     * @param height 高度
     * @return {@link ByteArrayInputStream} PNG 内容
     * @throws IOException 编码失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static ByteArrayInputStream png(int width, int height) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", bytes);
        return new ByteArrayInputStream(bytes.toByteArray());
    }
}
