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
 * 单据模板的类型
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@ContractEnum
public enum FileTemplateType {

    /**
     * 导入模板，一条记录是一个可下载的文件，选了导入内容的还能按它导入
     */
    IMPORT,

    /**
     * 单据模板，同一编码下每种语言和文件格式的组合对应一条记录
     */
    DOCUMENT,

    /**
     * 数据模板，按业务列表结构导出表格数据，支持 XLSX 与 CSV
     */
    DATASET
}
