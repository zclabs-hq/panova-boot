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

package cn.zclabs.panova.infrastructure.ipregion;

import cn.zclabs.panova.plugins.ip.region.api.IpRegionProvider;
import cn.zclabs.panova.plugins.ip.region.api.dto.IpRegionDTO;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 通过可选插件查询结构化 IP 归属地，空 IP、无实现或实现返回空值时使用空结果
 * <p>
 * 不解析实现方的文本，也不捕获实现方的查询异常，展示格式由 {@link IpRegionDTO} 定义
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-23
 */
@Component
@RequiredArgsConstructor
public class IpRegionLookup {

    private final ObjectProvider<IpRegionProvider> provider;

    /**
     * 查询结构化归属地，空白 IP 不进入实现，其余输入原样交给插件
     *
     * @param ip IPv4 或 IPv6 地址
     * @return {@link IpRegionDTO} 归属地，空 IP、无实现或实现返回空值时为 EMPTY
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public IpRegionDTO search(String ip) {
        if (StringUtils.isBlank(ip)) {
            return IpRegionDTO.EMPTY;
        }
        IpRegionProvider impl = provider.getIfAvailable();
        if (impl == null) {
            return IpRegionDTO.EMPTY;
        }
        return ObjectUtils.getIfNull(impl.search(ip), IpRegionDTO.EMPTY);
    }

    /**
     * 查询并取一行展示文本，供日志与会话记录直接落库
     *
     * @param ip IPv4 或 IPv6 地址
     * @return {@link String} IpRegionDTO 定义的展示文本，不在本类重新拼接地区字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public String searchFormatted(String ip) {
        return search(ip).display();
    }
}
