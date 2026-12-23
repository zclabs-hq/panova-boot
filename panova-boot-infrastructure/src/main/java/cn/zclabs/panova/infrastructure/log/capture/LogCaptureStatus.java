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

package cn.zclabs.panova.infrastructure.log.capture;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 接口日志正文的采集状态，以常量名写入正文元数据的 status
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@ContractEnum(dict = true)
public enum LogCaptureStatus {

    /**
     * 没有正文
     */
    EMPTY,

    /**
     * 按规则跳过，没有读取正文
     */
    SKIPPED,

    /**
     * 超过上限，只保存了前一部分
     */
    TRUNCATED,

    /**
     * 完整保存
     */
    STORED,

    /**
     * 读取了但没有保存，原因见 reason
     */
    OMITTED
}
