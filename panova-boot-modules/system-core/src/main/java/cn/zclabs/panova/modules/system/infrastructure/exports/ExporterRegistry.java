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

package cn.zclabs.panova.modules.system.infrastructure.exports;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 收集业务模块登记的导出器，按业务模块和类型查找；启动时检查同一业务只登记一个
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-26
 */
@Component
public class ExporterRegistry {

    /**
     * 模板引擎预留的顶级命名空间，业务导出器不得将其用作记录键
     */
    private static final Set<String> RESERVED_RECORD_KEYS = Set.of("label", "meta");

    /**
     * 按业务编码（模块:类型）登记的导出器
     */
    private final Map<String, Exporter<?>> exporters;

    /**
     * 登记各业务模块的导出器
     *
     * @param exporters 业务模块提供的实现
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public ExporterRegistry(List<Exporter<?>> exporters) {
        exporters.forEach(ExporterRegistry::assertValidRecordKey);
        this.exporters = exporters.stream()
            .collect(Collectors.toUnmodifiableMap(ExporterRegistry::businessCode, Function.identity()));
    }

    /**
     * 导出器的记录键不能为空，也不能使用保留名称 {@code label} 或 {@code meta}
     *
     * @param exporter 业务导出器
     * @throws IllegalArgumentException 记录名为空或占用预留名时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static void assertValidRecordKey(Exporter<?> exporter) {
        String key = exporter.recordKey();
        if (StringUtils.isBlank(key) || RESERVED_RECORD_KEYS.contains(key.trim().toLowerCase(java.util.Locale.ROOT))) {
            throw new IllegalArgumentException("导出器记录名不能使用保留键 label/meta 或空值: %s".formatted(key));
        }
    }

    /**
     * 按业务查找导出器
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @return {@link Optional} 已登记的实现，没有登记时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public Optional<Exporter<?>> find(String businessModule, String businessType) {
        return Optional.ofNullable(exporters.get(FileBusinessType.of(businessModule, businessType).code()));
    }

    /**
     * 按业务读取导出器
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @return {@link Exporter} 已登记的实现
     * @throws BizException 业务没有登记导出器时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public Exporter<?> require(String businessModule, String businessType) {
        return find(businessModule, businessType)
            .orElseThrow(() -> BizException.i18n("file.template.business-invalid"));
    }

    /**
     * 确认业务接口传入的实现已经登记，后台任务执行时按业务重新查找同一个实现
     *
     * @param exporter 业务接口传入的实现
     * @return {@link Exporter} 登记的同一个实现
     * @throws BizException 实现没有登记时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public Exporter<?> require(Exporter<?> exporter) {
        assertValidRecordKey(exporter);
        Exporter<?> registered = require(exporter.businessModule(), exporter.businessType());
        if (registered != exporter) {
            throw new IllegalStateException("导出器未登记: %s".formatted(businessCode(exporter)));
        }
        return registered;
    }

    /**
     * 已登记导出器的业务编码
     *
     * @return {@link List} 按编码排序的业务编码（模块:类型）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public List<String> businessCodes() {
        return exporters.keySet().stream().sorted().toList();
    }

    /**
     * 实现所属的业务编码
     *
     * @param exporter 导出器
     * @return {@link String} 模块:类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    private static String businessCode(Exporter<?> exporter) {
        return FileBusinessType.of(exporter.businessModule(), exporter.businessType()).code();
    }
}
