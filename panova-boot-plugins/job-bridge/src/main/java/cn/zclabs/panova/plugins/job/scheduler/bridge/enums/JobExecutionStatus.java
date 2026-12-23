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

import java.util.Arrays;

/**
 * 执行记录筛选状态，沿用调度中心的筛选值与结果码组合
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@ContractEnum(key = "job_log_status", code = "nativeValue", dict = true)
public enum JobExecutionStatus {

    /**
     * 执行结果成功
     */
    SUCCESS(1),

    /**
     * 触发或执行返回失败结果
     */
    FAILURE(2),

    /**
     * 触发成功且尚未回报执行结果
     */
    RUNNING(3);

    /**
     * 触发或执行结果尚未回报时的结果码
     */
    public static final int UNREPORTED_CODE = 0;

    /**
     * 调度管理接口的筛选值
     */
    @Getter
    private final int nativeValue;

    /**
     * 登记执行记录筛选值
     *
     * @param nativeValue 调度管理接口筛选值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobExecutionStatus(int nativeValue) {
        this.nativeValue = nativeValue;
    }

    /**
     * 转换页面筛选值，空值或未知值不筛选状态
     *
     * @param nativeValue 页面筛选值
     * @return {@link JobExecutionStatus} 对应筛选状态；不筛选时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static JobExecutionStatus fromNativeValue(Integer nativeValue) {
        if (nativeValue == null) {
            return null;
        }
        return Arrays.stream(values()).filter(status -> status.nativeValue == nativeValue).findFirst().orElse(null);
    }

    /**
     * 按触发结果和执行结果判断是否满足当前筛选状态
     *
     * @param triggerCode 触发结果码
     * @param handleCode  执行结果码
     * @return {@code boolean} 是否匹配当前状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public boolean matches(int triggerCode, int handleCode) {
        int successCode = JobHandleCode.SUCCESS.getCode();
        return switch (this) {
            case SUCCESS -> handleCode == successCode;
            case FAILURE -> (triggerCode != UNREPORTED_CODE && triggerCode != successCode)
                || (handleCode != UNREPORTED_CODE && handleCode != successCode);
            case RUNNING -> triggerCode == successCode && handleCode == UNREPORTED_CODE;
        };
    }
}
