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

package cn.zclabs.panova.plugins.log.storage.api.dto;

import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.enums.OperationType;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * 单据时间线查询，合并单据的操作日志和主表行未经系统的直接修改；{@code tenantFilter} 对象不能为 null
 *
 * @param bizId          业务对象 ID，不能为空
 * @param operationTypes 操作类型；为空时不限，直接修改按变更类型对应到创建、修改、删除
 * @param recordedAt     recorded_at 半开区间 [开始, 结束)
 * @param tenantFilter   服务端确认的租户筛选与工作区身份
 * @param page           分页条件
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public record LogOperationTimelineStorageQueryDTO(
    String bizId,
    List<OperationType> operationTypes,
    List<Instant> recordedAt,
    LogTenantFilterDTO tenantFilter,
    PageQuery page) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4725559664713887376L;
}
