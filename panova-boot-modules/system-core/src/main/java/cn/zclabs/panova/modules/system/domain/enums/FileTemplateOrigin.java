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

package cn.zclabs.panova.modules.system.domain.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 模板记录的来源，查找顺序为本租户、平台
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@ContractEnum
public enum FileTemplateOrigin {

    /**
     * 本租户维护
     */
    TENANT,

    /**
     * 平台维护
     */
    PLATFORM
}
