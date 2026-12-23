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

package cn.zclabs.panova.plugins.job.scheduler.bridge.vo;

import lombok.Builder;

import java.util.List;

/**
 * 当前操作者的执行记录查询范围
 *
 * @param allGroups 是否允许不指定分组查询全部可见记录
 * @param groups    当前和历史记录中的授权分组
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Builder
public record JobLogScopeVO(boolean allGroups, List<JobLogGroupVO> groups) {
}
