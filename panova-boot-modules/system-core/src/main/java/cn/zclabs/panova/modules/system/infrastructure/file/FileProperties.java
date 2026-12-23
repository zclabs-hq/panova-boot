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

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * 配置缩略图限制、批量删除上限和清理任务；存储位置及上传规则分别由存储配置和系统设置管理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@Component
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "panova.file")
public class FileProperties {

    /**
     * 单次删除最多锁定的文件数
     */
    @Min(1)
    @Max(100)
    private int maxDeleteBatchSize = 100;

    /**
     * 清理任务每批读取的已删除文件数
     */
    @Min(1)
    @Max(1000)
    private int cleanupBatchSize = 100;

    /**
     * 清理任务每次最多执行的批数
     */
    @Min(1)
    @Max(100)
    private int cleanupMaxBatches = 20;

    /**
     * 缩略图配置
     */
    @Valid
    private Thumbnail thumbnail = new Thumbnail();

    /**
     * 缩略图生成参数；缩略图存放在各存储的 thumb 目录，不登记文件记录
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Getter
    @Setter
    public static class Thumbnail {
        /**
         * 缩略图最长边的像素数
         */
        @Min(64)
        @Max(1024)
        private int edge = 320;

        /**
         * 超过该大小的原图不生成缩略图，默认 30 MiB
         */
        @Min(1)
        private long maxSourceBytes = 30L * 1024 * 1024;

        /**
         * 超过该像素数的原图不生成缩略图，默认 1 亿像素
         */
        @Min(1)
        private long maxSourcePixels = 100_000_000L;

        /**
         * 同时生成缩略图的任务数，超出的请求排队等待
         */
        @Min(1)
        @Max(16)
        private int concurrency = 2;
    }
}
