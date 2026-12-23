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

package cn.zclabs.panova.infrastructure.persistence.mybatis;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusPropertiesCustomizer;
import org.apache.commons.lang3.ArrayUtils;

/**
 * 插件 Mapper XML 路径的登记，插件不复制 SqlSessionFactory，只把自己的 XML 追加到 {@code mapper-locations}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public final class MapperLocationUtils {

    /**
     * 只提供静态方法
     */
    private MapperLocationUtils() {
    }

    /**
     * 追加一个 Mapper XML 路径；保留应用已有的路径，已登记时不重复追加
     *
     * @param location XML 路径，如 {@code classpath*:plugin-mapper/log/*.xml}
     * @return {@link MybatisPlusPropertiesCustomizer} 位置追加器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static MybatisPlusPropertiesCustomizer appendLocation(String location) {
        return properties -> {
            String[] locations = properties.getMapperLocations();
            if (!ArrayUtils.contains(locations, location)) {
                properties.setMapperLocations(ArrayUtils.add(locations, location));
            }
        };
    }
}
