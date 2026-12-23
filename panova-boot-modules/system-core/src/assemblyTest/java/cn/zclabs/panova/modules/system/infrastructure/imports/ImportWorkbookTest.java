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

package cn.zclabs.panova.modules.system.infrastructure.imports;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportContext;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportSourceFile;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportWorkbookBatch;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.apache.fesod.sheet.annotation.ExcelProperty;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link ImportWorkbook} 多格式工作簿读取与校验单元测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@DisplayName("导入工作簿读取与校验测试")
class ImportWorkbookTest {

    /**
     * 校验器工厂
     */
    private static ValidatorFactory validatorFactory;

    /**
     * 被测工作簿读取器
     */
    private static ImportWorkbook workbookReader;

    /**
     * 初始化 Jakarta Bean Validation 校验器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        Validator validator = validatorFactory.getValidator();
        workbookReader = new ImportWorkbook(validator);
    }

    /**
     * 释放校验器资源
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @AfterAll
    static void tearDownValidator() {
        validatorFactory.close();
    }

    @Test
    @DisplayName("同一批次可读取 XLSX、带 BOM 的 UTF-8 CSV 和 GB18030 编码的 CSV")
    void shouldReadMixedXlsxAndCsvFiles() throws IOException {
        byte[] xlsxBytes = createSampleXlsx(1, List.of(
            List.of("标准订单", "100.50", "第一单")
        ));
        byte[] bomCsvBytes = prependBom("单据类型,金额,备注\n\"加急,订单\",200.00,第二单\r\n\r\n"
            .getBytes(StandardCharsets.UTF_8));
        byte[] gbkCsvBytes = "单据类型,金额,备注\r\n普通订单,300.25,中文备注\r\n"
            .getBytes(Charset.forName("GB18030"));

        TaskProgress progress = mock(TaskProgress.class);
        ImportContext ctx = context(Locale.SIMPLIFIED_CHINESE, 1, 10, List.of(
            sourceFile("first.xlsx", "xlsx", xlsxBytes),
            sourceFile("second.csv", "csv", bomCsvBytes),
            sourceFile("third.csv", "csv", gbkCsvBytes)
        ));

        ImportWorkbookBatch<SampleRow> batch = workbookReader.read(ctx, SampleRow.class, progress, (row, reject) -> {
            if ("普通订单".equals(row.getBillType()) && row.getAmount().compareTo(new BigDecimal("500")) > 0) {
                reject.accept("金额过高");
            }
        });

        assertThat(batch.errors()).isEmpty();
        assertThat(batch.rows()).hasSize(3);
        assertThat(batch.rows().get(0).getBillType()).isEqualTo("标准订单");
        assertThat(batch.rows().get(1).getBillType()).isEqualTo("加急,订单");
        assertThat(batch.rows().get(2).getRemark()).isEqualTo("中文备注");
        verify(progress, times(3)).heartbeat();
    }

    @Test
    @DisplayName("缺少必填列时，按当前语言选择分隔符并列出缺失的列名")
    void shouldUseLocalizedSeparatorForMissingHeaders() {
        Locale previous = LocaleContextHolder.getLocale();
        try {
            LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
            assertThatThrownBy(() -> ImportWorkbook.assertHeaders(List.of("备注"), SampleRow.class))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getMessageArgs()[0])
                .isEqualTo("单据类型、金额");

            LocaleContextHolder.setLocale(Locale.US);
            assertThatThrownBy(() -> ImportWorkbook.assertHeaders(List.of("备注"), SampleRow.class))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getMessageArgs()[0])
                .isEqualTo("单据类型, 金额");
        } finally {
            LocaleContextHolder.setLocale(previous);
        }
    }

    @Test
    @DisplayName("多个文件的总行数超过 maxRows 时停止读取并报错")
    void shouldRejectWhenTotalRowsExceedMaxRows() throws IOException {
        byte[] csv1 = "单据类型,金额\n标准订单,10\n标准订单,20\n".getBytes(StandardCharsets.UTF_8);
        byte[] csv2 = "单据类型,金额\n标准订单,30\n标准订单,40\n".getBytes(StandardCharsets.UTF_8);

        ImportContext ctx = context(Locale.SIMPLIFIED_CHINESE, 1, 3, List.of(
            sourceFile("a.csv", "csv", csv1),
            sourceFile("b.csv", "csv", csv2)
        ));

        ImportWorkbookBatch<SampleRow> batch = workbookReader.read(ctx, SampleRow.class, mock(TaskProgress.class));
        assertThat(batch.errors()).hasSize(1);
        assertThat(batch.errors().getFirst().reason()).contains("3");
        assertThat(batch.errors().getFirst().file()).isNull();
        assertThat(batch.errors().getFirst().row()).isNull();
    }

    @Test
    @DisplayName("记录单元格转换、Bean 校验和业务校验中的错误，行号从 1 开始")
    void shouldCollectConversionBeanAndBusinessErrorsWithFileAndRow() throws IOException {
        byte[] xlsxBytes = createSampleXlsx(2, List.of(
            List.of("标准订单", "abc", "第3行转换错"),
            List.of("", "-5", "第4行校验错"),
            List.of("禁止类型", "88", "第5行业务错")
        ));

        ImportContext ctx = context(Locale.SIMPLIFIED_CHINESE, 2, null, List.of(
            sourceFile("orders.xlsx", "xlsx", xlsxBytes)
        ));

        ImportWorkbookBatch<SampleRow> batch = workbookReader.read(ctx, SampleRow.class, null, (row, reject) -> {
            if ("禁止类型".equals(row.getBillType())) {
                reject.accept("不支持该单据类型");
            }
        });

        assertThat(batch.errors()).hasSize(4);
        assertThat(batch.errors().get(0).file()).isEqualTo("orders.xlsx");
        assertThat(batch.errors().get(0).row()).isEqualTo(3);
        assertThat(batch.errors().get(0).reason()).contains("金额");

        assertThat(batch.errors().get(1).row()).isEqualTo(4);
        assertThat(batch.errors().get(2).row()).isEqualTo(4);

        assertThat(batch.errors().get(3).row()).isEqualTo(5);
        assertThat(batch.errors().get(3).reason()).isEqualTo("不支持该单据类型");
    }

    private ImportContext context(Locale locale, int headerRow, Integer maxRows, List<ImportSourceFile> files) {
        return new ImportContext() {
            @Override
            public Long taskId() {
                return 1L;
            }

            @Override
            public Long tenantId() {
                return 1L;
            }

            @Override
            public Long operatorId() {
                return 1L;
            }

            @Override
            public Locale locale() {
                return locale;
            }

            @Override
            public Long templateId() {
                return 100L;
            }

            @Override
            public String purpose() {
                return "order.create";
            }

            @Override
            public int headerRow() {
                return headerRow;
            }

            @Override
            public Integer maxRows() {
                return maxRows;
            }

            @Override
            public List<ImportSourceFile> files() {
                return files;
            }

            @Override
            public Long businessId() {
                return null;
            }

            @Override
            public String businessNo() {
                return null;
            }

            @Override
            public String remark() {
                return null;
            }

            @Override
            public Map<String, Object> extra() {
                return Map.of();
            }

            @Override
            public void writeAtomically(Runnable action) {
                action.run();
            }
        };
    }

    private ImportSourceFile sourceFile(String name, String ext, byte[] bytes) {
        return new ImportSourceFile() {
            @Override
            public Long fileId() {
                return 10L;
            }

            @Override
            public String originalName() {
                return name;
            }

            @Override
            public String extension() {
                return ext;
            }

            @Override
            public long sizeBytes() {
                return bytes.length;
            }

            @Override
            public InputStream openStream() {
                return new ByteArrayInputStream(bytes);
            }
        };
    }

    private byte[] createSampleXlsx(int headerRow, List<List<String>> dataRows) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("导入");
            for (int r = 0; r < headerRow - 1; r++) {
                sheet.createRow(r).createCell(0).setCellValue("填写说明");
            }
            Row header = sheet.createRow(headerRow - 1);
            header.createCell(0).setCellValue("单据类型");
            header.createCell(1).setCellValue("金额");
            header.createCell(2).setCellValue("备注");
            for (int i = 0; i < dataRows.size(); i++) {
                Row row = sheet.createRow(headerRow + i);
                List<String> values = dataRows.get(i);
                for (int c = 0; c < values.size(); c++) {
                    row.createCell(c).setCellValue(values.get(c));
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private byte[] prependBom(byte[] content) {
        byte[] result = new byte[content.length + 3];
        result[0] = (byte) 0xEF;
        result[1] = (byte) 0xBB;
        result[2] = (byte) 0xBF;
        System.arraycopy(content, 0, result, 3, content.length);
        return result;
    }

    /**
     * 测试用行映射 DTO
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static class SampleRow {

        /**
         * 单据类型
         */
        @NotBlank(message = "不能为空")
        @ExcelProperty("单据类型")
        private String billType;

        /**
         * 金额
         */
        @NotNull(message = "不能为空")
        @DecimalMin(value = "0.01", message = "须大于 0")
        @ExcelProperty("金额")
        private BigDecimal amount;

        /**
         * 备注
         */
        @ExcelProperty("备注")
        private String remark;

        /**
         * 获取单据类型
         *
         * @return {@link String} 单据类型
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public String getBillType() {
            return billType;
        }

        /**
         * 设置单据类型
         *
         * @param billType 单据类型
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public void setBillType(String billType) {
            this.billType = billType;
        }

        /**
         * 获取金额
         *
         * @return {@link BigDecimal} 金额
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public BigDecimal getAmount() {
            return amount;
        }

        /**
         * 设置金额
         *
         * @param amount 金额
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public void setAmount(BigDecimal amount) {
            this.amount = amount;
        }

        /**
         * 获取备注
         *
         * @return {@link String} 备注
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public String getRemark() {
            return remark;
        }

        /**
         * 设置备注
         *
         * @param remark 备注
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public void setRemark(String remark) {
            this.remark = remark;
        }
    }
}
