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

package cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper;

import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogDataChangeDO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogDataChangeTableCountDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 数据变更日志读写，列表分页使用条件构造器，按追踪标识统计写在 XML 中
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
public interface LogDataChangeMapper extends BaseMapper<LogDataChangeDO> {

    /**
     * 按追踪标识和表统计指定行以外的不同变更行数，不读取变更取值
     *
     * @param traceIds 追踪标识，不能为空
     * @param rowId    需要排除的行主键文本，不能为空
     * @param start    recorded_at 下界，含
     * @param end      recorded_at 上界，不含
     * @param tenantId 租户筛选值，为空时不限
     * @return {@link List} 每个追踪标识下各表的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    List<LogDataChangeTableCountDO> selectOtherRowCountsByTraces(@Param("traceIds") List<String> traceIds,
                                                                 @Param("rowId") String rowId,
                                                                 @Param("start") Instant start, @Param("end") Instant end, @Param("tenantId") Long tenantId);
}
