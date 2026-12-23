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

package cn.zclabs.panova.plugins.ip.region.ip2region;

import cn.zclabs.panova.plugins.ip.region.api.IpRegionProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * 按插件开关装配 ip2region 归属地实现，关闭时不创建 Searcher
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-23
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "panova.plugins.ip-region-ip2region", name = "enabled",
    havingValue = "true", matchIfMissing = false)
public class Ip2regionAutoConfiguration {

    /**
     * ip2region 查找实现
     *
     * @return {@link IpRegionProvider} 归属地实现
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    @Bean
    public IpRegionProvider ipRegionProvider() {
        return new Ip2regionProvider();
    }
}
