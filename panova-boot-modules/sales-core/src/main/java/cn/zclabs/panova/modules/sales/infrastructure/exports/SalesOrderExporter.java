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

package cn.zclabs.panova.modules.sales.infrastructure.exports;

import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderQueryDTO;
import cn.zclabs.panova.modules.sales.application.service.SalesOrderService;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.system.api.enums.FileBusinessSource;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeFieldDTO;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 声明销售订单的导出字段和装箱说明，按用户的行级权限读取订单
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-26
 */
@Component
@RequiredArgsConstructor
public class SalesOrderExporter implements Exporter<SalesOrderVO> {

    /**
     * 模板中订单的名称，字段写作 order.billNo
     */
    private static final String RECORD_KEY = "order";

    /**
     * 装箱说明，模板维护默认值，导出时可传本次值
     */
    private static final String PACKING_NOTE = "packingNote";

    /**
     * 数据导出弹框可选的时间字段定义
     */
    private static final List<ExportTimeFieldDTO> TIME_FIELDS = List.of(
        ExportTimeFieldDTO.builder().key("createdAt").label("sales.order.export.createdAt").build(),
        ExportTimeFieldDTO.builder().key("updatedAt").label("sales.order.export.updatedAt").build()
    );

    private final SalesOrderService salesOrderService;

    private final SalesOrderRepository salesOrderRepository;

    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public String businessModule() {
        return FileBusinessSource.SALES_ORDER.getModule();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public String businessType() {
        return FileBusinessSource.SALES_ORDER.getType();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public String exportPermission() {
        return "sls:order:export";
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public String datasetPermission() {
        return "sls:order:export-data";
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public List<ExportTimeFieldDTO> timeFields() {
        return TIME_FIELDS;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public String recordKey() {
        return RECORD_KEY;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public Class<SalesOrderVO> recordType() {
        return SalesOrderVO.class;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public Map<String, Class<?>> customFields() {
        return Map.of(PACKING_NOTE, String.class);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public SalesOrderVO example() {
        return example(Locale.SIMPLIFIED_CHINESE);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public SalesOrderVO example(Locale locale) {
        boolean english = LocaleUtils.isEnglish(locale);
        return SalesOrderVO.builder()
            .id(0L)
            .billNo("SO-0012")
            .billType("STANDARD")
            .orgName(english ? "Mingchuan Trading" : "明川贸易")
            .deptName(english ? "Sales Dept. 1" : "销售一部")
            .amount(new BigDecimal("1280.50"))
            .status("DRAFT")
            .remark(english ? "Please verify order number before delivery" : "交货前请核对单号")
            .extFields(Map.of())
            .createdAt(Instant.parse("2026-11-18T02:30:00Z"))
            .build();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public List<SalesOrderVO> load(List<Long> ids) {
        return fieldPermissionAuthorizer.inBatch(() -> salesOrderService.listExportRows(ids));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public Long recordId(SalesOrderVO record) {
        return record.getId();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public String recordNo(SalesOrderVO record) {
        return record.getBillNo();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public List<Long> listIds(Map<String, Object> query, int limit) {
        if (limit < 0) {
            throw BizException.i18n("export.range.invalid");
        }

        // 多查一条用于判断是否超限
        List<Long> ids = salesOrderRepository.findMatchingIds(parseQuery(query), (long) limit + 1);
        if (ids.size() > limit) {
            throw BizException.i18n("export.range.invalid");
        }
        return List.copyOf(ids);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    public long count(Map<String, Object> query) {
        return salesOrderRepository.countMatching(parseQuery(query));
    }

    /**
     * 将导出参数转换为查询条件，若单据类型字段对当前用户隐藏则忽略该筛选条件，防止旁路推断枚举值
     *
     * @param query 导出筛选参数映射
     * @return {@link SalesOrderQueryDTO} 处理后的查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private SalesOrderQueryDTO parseQuery(Map<String, Object> query) {
        SalesOrderQueryDTO filters = ObjectUtils.isEmpty(query)
            ? new SalesOrderQueryDTO()
            : JsonUtils.convertValue(query, SalesOrderQueryDTO.class);
        if (filters == null) {
            filters = new SalesOrderQueryDTO();
        }
        if (fieldPermissionAuthorizer.getLevel(SalesDataResources.ORDER, "billType")
            == FieldPermissionLevel.HIDDEN) {
            filters.setBillType(null);
        }
        return filters;
    }
}
