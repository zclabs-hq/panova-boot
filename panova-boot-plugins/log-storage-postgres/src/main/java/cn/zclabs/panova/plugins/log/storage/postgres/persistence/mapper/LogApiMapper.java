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

import cn.zclabs.panova.plugins.log.storage.api.dto.LogDashboardDayDTO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogApiDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 接口日志读写，列表分页使用条件构造器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
public interface LogApiMapper extends BaseMapper<LogApiDO> {

    /**
     * 按平台时区统计接口、异常和登录日志，各表按记录时间限定分区范围
     *
     * @param since      趋势起始时刻（含）
     * @param loginSince 最后一天起始时刻（含）
     * @param until      趋势结束时刻（不含）
     * @param zoneId     统计日期使用的时区
     * @param types      计入概览的系统异常类型
     * @return {@link List} 各日数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    List<LogDashboardDayDTO> selectPlatformActivityByDay(@Param("since") Instant since, @Param("loginSince") Instant loginSince,
                                                         @Param("until") Instant until, @Param("zoneId") String zoneId,
                                                         @Param("types") List<String> types);
}
