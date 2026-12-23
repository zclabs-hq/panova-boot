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

package cn.zclabs.panova.modules.system.controller.vo.file;

import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;

/**
 * 业务支持的导入用途，供模板维护页选择用途和设置文件格式
 *
 * @param code             导入用途编码
 * @param label            按当前语言翻译后的用途名称
 * @param scope            适用范围，列表或单据
 * @param supportedFormats 允许解析的文件格式
 * @param maxFiles         单次上传的文件数上限，为空表示不限
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
@Schema(title = "导入用途")
public record SysImportPurposeVO(
    @Schema(title = "用途编码") String code,
    @Schema(title = "用途名称") String label,
    @Schema(title = "适用范围") ImportScope scope,
    @Schema(title = "支持格式") List<FileFormat> supportedFormats,
    @Schema(title = "最多文件数") Integer maxFiles
) {
}
