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

package cn.zclabs.panova.infrastructure.util;

import cn.zclabs.panova.infrastructure.ipregion.IpRegionLookup;
import cn.zclabs.panova.plugins.ip.region.api.IpRegionProvider;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * 只登记 {@link IpRegionLookup}，Spring 注入空的 {@code ObjectProvider}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-24
 */
public final class EmptyIpRegionLookupContext implements AutoCloseable {

    /**
     * 提供无 IP 归属地实现的测试应用上下文，使用后关闭
     */
    private final AnnotationConfigApplicationContext context;

    /**
     * 启动仅含入口的上下文
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    public EmptyIpRegionLookupContext() {
        this.context = new AnnotationConfigApplicationContext();
        this.context.register(IpRegionLookup.class);
        this.context.refresh();
    }

    /**
     * 真实入口，没有 {@link IpRegionProvider} Bean
     *
     * @return {@link IpRegionLookup} 入口
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    public IpRegionLookup lookup() {
        return context.getBean(IpRegionLookup.class);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    @Override
    public void close() {
        context.close();
    }
}
