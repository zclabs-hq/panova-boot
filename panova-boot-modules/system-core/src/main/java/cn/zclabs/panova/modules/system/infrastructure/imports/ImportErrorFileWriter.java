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
import cn.zclabs.panova.common.util.FileNameUtils;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportErrorDTO;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 生成导入错误清单和带标注的 XLSX 副本
 * <p>
 * 为所有导入格式生成 XLSX 错误清单，源文件为 XLSX 时还可在副本中标红出错行并追加错误原因
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Component
public class ImportErrorFileWriter {

    /**
     * Excel 工作表名最大长度
     */
    private static final int MAX_SHEET_NAME_LENGTH = 31;

    /**
     * 位置列默认宽度（字符数）
     */
    private static final int LOCATION_COLUMN_CHARS = 38;

    /**
     * 原因列默认宽度（字符数）
     */
    private static final int REASON_COLUMN_CHARS = 56;

    /**
     * Excel 列宽单位换算倍数
     */
    private static final int EXCEL_COLUMN_WIDTH_UNIT = 256;

    /**
     * 匹配 Excel 工作表名称中非法字符的正则表达式
     */
    private static final Pattern INVALID_SHEET_CHARS = Pattern.compile("[\\\\/?*\\[\\]:]");

    /**
     * 通用错误行高亮背景色 RGB（浅红 #FEE2E2）
     */
    private static final byte[] ERROR_FILL_RGB = {(byte) 0xFE, (byte) 0xE2, (byte) 0xE2};

    /**
     * 标注错误表头背景色 RGB（浅灰红 #FECACA）
     */
    private static final byte[] ERROR_HEADER_FILL_RGB = {(byte) 0xFE, (byte) 0xCA, (byte) 0xCA};

    /**
     * 表头浅灰背景色 RGB（#F3F4F6）
     */
    private static final byte[] NEUTRAL_HEADER_FILL_RGB = {(byte) 0xF3, (byte) 0xF4, (byte) 0xF6};

    /**
     * 国际化消息源
     */
    private final MessageSource messageSource;

    /**
     * Spring 注入构造器
     *
     * @param messageSource 国际化消息源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Autowired
    public ImportErrorFileWriter(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    /**
     * 供单元测试在不启动 Spring 的情况下使用
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    ImportErrorFileWriter() {
        this(I18nUtils.fallbackMessageSource());
    }

    /**
     * 生成包含全部错误明细的 XLSX 清单
     *
     * @param errors 错误列表
     * @param locale 任务目标语言环境
     * @return {@code byte[]} 生成的 XLSX 字节内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public byte[] writeGenericErrors(List<ImportErrorDTO> errors, Locale locale) {
        Locale effective = LocaleUtils.normalize(locale);
        List<ImportErrorDTO> safeErrors = Objects.requireNonNullElse(errors, List.of());

        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            String sheetName = sanitizeSheetName(message("import.error.sheet", effective));
            Sheet sheet = workbook.createSheet(sheetName);
            sheet.setColumnWidth(0, LOCATION_COLUMN_CHARS * EXCEL_COLUMN_WIDTH_UNIT);
            sheet.setColumnWidth(1, REASON_COLUMN_CHARS * EXCEL_COLUMN_WIDTH_UNIT);

            CellStyle headerStyle = createHeaderStyle(workbook, NEUTRAL_HEADER_FILL_RGB, IndexedColors.GREY_25_PERCENT);
            Row headerRow = sheet.createRow(0);
            Cell locationHeader = headerRow.createCell(0);
            locationHeader.setCellValue(message("import.error.location", effective));
            locationHeader.setCellStyle(headerStyle);

            Cell reasonHeader = headerRow.createCell(1);
            reasonHeader.setCellValue(message("import.error.reason", effective));
            reasonHeader.setCellStyle(headerStyle);

            CellStyle bodyStyle = createBodyStyle(workbook);
            for (int i = 0; i < safeErrors.size(); i++) {
                ImportErrorDTO error = safeErrors.get(i);
                Row row = sheet.createRow(i + 1);
                Cell locCell = row.createCell(0);
                locCell.setCellValue(formatLocation(error, effective));
                locCell.setCellStyle(bodyStyle);

                Cell reasonCell = row.createCell(1);
                reasonCell.setCellValue(StringUtils.defaultString(error.reason()));
                reasonCell.setCellStyle(bodyStyle);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw BizException.i18n("import.execution.failed");
        }
    }

    /**
     * 在原始 XLSX 文件的副本中标红出错行，并追加错误原因列
     *
     * @param originalXlsx 原始 XLSX 字节内容
     * @param headerRow    表头行号，从 1 开始
     * @param fileErrors   对应原文件的错误列表
     * @param locale       任务目标语言环境
     * @return {@code byte[]} 标注后的 XLSX 字节内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public byte[] annotateXlsx(byte[] originalXlsx, int headerRow, List<ImportErrorDTO> fileErrors, Locale locale) {
        // 1. 按工作表和行号归并错误并准备标注样式
        Locale effective = LocaleUtils.normalize(locale);
        Map<Integer, Map<Integer, List<String>>> grouped = groupErrorsBySheetAndRow(fileErrors);

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(originalXlsx));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle errorHeaderStyle = createHeaderStyle(workbook, ERROR_HEADER_FILL_RGB, IndexedColors.ROSE);
            CellStyle errorReasonCellStyle = createErrorCellStyle(workbook, null);
            Map<Short, CellStyle> rowHighlightCache = new HashMap<>();
            String reasonHeaderText = message("import.error.reason", effective);
            String reasonSeparator = message("import.error.reason-separator", effective);

            // 2. 逐张工作表标红出错行，在末列后追加错误原因
            for (Map.Entry<Integer, Map<Integer, List<String>>> sheetEntry : grouped.entrySet()) {
                int sheetIdx = sheetEntry.getKey();
                if (sheetIdx < 0 || sheetIdx >= workbook.getNumberOfSheets()) {
                    continue;
                }
                Sheet sheet = workbook.getSheetAt(sheetIdx);
                Map<Integer, List<String>> rowErrors = sheetEntry.getValue();
                if (rowErrors.isEmpty()) {
                    continue;
                }
                int headerRowIdx = Math.max(0, headerRow - 1);
                int errorCol = findErrorColumnIndex(sheet, headerRowIdx, rowErrors.keySet());
                annotateSheet(
                    workbook,
                    sheet,
                    headerRowIdx,
                    errorCol,
                    reasonHeaderText,
                    reasonSeparator,
                    rowErrors,
                    errorHeaderStyle,
                    errorReasonCellStyle,
                    rowHighlightCache
                );
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw BizException.i18n("import.execution.failed");
        }
    }

    /**
     * 判断给定错误集合中是否包含可定位到具体行的错误
     *
     * @param errors 错误集合
     * @return {@code boolean} 存在行级错误时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public boolean hasRowErrors(List<ImportErrorDTO> errors) {
        return !ObjectUtils.isEmpty(errors)
            && errors.stream().anyMatch(error -> error != null && error.row() != null && error.row() >= 1);
    }

    /**
     * 生成通用错误清单文件名
     *
     * @param baseName 模板名或任务基名
     * @param locale   语言环境
     * @return {@link String} 本地化后的清单文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public String genericFileName(String baseName, Locale locale) {
        Locale effective = LocaleUtils.normalize(locale);
        String cleanBase = FileNameUtils.sanitizeBaseName(baseName, "import");
        return cleanBase + message("import.error.file-suffix", effective) + ".xlsx";
    }

    /**
     * 为标有错误的 XLSX 副本生成文件名
     *
     * @param originalFileName 原始 XLSX 文件名
     * @param locale           语言环境
     * @return {@link String} 本地化后的标注文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public String annotatedFileName(String originalFileName, Locale locale) {
        Locale effective = LocaleUtils.normalize(locale);
        String cleanBase = FileNameUtils.sanitizeBaseName(originalFileName, "import");
        return cleanBase + message("import.error.annotated-suffix", effective) + ".xlsx";
    }

    /**
     * 按指定语言格式化出错位置
     *
     * @param error  错误条目
     * @param locale 语言环境
     * @return {@link String} 位置文案
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    String formatLocation(ImportErrorDTO error, Locale locale) {
        Locale effective = LocaleUtils.normalize(locale);
        if (error == null) {
            return message("import.error.location.whole", effective);
        }
        List<String> parts = new ArrayList<>(3);
        if (StringUtils.isNotBlank(error.file())) {
            parts.add(error.file().trim());
        }
        if (error.page() != null && error.page() >= 1) {
            parts.add(message("import.error.location.page", effective, error.page()));
        }
        if (error.row() != null && error.row() >= 1) {
            parts.add(message("import.error.location.row", effective, error.row()));
        }
        if (parts.isEmpty()) {
            return message("import.error.location.whole", effective);
        }
        return String.join(message("import.error.location.separator", effective), parts);
    }

    /**
     * 在工作表中追加错误原因列并标红出错行
     *
     * @param workbook          工作簿
     * @param sheet             目标工作表
     * @param headerRowIdx      表头行索引，从 0 开始
     * @param errorCol          错误列索引
     * @param reasonHeaderText  “错误原因”列的标题
     * @param reasonSeparator   同行多条错误的分隔符
     * @param rowErrors         按行号分组的错误，行号从 1 开始
     * @param errorHeaderStyle  “错误原因”列的表头样式
     * @param errorReasonStyle  “错误原因”列的单元格样式
     * @param rowHighlightCache 按原单元格样式缓存对应的高亮样式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void annotateSheet(Workbook workbook,
                               Sheet sheet,
                               int headerRowIdx,
                               int errorCol,
                               String reasonHeaderText,
                               String reasonSeparator,
                               Map<Integer, List<String>> rowErrors,
                               CellStyle errorHeaderStyle,
                               CellStyle errorReasonStyle,
                               Map<Short, CellStyle> rowHighlightCache) {
        Row header = sheet.getRow(headerRowIdx);
        if (header == null) {
            header = sheet.createRow(headerRowIdx);
        }
        Cell headerCell = header.createCell(errorCol);
        headerCell.setCellValue(reasonHeaderText);
        headerCell.setCellStyle(errorHeaderStyle);

        int desiredWidth = REASON_COLUMN_CHARS * EXCEL_COLUMN_WIDTH_UNIT;
        if (sheet.getColumnWidth(errorCol) < desiredWidth) {
            sheet.setColumnWidth(errorCol, desiredWidth);
        }

        for (Map.Entry<Integer, List<String>> rowEntry : rowErrors.entrySet()) {
            int poiRowIdx = rowEntry.getKey() - 1;
            if (poiRowIdx < 0) {
                continue;
            }
            Row row = sheet.getRow(poiRowIdx);
            if (row == null) {
                row = sheet.createRow(poiRowIdx);
            }
            for (int col = 0; col < errorCol; col++) {
                Cell cell = row.getCell(col);
                if (cell == null) {
                    cell = row.createCell(col);
                }
                CellStyle originalStyle = cell.getCellStyle();
                short key = originalStyle == null ? -1 : originalStyle.getIndex();
                CellStyle highlighted = rowHighlightCache.computeIfAbsent(
                    key,
                    ignored -> createErrorCellStyle(workbook, originalStyle)
                );
                cell.setCellStyle(highlighted);
            }
            Cell reasonCell = row.createCell(errorCol);
            reasonCell.setCellValue(String.join(reasonSeparator, rowEntry.getValue()));
            reasonCell.setCellStyle(errorReasonStyle);
        }
    }

    /**
     * 先按工作表分组，再按从 1 开始的行号汇总每行的错误原因
     *
     * @param fileErrors 原文件错误列表
     * @return {@link Map} 按工作表和行号分组的错误明细
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private Map<Integer, Map<Integer, List<String>>> groupErrorsBySheetAndRow(List<ImportErrorDTO> fileErrors) {
        Map<Integer, Map<Integer, List<String>>> grouped = new LinkedHashMap<>();
        if (fileErrors == null) {
            return grouped;
        }
        for (ImportErrorDTO error : fileErrors) {
            if (error == null || error.row() == null || error.row() < 1) {
                continue;
            }
            int sheetIdx = (error.page() != null && error.page() >= 1) ? error.page() - 1 : 0;
            Map<Integer, List<String>> rowMap = grouped.computeIfAbsent(sheetIdx, ignored -> new LinkedHashMap<>());
            List<String> reasons = rowMap.computeIfAbsent(error.row(), ignored -> new ArrayList<>());
            if (StringUtils.isNotBlank(error.reason())) {
                reasons.add(error.reason().trim());
            }
        }
        return grouped;
    }

    /**
     * 确定在工作表末尾追加错误原因列的位置
     *
     * @param sheet        目标工作表
     * @param headerRowIdx 表头行索引，从 0 开始
     * @param errorRows    出错行号集合，行号从 1 开始
     * @return {@code int} 错误原因列索引
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static int findErrorColumnIndex(Sheet sheet, int headerRowIdx, Set<Integer> errorRows) {
        int maxCols = 0;
        Row header = sheet.getRow(headerRowIdx);
        if (header != null && header.getLastCellNum() > maxCols) {
            maxCols = header.getLastCellNum();
        }
        for (Integer rowNum : errorRows) {
            Row row = sheet.getRow(rowNum - 1);
            if (row != null && row.getLastCellNum() > maxCols) {
                maxCols = row.getLastCellNum();
            }
        }
        return maxCols;
    }

    /**
     * 创建表头样式
     *
     * @param workbook        工作簿
     * @param rgb             XSSF 填充背景色 RGB
     * @param fallbackIndexed 非 XSSF 工作簿回退色板颜色
     * @return {@link CellStyle} 表头单元格样式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private CellStyle createHeaderStyle(Workbook workbook, byte[] rgb, IndexedColors fallbackIndexed) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        applySolidFill(workbook, style, rgb, fallbackIndexed);
        applyThinBorder(style);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        return style;
    }

    /**
     * 创建通用错误清单正文单元格样式
     *
     * @param workbook 工作簿
     * @return {@link CellStyle} 正文样式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private CellStyle createBodyStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        applyThinBorder(style);
        style.setVerticalAlignment(VerticalAlignment.TOP);
        style.setWrapText(true);
        return style;
    }

    /**
     * 基于原样式生成错误行高亮样式
     *
     * @param workbook      工作簿
     * @param originalStyle 原单元格样式，可为 {@code null}
     * @return {@link CellStyle} 高亮单元格样式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private CellStyle createErrorCellStyle(Workbook workbook, CellStyle originalStyle) {
        CellStyle style = workbook.createCellStyle();
        if (originalStyle != null) {
            style.cloneStyleFrom(originalStyle);
        } else {
            applyThinBorder(style);
            style.setVerticalAlignment(VerticalAlignment.CENTER);
            style.setWrapText(true);
        }
        applySolidFill(workbook, style, ERROR_FILL_RGB, IndexedColors.ROSE);
        return style;
    }

    /**
     * 为单元格设置纯色背景
     *
     * @param workbook        工作簿
     * @param style           目标样式
     * @param rgb             XSSF RGB 字节
     * @param fallbackIndexed 非 XSSF 回退索引色
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void applySolidFill(Workbook workbook, CellStyle style, byte[] rgb, IndexedColors fallbackIndexed) {
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        if (workbook instanceof XSSFWorkbook xssf && style instanceof XSSFCellStyle xssfStyle) {
            XSSFColor color = new XSSFColor(rgb, xssf.getStylesSource().getIndexedColors());
            xssfStyle.setFillForegroundColor(color);
        } else {
            style.setFillForegroundColor(fallbackIndexed.getIndex());
        }
    }

    /**
     * 设置四边细边框
     *
     * @param style 目标样式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void applyThinBorder(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    /**
     * 读取指定语言环境下的国际化文案
     *
     * @param key    消息键
     * @param locale 语言环境
     * @param args   格式化参数
     * @return {@link String} 本地化文案
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private String message(String key, Locale locale, Object... args) {
        return messageSource.getMessage(key, args, key, locale);
    }

    /**
     * 去除 Excel 工作表名称中的非法字符，超长时截断
     *
     * @param name 原始名称
     * @return {@link String} 合法的工作表名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static String sanitizeSheetName(String name) {
        String cleaned = INVALID_SHEET_CHARS.matcher(StringUtils.defaultString(name)).replaceAll("_").trim();
        if (StringUtils.isBlank(cleaned)) {
            return "Errors";
        }
        return cleaned.length() > MAX_SHEET_NAME_LENGTH ? cleaned.substring(0, MAX_SHEET_NAME_LENGTH) : cleaned;
    }
}
