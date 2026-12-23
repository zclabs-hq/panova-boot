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

package cn.zclabs.panova.modules.system.api.imports.spi;

import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import lombok.Builder;

import java.util.List;
import java.util.Objects;

/**
 * 导入器为一种用途声明的适用范围、文件格式和数量限制
 *
 * @param code             用途编码，在所属业务内唯一
 * @param nameKey          用途名称或国际化消息键
 * @param scope            导入入口，分为列表和单据
 * @param supportedFormats 允许解析的文件格式列表
 * @param maxFiles         该用途允许的文件数上限，空值表示不限
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
public record ImportPurpose(
    String code,
    String nameKey,
    ImportScope scope,
    List<FileFormat> supportedFormats,
    Integer maxFiles
) {

    /**
     * 将支持的格式保存为不可变列表
     */
    public ImportPurpose {
        supportedFormats = List.copyOf(Objects.requireNonNullElseGet(supportedFormats, List::of));
    }
}
