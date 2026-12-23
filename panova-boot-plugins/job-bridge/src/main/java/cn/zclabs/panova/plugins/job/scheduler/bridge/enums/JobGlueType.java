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

package cn.zclabs.panova.plugins.job.scheduler.bridge.enums;

import cn.zclabs.panova.common.enums.ContractEnum;
import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;

/**
 * 任务运行模式，导出前后端共享契约与字典同步定义
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@ContractEnum(dict = true)
public enum JobGlueType {

    /**
     * 执行器中的 Bean
     */
    BEAN,

    /**
     * Groovy 脚本
     */
    GLUE_GROOVY,

    /**
     * Shell 脚本
     */
    GLUE_SHELL,

    /**
     * Python 3 脚本
     */
    GLUE_PYTHON,

    /**
     * Python 2 脚本
     */
    GLUE_PYTHON2,

    /**
     * Node.js 脚本
     */
    GLUE_NODEJS,

    /**
     * PowerShell 脚本
     */
    GLUE_POWERSHELL,

    /**
     * PHP 脚本
     */
    GLUE_PHP;

    /**
     * 按名称匹配运行模式枚举，空白或未命中时返回 {@code null}
     *
     * @param name 运行模式名称
     * @return {@link JobGlueType} 匹配的枚举值，未匹配时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static JobGlueType match(String name) {
        if (StringUtils.isBlank(name)) {
            return null;
        }
        return Arrays.stream(values()).filter(item -> item.name().equals(name)).findFirst().orElse(null);
    }
}
