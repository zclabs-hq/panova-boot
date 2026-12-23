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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorTrendVO;
import cn.zclabs.panova.modules.system.domain.model.MonitorTrendPoint;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * 系统监控对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysMonitorAssembler {

    /**
     * 趋势点模型 → 趋势点视图
     *
     * @param point 趋势点模型
     * @return {@link SysMonitorTrendVO.Point} 趋势点视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    SysMonitorTrendVO.Point toTrendPointVO(MonitorTrendPoint point);

    /**
     * 趋势点列表 → 趋势点视图列表
     *
     * @param points 趋势点模型列表
     * @return {@link List} 趋势点视图列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    List<SysMonitorTrendVO.Point> toTrendPointVOList(List<MonitorTrendPoint> points);
}
