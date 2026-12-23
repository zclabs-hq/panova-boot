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
import lombok.Getter;

/**
 * 执行器地址来源；管理端与调度端将零视为自动注册、非零视为手动地址
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@ContractEnum(key = "job_address_mode", code = "nativeValue", dict = true)
public enum JobExecutorAddressMode {

    /**
     * 自动汇总在线注册节点
     */
    AUTOMATIC(0),

    /**
     * 使用管理端提交的地址列表
     */
    MANUAL(1);

    /**
     * 写入 address_type 列的原生整数值
     */
    @Getter
    private final int nativeValue;

    /**
     * 登记地址来源对应的原生整数值
     *
     * @param nativeValue 原生地址类型整数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    JobExecutorAddressMode(int nativeValue) {
        this.nativeValue = nativeValue;
    }

    /**
     * 按原生 addressType 转换地址来源
     *
     * @param nativeValue 原生地址类型整数
     * @return {@link JobExecutorAddressMode} 地址来源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public static JobExecutorAddressMode fromNativeValue(int nativeValue) {
        return nativeValue == AUTOMATIC.nativeValue ? AUTOMATIC : MANUAL;
    }
}
