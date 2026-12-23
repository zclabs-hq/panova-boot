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

import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import lombok.Builder;

/**
 * 提交后台任务的参数
 *
 * @param type           任务类型，须已登记处理器
 * @param businessModule 关联单据的业务模块，可为空
 * @param businessType   关联单据的业务类型，可为空
 * @param businessId     关联单据的记录 ID，可为空
 * @param businessNo     关联单据的单号，用于任务标题，可为空
 * @param total          处理对象总数
 * @param payload        任务输入，序列化为 JSON 对象；为空时写入空对象；交给处理器 {@code prepare} 时是请求内容，由处理器换成要保存的输入
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Builder(toBuilder = true)
public record TaskSubmitCommandDTO(
    TaskType type,
    String businessModule,
    String businessType,
    Long businessId,
    String businessNo,
    int total,
    Object payload
) {
}
