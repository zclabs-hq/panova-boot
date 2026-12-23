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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import javax.imageio.ImageIO;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 缩略图读取、生成与保存：thumb 目录、只生成一次、并发写入不报错
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
class FileObjectStorageThumbnailTest {

    /** 缩略图在存储中的对象键 */
    private static final String THUMBNAIL_KEY = "thumb/tenant/10/1.jpg";

    /** 存储替身，createKey 原样返回 */
    private final FileStorage storage = mock(FileStorage.class);

    /** 被测对象 */
    private final FileObjectStorage objects;

    FileObjectStorageThumbnailTest() {
        FileStorageRegistry registry = mock(FileStorageRegistry.class);
        when(registry.get("local")).thenReturn(storage);
        when(storage.createKey(anyString())).thenAnswer(call -> call.getArgument(0));
        objects = new FileObjectStorage(registry, new FileProperties());
    }

    @Test
    void returnsTheSavedThumbnailWithoutReadingTheOriginal() throws IOException {
        when(storage.read(THUMBNAIL_KEY, 0, 0)).thenReturn(new ByteArrayInputStream(new byte[]{7}));

        assertThat(objects.thumbnail(image(), true)).containsExactly(7);
        verify(storage, never()).read(eq("tenant/10/a.png"), anyLong(), anyLong());
        verify(storage, never()).write(anyString(), any(), any(FileObjectMetadataDTO.class));
    }

    @Test
    void generatesAndSavesIntoTheThumbDirectoryWhenMissing() throws IOException {
        byte[] original = png();
        when(storage.read(THUMBNAIL_KEY, 0, 0)).thenThrow(new NoSuchFileException(THUMBNAIL_KEY));
        when(storage.read("tenant/10/a.png", 0, original.length)).thenReturn(new ByteArrayInputStream(original));
        SysFile file = image();
        file.setSizeBytes((long) original.length);

        byte[] thumbnail = objects.thumbnail(file, true);

        assertThat(ImageIO.read(new ByteArrayInputStream(thumbnail)).getWidth()).isEqualTo(320);
        verify(storage).write(eq(THUMBNAIL_KEY), any(), eq(new FileObjectMetadataDTO(thumbnail.length, "image/jpeg", null)));
    }

    @Test
    void concurrentSaveOfTheSameThumbnailIsNotAnError() throws IOException {
        byte[] original = png();
        when(storage.read(THUMBNAIL_KEY, 0, 0)).thenThrow(new NoSuchFileException(THUMBNAIL_KEY));
        when(storage.read("tenant/10/a.png", 0, original.length)).thenReturn(new ByteArrayInputStream(original));
        doThrow(new FileAlreadyExistsException(THUMBNAIL_KEY)).when(storage).write(anyString(), any(), any(FileObjectMetadataDTO.class));
        SysFile file = image();
        file.setSizeBytes((long) original.length);

        assertThat(objects.thumbnail(file, true)).isNotEmpty();
    }

    @Test
    void disabledThumbnailsAreUnavailableWithoutTouchingStorage() {
        assertThatThrownBy(() -> objects.thumbnail(image(), false))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.thumbnail.unavailable");
        verifyNoInteractions(storage);
    }

    @Test
    void rejectsNonImageFiles() {
        SysFile file = image();
        file.setFileType("document");

        assertThatThrownBy(() -> objects.thumbnail(file, true)).isInstanceOf(BizException.class);
        verifyNoInteractions(storage);
    }

    @Test
    void purgeAlsoRemovesTheThumbnail() throws IOException {
        assertThat(objects.purge(image())).isTrue();

        verify(storage).delete("tenant/10/a.png");
        verify(storage).delete(THUMBNAIL_KEY);
        verify(storage, never()).head(anyString());
    }

    /**
     * 租户 10 下 ID 为 1 的图片文件
     *
     * @return {@link SysFile} 图片文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    private static SysFile image() {
        SysFile file = SysFile.builder()
            .fileType("image")
            .storageCode("local")
            .objectKey("tenant/10/a.png")
            .sizeBytes(1L)
            .tenantId(10L)
            .build();
        file.setId(1L);
        return file;
    }

    /**
     * 640x480 的 PNG 原图
     *
     * @return {@code byte[]} PNG 内容
     * @throws IOException 编码失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    private static byte[] png() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return bytes.toByteArray();
    }
}
