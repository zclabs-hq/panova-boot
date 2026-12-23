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

package cn.zclabs.panova.modules.system.infrastructure.template;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysDatasetInspectVO;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * 验证 XLSX 和 CSV 模板的列识别、跨工作表和区域公式的列锁定，以及未知占位符的处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class DatasetTemplateInspectorTest {

    @Test
    void inspectsSampleOrderListWorkbookWithBannerAboveHeaders() throws Exception {
        byte[] sample = new ClassPathResource("file-templates-test/order-list.xlsx").getContentAsByteArray();
        Set<String> known = Set.of("order.billNo", "order.orgName", "order.deptName", "order.billType",
            "order.amount", "order.status", "order.createdAt", "order.remark");

        SysDatasetInspectVO result = DatasetTemplateInspector.inspect("order-list.xlsx", sample, known);

        assertThat(result.valid()).isTrue();
        assertThat(result.headerRow()).isEqualTo(3);
        assertThat(result.dataRow()).isEqualTo(4);
        assertThat(result.unknownPlaceholders()).isEmpty();
        assertThat(result.columns()).extracting(ExportDatasetColumnDTO::key, ExportDatasetColumnDTO::letter)
            .containsExactly(
                tuple("order.billNo", "A"),
                tuple("order.orgName", "B"),
                tuple("order.deptName", "C"),
                tuple("order.billType", "D"),
                tuple("order.amount", "E"),
                tuple("order.status", "F"),
                tuple("order.createdAt", "G"),
                tuple("order.remark", "H"));
    }

    @Test
    void locksFormulaColumnsAndAllReferencedColumnsIncludingAreaAndCrossSheetFormulas() throws Exception {
        byte[] bytes;
        try (var workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet("Orders");
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("单号");
            header.createCell(1).setCellValue("数量");
            header.createCell(2).setCellValue("单价");
            header.createCell(3).setCellValue("小计");
            header.createCell(4).setCellValue("备注");

            var data = sheet.createRow(1);
            data.createCell(0).setCellValue("{records.order.billNo}");
            data.createCell(1).setCellValue("{records.order.qty}");
            data.createCell(2).setCellValue("{records.order.price}");
            data.createCell(3).setCellFormula("B2*C2");
            data.createCell(4).setCellValue("{records.order.remark}");

            var summarySheet = workbook.createSheet("Summary");
            summarySheet.createRow(0).createCell(0).setCellFormula("SUM(Orders!B2:D2)");

            var out = new ByteArrayOutputStream();
            workbook.write(out);
            bytes = out.toByteArray();
        }

        Set<String> known = Set.of("order.billNo", "order.qty", "order.price", "order.remark");
        SysDatasetInspectVO result = DatasetTemplateInspector.inspect("calc.xlsx", bytes, known);

        assertThat(result.valid()).isTrue();
        assertThat(result.columns())
            .extracting(ExportDatasetColumnDTO::letter, ExportDatasetColumnDTO::key,
                ExportDatasetColumnDTO::locked, ExportDatasetColumnDTO::optional)
            .containsExactly(
                tuple("A", "order.billNo", false, true),
                tuple("B", "order.qty", true, false),
                tuple("C", "order.price", true, false),
                tuple("D", "formula.D", true, false),
                tuple("E", "order.remark", false, true));
    }

    @Test
    void inspectsCsvWithBomAndQuotedHeadersAndCollectsUnknownPlaceholders() {
        String csv = "\uFEFF\"单号,含逗号\",金额,不存在列\n{records.order.billNo},{order.amount},{order.missing}\n";
        SysDatasetInspectVO result = DatasetTemplateInspector.inspect("export.csv",
            csv.getBytes(StandardCharsets.UTF_8), Set.of("order.billNo", "order.amount"));

        assertThat(result.valid()).isFalse();
        assertThat(result.headerRow()).isEqualTo(1);
        assertThat(result.dataRow()).isEqualTo(2);
        assertThat(result.unknownPlaceholders()).containsExactly("order.missing");
        assertThat(result.columns()).extracting(ExportDatasetColumnDTO::header, ExportDatasetColumnDTO::locked)
            .containsExactly(tuple("单号,含逗号", false), tuple("金额", false), tuple("不存在列", false));
    }

    @Test
    void rejectsUnsupportedExtensionsAndEmptyFiles() {
        assertThatThrownBy(() -> DatasetTemplateInspector.inspect("bad.docx", new byte[]{1, 2}, Set.of()))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("file.template.source.invalid"));
        assertThatThrownBy(() -> DatasetTemplateInspector.inspect("empty.csv", new byte[0], Set.of()))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("file.template.source.invalid"));
    }
}
