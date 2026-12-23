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
 * 调度和执行结果码，与独立调度中心返回码保持一致
 * <p>
 * 前端按它判断执行记录是否还在运行、能否终止
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Getter
@ContractEnum(key = "job_result_code")
public enum JobHandleCode {

    /**
     * 尚未回报结果，与 {@link JobExecutionStatus#UNREPORTED_CODE} 相同
     */
    PENDING(JobExecutionStatus.UNREPORTED_CODE),

    /**
     * 成功
     */
    SUCCESS(200),

    /**
     * 失败
     */
    FAIL(500),

    /**
     * 执行超时
     */
    TIMEOUT(502);

    /**
     * 写入执行记录的结果码
     */
    private final int code;

    /**
     * 登记结果码
     *
     * @param code 写入执行记录的结果码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobHandleCode(int code) {
        this.code = code;
    }
}
