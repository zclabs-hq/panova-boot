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

package cn.zclabs.panova.modules.system.api.customfield.spi;

/**
 * 业务模块声明支持自定义字段的实体与表格映射，系统启动时收集
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public interface CustomFieldEntityProvider {

    /**
     * 业务实体编码，例如 {@code sales.order}
     *
     * @return {@link String} 全局唯一的实体编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    String entityCode();

    /**
     * 实体展示名称的国际化资源键
     *
     * @return {@link String} i18n 资源键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    String labelKey();

    /**
     * 实体对应的表格筛选标识，用于挂载动态筛选字段
     *
     * @return {@link String} 表格标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    String tableKey();

    /**
     * 声明该实体的导入模板是否支持动态自定义列
     *
     * @return {@code boolean} 默认不支持动态列导入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    default boolean supportsCustomFieldImport() {
        return false;
    }

    /**
     * 检查当前租户历史业务数据（含回收站软删记录）是否仍保存指定自定义字段键的值
     * <p>
     * 用于阻止删除旧受控字段后立即复用同一键名，避免旧单据历史值串入新定义
     *
     * @param fieldKey 自定义字段原始键（不含 {@code ext.} 前缀）
     * @return {@code boolean} 存在历史键值时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    default boolean hasStoredFieldValue(String fieldKey) {
        return false;
    }
}
