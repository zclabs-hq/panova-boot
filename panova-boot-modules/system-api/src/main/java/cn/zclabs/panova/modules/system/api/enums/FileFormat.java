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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Locale;

/**
 * 单据模板的文件格式，导出模板一种格式一条记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Getter
@RequiredArgsConstructor
@ContractEnum
public enum FileFormat {

    /**
     * 网页，内容在线编辑并保存在模板配置中
     */
    HTML("text/html;charset=UTF-8"),

    /**
     * Excel 工作簿，上传模板文件
     */
    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),

    /**
     * Word 文档，上传模板文件
     */
    DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),

    /**
     * PDF，由同编码下的源格式转换
     */
    PDF("application/pdf"),

    /**
     * 逗号分隔文本，用于数据导出
     */
    CSV("text/csv;charset=UTF-8");

    /**
     * HTTP 内容类型
     */
    private final String mimeType;

    /**
     * 文件扩展名
     *
     * @return {@link String} 小写扩展名，不带点号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public String extension() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * 是否需要上传模板文件
     *
     * @return {@code boolean} XLSX、DOCX 为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public boolean uploaded() {
        return this == XLSX || this == DOCX;
    }
}
