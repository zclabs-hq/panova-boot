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

import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogOperationDO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogOperationTimelineDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 操作日志读写，列表分页使用条件构造器，单据时间线写在 XML 中
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
public interface LogOperationMapper extends BaseMapper<LogOperationDO> {

    /**
     * 单据的操作日志与主表行来源为 DATABASE 的数据变更合并分页，按 recorded_at、id 倒序
     *
     * @param page           分页
     * @param bizId          业务对象 ID，也是主表行主键文本
     * @param operationTypes 操作类型编码，为空时不限
     * @param changeKinds    需要并入的直接修改的变更类型，为空时不并入直接修改
     * @param start          recorded_at 下界，含
     * @param end            recorded_at 上界，不含
     * @param tenantId       租户筛选值，为空时不限；直接修改没有租户，按行主键已确认归属
     * @return {@link IPage} 时间线
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    IPage<LogOperationTimelineDO> selectBizTimelinePage(IPage<LogOperationTimelineDO> page,
                                                        @Param("bizId") String bizId,
                                                        @Param("operationTypes") List<String> operationTypes, @Param("changeKinds") List<String> changeKinds,
                                                        @Param("start") Instant start, @Param("end") Instant end, @Param("tenantId") Long tenantId);
}
