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

package cn.zclabs.panova.modules.system.infrastructure.file;

import cn.zclabs.panova.modules.system.api.file.spi.FileAccessProvider;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 启动时收集各业务模块登记的单据访问判断，按业务类型查找；同一业务类型重复登记时启动失败
 * <p>
 * 只有登记了判断的业务类型才能按单据访问文件，单据文件读写和单据模板都以这里为准
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Component
public class FileAccessRegistry {

    /**
     * 业务类型编码到单据访问判断的映射
     */
    private final Map<String, FileAccessProvider> providers;

    /**
     * 汇总各业务模块的单据访问判断
     *
     * @param providers 各业务模块的单据访问判断
     * @throws IllegalStateException 同一业务类型登记了多个判断时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public FileAccessRegistry(List<FileAccessProvider> providers) {
        this.providers = providers.stream()
            .collect(Collectors.toUnmodifiableMap(provider -> provider.businessType().code(), Function.identity()));
    }

    /**
     * 按业务模块和业务类型查找单据访问判断
     *
     * @param module 业务模块，可为空
     * @param type   业务类型
     * @return {@link Optional} 单据访问判断；业务模块为空或没有登记时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public Optional<FileAccessProvider> find(String module, String type) {
        if (module == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(providers.get(FileBusinessType.of(module, type).code()));
    }
}
