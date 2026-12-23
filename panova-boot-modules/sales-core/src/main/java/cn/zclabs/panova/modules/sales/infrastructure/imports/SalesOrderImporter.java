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

package cn.zclabs.panova.modules.sales.infrastructure.imports;

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.sales.api.enums.SalesBillType;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderCreateDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderImportRowDTO;
import cn.zclabs.panova.modules.sales.application.service.SalesOrderService;
import cn.zclabs.panova.modules.system.api.enums.FileBusinessSource;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import cn.zclabs.panova.modules.system.api.imports.spi.*;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * 销售订单业务导入器
 * <p>
 * “新增订单”先通过 {@link ImportWorkbookReader} 读取并校验所有文件，再调用 {@link ImportContext#writeAtomically(Runnable)}
 * 在同一事务中创建整批销售订单
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@Component
public class SalesOrderImporter implements Importer {

    /**
     * 新增订单导入用途编码
     */
    public static final String PURPOSE_CREATE = "order.create";

    /**
     * 表格读取与行校验工具
     */
    private final ImportWorkbookReader importWorkbookReader;

    /**
     * 销售订单应用服务
     */
    private final SalesOrderService salesOrderService;

    /**
     * 销售订单对象装配器
     */
    private final SalesOrderAssembler salesOrderAssembler;

    /**
     * 国际化消息源
     */
    private final MessageSource messageSource;

    /**
     * Spring 注入构造器
     *
     * @param importWorkbookReader 表格读取接口
     * @param salesOrderService    销售订单应用服务
     * @param salesOrderAssembler  销售订单装配器
     * @param messageSource        国际化消息源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Autowired
    public SalesOrderImporter(
        ImportWorkbookReader importWorkbookReader,
        SalesOrderService salesOrderService,
        SalesOrderAssembler salesOrderAssembler,
        MessageSource messageSource
    ) {
        this.importWorkbookReader = importWorkbookReader;
        this.salesOrderService = salesOrderService;
        this.salesOrderAssembler = salesOrderAssembler;
        this.messageSource = Objects.requireNonNullElseGet(messageSource, I18nUtils::fallbackMessageSource);
    }

    /**
     * 供单元测试使用的简化构造器
     *
     * @param importWorkbookReader 表格读取接口
     * @param salesOrderService    销售订单应用服务
     * @param salesOrderAssembler  销售订单装配器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    SalesOrderImporter(
        ImportWorkbookReader importWorkbookReader,
        SalesOrderService salesOrderService,
        SalesOrderAssembler salesOrderAssembler
    ) {
        this(importWorkbookReader, salesOrderService, salesOrderAssembler, I18nUtils.fallbackMessageSource());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Override
    public String businessModule() {
        return FileBusinessSource.SALES_ORDER.getModule();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Override
    public String businessType() {
        return FileBusinessSource.SALES_ORDER.getType();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Override
    public String importPermission() {
        return "sls:order:import";
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public List<ImportPurpose> purposes() {
        return List.of(ImportPurpose.builder()
            .code(PURPOSE_CREATE)
            .nameKey("sales.order.import.create")
            .scope(ImportScope.LIST)
            .supportedFormats(List.of(FileFormat.XLSX))
            .build());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public ImportResult handle(ImportContext ctx, TaskProgress progress) {
        salesOrderService.assertImportable();
        ImportWorkbookBatch<SalesOrderImportRowDTO> batch = importWorkbookReader.read(
            ctx,
            SalesOrderImportRowDTO.class,
            progress,
            (row, reject) -> validateBusinessRow(row, ctx.locale(), reject)
        );
        if (!batch.errors().isEmpty()) {
            return ImportResult.ofErrors(batch.errors());
        }
        List<SalesOrderCreateDTO> commands = batch.rows().stream()
            .map(salesOrderAssembler::toCreateDTO)
            .toList();
        ctx.writeAtomically(() -> DataScopeContextHolder.callWithWriteRules(() -> {
            salesOrderService.createBatch(commands);
            return null;
        }));
        return ImportResult.ok(commands.size());
    }

    /**
     * 校验每行订单的枚举值，按导入语言返回错误原因
     *
     * @param row    销售订单导入行
     * @param locale 语言环境
     * @param reject 失败原因收集器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void validateBusinessRow(SalesOrderImportRowDTO row, Locale locale, Consumer<String> reject) {
        try {
            SalesBillType.requireValid(row.getBillType());
        } catch (BizException ex) {
            reject.accept(I18nUtils.getMessage(messageSource, ex, LocaleUtils.normalize(locale)));
        }
    }
}
