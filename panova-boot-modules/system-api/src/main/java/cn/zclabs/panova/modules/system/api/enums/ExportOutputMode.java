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

/**
 * 单据批量导出时的输出方式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@ContractEnum
public enum ExportOutputMode {

    /**
     * 每张单据按所选格式单独生成并打包
     */
    EACH,

    /**
     * 将多张单据合并为一份 PDF，超过页数上限时改为逐张打包
     */
    MERGED_PDF
}
