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

package cn.zclabs.panova.modules.system.api.task.dto;

import lombok.Builder;

import java.time.Instant;
import java.util.function.LongFunction;

/**
 * 浏览器执行的任务在登记前的准备结果
 *
 * @param task       要登记的任务，输入为要保存的内容
 * @param expiresAt  到期时间，到期后由处理器的到期清理处理
 * @param executable 是否有需要浏览器执行的处理对象；为 false 时登记后立即按确认流程结束
 * @param response   按登记后的任务 ID 生成交给浏览器的响应，内容不持久化，如直传地址
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Builder
public record TaskPreparationDTO(
    TaskSubmitCommandDTO task,
    Instant expiresAt,
    boolean executable,
    LongFunction<Object> response
) {
}
