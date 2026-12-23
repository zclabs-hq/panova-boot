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

package cn.zclabs.panova.modules.system.domain.setting;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.*;
import lombok.Builder;

import java.util.List;

/**
 * 平台与租户的上传规则，大小受 Servlet 请求上限约束
 * 普通上传和业务生成文件按扩展名白名单检查，系统任务结果按打包上限单独控制
 *
 * @param allowedExtensions 允许上传的扩展名，小写且不带点；不在列表中的扩展名（含无扩展名）拒绝上传
 * @param maxSizeMb         单个文件大小上限，单位 MiB
 * @param maxShareDays      分享链接的最长有效天数，最终还受存储驱动上限限制
 * @param thumbnailEnabled  是否为图片生成缩略图
 * @param zipMaxFiles       打包下载一次最多包含的文件数
 * @param zipMaxSizeMb      打包下载的文件总大小上限，单位 MiB
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
@Builder
public record FileUploadSetting(
    @NotEmpty @Size(max = 200) List<@Pattern(regexp = "[a-z0-9]{1,16}") String> allowedExtensions,
    @Min(1) @Max(MAX_SIZE_MB) int maxSizeMb,
    @Min(1) @Max(365) int maxShareDays,
    boolean thumbnailEnabled,
    @Min(1) @Max(ZIP_MAX_FILES) int zipMaxFiles,
    @Min(1) @Max(ZIP_MAX_SIZE_MB) int zipMaxSizeMb) {

    /**
     * 设置组标识
     */
    public static final String SETTING_KEY = "system.file_upload";

    /**
     * 设置允许的大小上限，与 {@code spring.servlet.multipart.max-file-size} 的默认值一致
     */
    public static final int MAX_SIZE_MB = 1024;

    /**
     * 打包文件数允许设置的上限
     */
    public static final int ZIP_MAX_FILES = 1000;

    /**
     * 打包总大小允许设置的上限，单位 MiB
     */
    public static final int ZIP_MAX_SIZE_MB = 10240;

    /**
     * 每 MiB 的字节数
     */
    private static final long BYTES_PER_MB = 1024L * 1024;

    /**
     * 每天的秒数
     */
    private static final long SECONDS_PER_DAY = 24L * 60 * 60;

    /**
     * 默认规则：常用文档图片音视频和压缩包、100 MiB、分享最长 7 天、生成缩略图，打包最多 100 个文件、2048 MiB
     *
     * @return {@link FileUploadSetting} 默认上传规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    public static FileUploadSetting defaultSetting() {
        return FileUploadSetting.builder()
            .allowedExtensions(List.of(
                "png", "jpg", "jpeg", "gif", "webp",
                "pdf", "txt", "csv", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
                "mp4", "mp3", "wav",
                "zip", "7z", "rar", "gz", "tar"))
            .maxSizeMb(100)
            .maxShareDays(7)
            .thumbnailEnabled(true)
            .zipMaxFiles(100)
            .zipMaxSizeMb(2048)
            .build();
    }

    /**
     * 单个文件的字节上限
     *
     * @return {@code long} 字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    @JsonIgnore
    public long maxSizeBytes() {
        return maxSizeMb * BYTES_PER_MB;
    }

    /**
     * 打包下载的总字节上限
     *
     * @return {@code long} 字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    @JsonIgnore
    public long zipMaxSizeBytes() {
        return zipMaxSizeMb * BYTES_PER_MB;
    }

    /**
     * 分享链接的最长秒数
     *
     * @return {@code long} 秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    @JsonIgnore
    public long maxShareSeconds() {
        return maxShareDays * SECONDS_PER_DAY;
    }
}
