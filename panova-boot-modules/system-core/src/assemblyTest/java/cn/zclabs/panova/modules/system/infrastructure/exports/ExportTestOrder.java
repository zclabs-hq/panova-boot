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

import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.exports.spi.ExportColumn;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import org.springframework.context.support.StaticMessageSource;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 导出测试用的订单 VO，字段与销售订单的导出字段一致
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-27
 */
public class ExportTestOrder {

    /** 订单 ID，不是导出字段 */
    private Long id;

    /** 单号 */
    @ExportColumn
    private String billNo;

    /** 组织 */
    @ExportColumn
    private String orgName;

    /** 部门 */
    @ExportColumn
    private String deptName;

    /** 单据类型，按字典显示 */
    @ExportColumn(dict = "sales_bill_type", label = "sales.order.export.billType")
    private String billType;

    /** 金额 */
    @ExportColumn
    private BigDecimal amount;

    /** 状态 */
    @ExportColumn
    private String status;

    /** 备注 */
    @ExportColumn
    private String remark;

    /** 创建时间 */
    @ExportColumn
    private Instant createdAt;

    /**
     * 测试订单
     *
     * @param id 订单 ID，单号和金额由它生成
     * @return {@link ExportTestOrder} 订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    public static ExportTestOrder of(long id) {
        var order = new ExportTestOrder();
        order.id = id;
        order.billNo = "SO-%02d".formatted(id);
        order.orgName = "总部";
        order.deptName = "销售部";
        order.billType = "STANDARD";
        order.amount = BigDecimal.valueOf(id, 2);
        order.status = "DRAFT";
        order.remark = "中文验收";
        order.createdAt = Instant.parse("2026-11-18T16:30:00Z");
        return order;
    }

    public Long getId() {
        return id;
    }

    public String getBillNo() {
        return billNo;
    }

    public String getOrgName() {
        return orgName;
    }

    public String getDeptName() {
        return deptName;
    }

    public String getBillType() {
        return billType;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getStatus() {
        return status;
    }

    public String getRemark() {
        return remark;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * 按测试订单的固定列构造导出模型
     *
     * @param dictApi 字典服务
     * @return {@link ExportModelBuilder} 使用测试消息源的导出模型构建器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static ExportModelBuilder modelBuilder(SysDictApi dictApi) {
        return new ExportModelBuilder(dictApi, JsonMapper.builder().build(), new StaticMessageSource(),
            mock(FieldPermissionCatalog.class), FieldPermissionAuthorizer.ALLOW_ALL);
    }

    /**
     * 按 ID 返回测试订单的导出器
     *
     * @return {@link Exporter} 导出器替身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @SuppressWarnings("unchecked")
    public static Exporter<ExportTestOrder> exporter() {
        Exporter<ExportTestOrder> exporter = mock(Exporter.class);
        when(exporter.businessModule()).thenReturn("sales");
        when(exporter.businessType()).thenReturn("order");
        when(exporter.recordKey()).thenReturn("order");
        when(exporter.recordType()).thenReturn(ExportTestOrder.class);
        when(exporter.load(anyList())).thenAnswer(call -> call.<List<Long>>getArgument(0).stream()
            .map(ExportTestOrder::of).toList());
        when(exporter.recordId(any())).thenAnswer(call -> call.<ExportTestOrder>getArgument(0).getId());
        when(exporter.recordNo(any())).thenAnswer(call -> call.<ExportTestOrder>getArgument(0).getBillNo());
        return exporter;
    }
}
