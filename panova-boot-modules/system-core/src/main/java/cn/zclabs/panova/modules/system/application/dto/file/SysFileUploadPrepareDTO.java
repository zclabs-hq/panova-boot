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

package cn.zclabs.panova.modules.system.application.dto.file;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 批量准备上传单据文件时提交的单据、附件类型和文件清单
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
@Getter
@Setter
public class SysFileUploadPrepareDTO {

    /**
     * 每批最多准备的文件数
     */
    public static final int MAX_FILES = 20;

    /**
     * 业务模块，例如 sales；冒号保留给来源编码
     */
    @NotBlank
    @Size(max = 32)
    @Pattern(regexp = "[^:]+", message = "{file.validation.module.invalid}")
    private String businessModule;

    /**
     * 模块内的业务类型，例如 order；冒号保留给来源编码
     */
    @NotBlank
    @Size(max = 64)
    @Pattern(regexp = "[^:]+", message = "{file.validation.type.invalid}")
    private String businessType;

    /**
     * 业务记录 ID，不是文件 ID
     */
    @NotNull
    @Positive
    private Long businessId;

    /**
     * 业务单号，用于展示、搜索和对象文件名，可为空
     */
    @Size(max = 128)
    private String businessNo;

    /**
     * 附件类型，取业务声明的枚举名；业务没有声明附件类型时不传
     */
    @Size(max = 32)
    private String category;

    /**
     * 本批文件，按提交顺序编号
     */
    @NotEmpty(message = "{file.upload.validation.files.required}")
    @Size(max = MAX_FILES, message = "{file.upload.validation.files.size}")
    private List<@Valid @NotNull SysFileUploadItemDTO> files;
}
