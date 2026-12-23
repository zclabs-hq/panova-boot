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

package cn.zclabs.panova.modules.system.api.monitor.dto;

import cn.zclabs.panova.modules.system.api.enums.MonitorDependencyStatus;
import lombok.Builder;

/**
 * 可选插件或外部依赖上报给系统监控的健康快照
 *
 * @param code           依赖服务编码，如 {@code job-server}
 * @param status         健康状态
 * @param failedCount24h 近 24 小时失败数量，无此指标时为空
 * @param detail         简要诊断说明或探测耗时，如 {@code 12ms}，可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Builder
public record MonitorDependencyHealthDTO(String code, MonitorDependencyStatus status, Long failedCount24h,
                                         String detail) {
}
