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

package cn.zclabs.panova.modules.system.api.exports.spi;


import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeFieldDTO;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 业务模块提供的导出器：VO 类型、自定义字段、示例，以及按当前数据权限取数；模板由管理员在单据模板页维护
 * <p>
 * 模板可用的字段来自 VO 上标了 {@link ExportColumn} 的字段，路径为 {@code 记录名.字段名}，例如 {@code order.billNo}；
 * 系统用 {@code ExporterRegistry} 收集，供模板维护页列出字段、统一接口校验权限和后台任务取数；
 * 业务接口调用 {@code SysExportApi} 时显式传入自己的实现
 *
 * @param <V> 导出 VO
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-26
 */
public interface Exporter<V> {

    /**
     * 业务模块
     *
     * @return {@link String} 例如 sales
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    String businessModule();

    /**
     * 业务类型
     *
     * @return {@link String} 例如 order
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    String businessType();

    /**
     * 导出权限，统一模板接口和后台任务按它校验
     *
     * @return {@link String} 权限码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    String exportPermission();

    /**
     * 模板里一条记录的名称，字段路径以它开头，列表方式写作 {@code records.记录名.字段名}
     *
     * @return {@link String} 例如 order
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    String recordKey();

    /**
     * 导出 VO 类型，标了 {@link ExportColumn} 的字段可以用在模板里
     *
     * @return {@link Class} VO 类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    Class<V> recordType();

    /**
     * 声明的自定义字段及值类型，模板维护默认值，调用方可传本次值
     *
     * @return {@link Map} 字段名与值类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    Map<String, Class<?>> customFields();

    /**
     * 管理员预览模板时使用的示例记录
     *
     * @return {@link Object} 示例 VO，导出字段都应有值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    V example();


    /**
     * 按当前数据权限批量读取记录，有记录不可读时整批拒绝
     *
     * @param ids 业务记录 ID，已去重
     * @return {@link List} 记录，顺序不限，系统按传入顺序重排
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    List<V> load(List<Long> ids);

    /**
     * 记录的 ID
     *
     * @param record 记录
     * @return {@link Long} 记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    Long recordId(V record);

    /**
     * 记录的单号，用于生成的文件名、存档附件和日志
     *
     * @param record 记录
     * @return {@link String} 单号，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    String recordNo(V record);

    /**
     * 按筛选条件和业务排序取记录 ID
     *
     * @param query 筛选与排序
     * @param limit 数量上限
     * @return {@link List} 有序的记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    List<Long> listIds(Map<String, Object> query, int limit);

    /**
     * 提交前按筛选条件估算数量
     *
     * @param query 筛选与排序
     * @return {@code long} 当前可见的记录数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    long count(Map<String, Object> query);

    /**
     * 按语言环境构造模板预览使用的示例对象
     *
     * @param locale 语言环境
     * @return {@code V} 示例对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default V example(Locale locale) {
        return example();
    }

    /**
     * 导出数据时校验的权限标识，默认沿用单据导出权限
     *
     * @return {@link String} 权限码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default String datasetPermission() {
        return exportPermission();
    }

    /**
     * 导出数据时可选择的时间字段
     *
     * @return {@link List} 时间字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default List<ExportTimeFieldDTO> timeFields() {
        return List.of();
    }
}
