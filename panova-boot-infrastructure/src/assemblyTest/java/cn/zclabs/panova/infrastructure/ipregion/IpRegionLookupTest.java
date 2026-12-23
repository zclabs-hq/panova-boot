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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.infrastructure.util.EmptyIpRegionLookupContext;
import cn.zclabs.panova.plugins.ip.region.api.IpRegionProvider;
import cn.zclabs.panova.plugins.ip.region.api.dto.IpRegionDTO;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * 未登记实现时入口返回空结果；有实现时入口只做空值拦截，展示文本由 {@link IpRegionDTO} 生成
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-24
 */
class IpRegionLookupTest {

    @Test
    void missingSpringProviderReturnsEmpty() {
        try (EmptyIpRegionLookupContext context = new EmptyIpRegionLookupContext()) {
            IpRegionLookup lookup = context.lookup();
            assertSame(IpRegionDTO.EMPTY, lookup.search("1.1.1.1"));
            assertEquals(Chars.EMPTY, lookup.searchFormatted("1.1.1.1"));
            assertSame(IpRegionDTO.EMPTY, lookup.search(null));
            assertEquals(Chars.EMPTY, lookup.searchFormatted(""));
        }
    }

    @Test
    void delegatesToProviderAndDisplaysStructuredResult() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.register(ProviderPresentConfiguration.class, IpRegionLookup.class);
            context.refresh();
            IpRegionLookup lookup = context.getBean(IpRegionLookup.class);
            assertEquals("中国|上海|上海|电信", lookup.searchFormatted("1.1.1.1"));
            assertEquals("CN", lookup.search("1.1.1.1").countryCode());
        }
    }

    /**
     * 登记一个实现，确认 Spring {@code ObjectProvider} 能拿到 Bean
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    @Configuration(proxyBeanMethods = false)
    static class ProviderPresentConfiguration {

        /**
         * 固定归属地
         *
         * @return {@link IpRegionProvider} 实现
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-24
         */
        @Bean
        public IpRegionProvider ipRegionProvider() {
            return ip -> new IpRegionDTO("中国", "CN", "上海", "上海", "电信");
        }
    }
}
