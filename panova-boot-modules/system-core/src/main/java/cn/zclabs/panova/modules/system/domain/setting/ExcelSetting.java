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

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Builder;

/**
 * 工作区的导入导出限制、分包规则和任务面板默认显示天数
 *
 * @param maxExportDocuments 单次导出的单据数上限
 * @param zipPartMaxFiles    每个压缩包的文件数上限
 * @param zipPartMaxMb       单个压缩包大小上限，单位 MiB
 * @param mergedPdfMaxPages  合并 PDF 页数上限
 * @param maxConcurrent      每人可同时执行的同类任务数上限
 * @param taskListDays       任务面板默认列出最近多少天的任务，更早的任务仍可从操作日志打开
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Builder
public record ExcelSetting(@Min(1) @Max(50000) int maxExportDocuments,
                           @Min(100) @Max(5000) int zipPartMaxFiles,
                           @Min(100) @Max(2048) int zipPartMaxMb,
                           @Min(100) @Max(10000) int mergedPdfMaxPages,
                           @Min(1) @Max(10) int maxConcurrent,
                           @Min(1) @Max(365) int taskListDays) {

    /**
     * 提供平台初始导入导出上限
     *
     * @return {@link ExcelSetting} 未配置时使用的导入导出限制
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    public static ExcelSetting defaultSetting() {
        return builder().build();
    }

    /**
     * 导入导出设置构造器，缺省沿用平台默认值
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static final class ExcelSettingBuilder {

        /**
         * 单次导出的单据数上限
         */
        private int maxExportDocuments = 10_000;

        /**
         * 每个压缩包的文件数上限
         */
        private int zipPartMaxFiles = 1_000;

        /**
         * 单个压缩包大小上限，单位 MiB
         */
        private int zipPartMaxMb = 500;

        /**
         * 合并 PDF 页数上限
         */
        private int mergedPdfMaxPages = 2_000;

        /**
         * 每人并发上限
         */
        private int maxConcurrent = 2;

        /**
         * 任务面板展示天数
         */
        private int taskListDays = 30;

        /**
         * 保留公开构造方法，未指定的字段使用平台默认值
         */
        public ExcelSettingBuilder() {
        }
    }
}
