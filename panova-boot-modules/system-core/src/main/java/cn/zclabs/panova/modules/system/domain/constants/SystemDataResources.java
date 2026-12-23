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

package cn.zclabs.panova.modules.system.domain.constants;

/**
 * 系统模块数据资源编码，供 DO 注解和数据范围校验共用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public final class SystemDataResources {

    /**
     * 系统文件，对应 {@code sys_file}
     */
    public static final String FILE = "system.file";

    private SystemDataResources() {
    }
}
