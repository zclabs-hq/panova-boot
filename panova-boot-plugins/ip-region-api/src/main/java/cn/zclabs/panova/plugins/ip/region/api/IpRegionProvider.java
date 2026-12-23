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

package cn.zclabs.panova.plugins.ip.region.api;

import cn.zclabs.panova.plugins.ip.region.api.dto.IpRegionDTO;

/**
 * IP 归属地实现契约，由插件登记为 Spring Bean，同一时刻只允许一个实现生效
 * <p>
 * 实现负责把自己的数据源格式解析成 {@link IpRegionDTO}；解析或查询失败返回 {@link IpRegionDTO#EMPTY}，
 * 不抛异常、不返回 {@code null}；空 IP 由 {@code infrastructure} 的查询入口先拦截，实现不必再校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-23
 */
public interface IpRegionProvider {

    /**
     * 查询归属地
     *
     * @param ip 非空的 IPv4 或 IPv6 文本
     * @return {@link IpRegionDTO} 结构化归属地；无法查询时为 {@link IpRegionDTO#EMPTY}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    IpRegionDTO search(String ip);
}
