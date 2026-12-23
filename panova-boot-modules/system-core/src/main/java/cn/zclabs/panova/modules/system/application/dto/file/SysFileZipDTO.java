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

import cn.zclabs.panova.modules.system.domain.setting.FileUploadSetting;
import jakarta.validation.constraints.*;

import java.util.List;

/**
 * 提交单据文件的打包下载
 *
 * @param businessModule 所属业务模块
 * @param businessType   所属业务类型
 * @param businessId     单据 ID
 * @param ids            要打包的文件 ID，按显示顺序；数量上限另按上传设置检查
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
public record SysFileZipDTO(
    @NotBlank @Size(max = 32) String businessModule,
    @NotBlank @Size(max = 64) String businessType,
    @NotNull @Positive Long businessId,
    @NotEmpty @Size(max = FileUploadSetting.ZIP_MAX_FILES) List<@NotNull @Positive Long> ids
) {
}
