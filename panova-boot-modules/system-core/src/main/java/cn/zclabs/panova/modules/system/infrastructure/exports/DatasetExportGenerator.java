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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.CsvUtils;
import cn.zclabs.panova.common.util.MapPathUtils;
import cn.zclabs.panova.common.util.Utf8Utils;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeFieldDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeRangeDTO;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.infrastructure.template.TemplateRenderer;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.ss.formula.FormulaParser;
import org.apache.poi.ss.formula.FormulaRenderer;
import org.apache.poi.ss.formula.FormulaType;
import org.apache.poi.ss.formula.ptg.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFEvaluationWorkbook;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 按模板校验日期范围和导出列，按所选列顺序流式写入 XLSX 或 CSV，重排 XLSX 列时同步更新公式引用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Component
@RequiredArgsConstructor
public class DatasetExportGenerator {

    /**
     * 单次数据导出的行数上限
     */
    public static final int MAX_DATASET_ROWS = 1_000_000;

    /**
     * XLSX 模板中存放明细行的字段名
     */
    private static final String RECORDS_KEY = "records";

    private final TemplateRenderer templateRenderer;

    /**
     * 按请求顺序校验导出列，拒绝未知列和重复列，保留所有必选列和锁定列，且锁定列之间的顺序不变
     *
     * @param templateColumns  模板声明的列清单
     * @param requestedColumns 按导出顺序排列的列键
     * @return {@link List} 按请求顺序排好的模板列定义
     * @throws BizException 列配置缺失、列键未知或重复、缺少必选列或锁定列顺序有误时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static List<ExportDatasetColumnDTO> validateAndOrderColumns(List<ExportDatasetColumnDTO> templateColumns,
                                                                       List<String> requestedColumns) {
        if (ObjectUtils.isEmpty(templateColumns)) {
            throw BizException.i18n("file.template.source.invalid");
        }
        if (ObjectUtils.isEmpty(requestedColumns)) {
            throw BizException.i18n("export.data.columns.invalid");
        }

        // 1. 按列键建立索引，记录必选列和锁定列
        Map<String, ExportDatasetColumnDTO> byKey = new LinkedHashMap<>(templateColumns.size());
        List<String> expectedLockedKeys = new ArrayList<>();
        Set<String> requiredKeys = new HashSet<>();
        for (ExportDatasetColumnDTO column : templateColumns) {
            if (column == null || StringUtils.isBlank(column.key())) {
                throw BizException.i18n("file.template.source.invalid");
            }
            byKey.put(column.key(), column);
            if (column.locked()) {
                expectedLockedKeys.add(column.key());
                requiredKeys.add(column.key());
            } else if (!column.optional()) {
                requiredKeys.add(column.key());
            }
        }

        // 2. 按请求顺序查找各列，拒绝未知列和重复列
        Set<String> seen = new HashSet<>(requestedColumns.size());
        List<String> actualLockedKeys = new ArrayList<>(expectedLockedKeys.size());
        List<ExportDatasetColumnDTO> ordered = new ArrayList<>(requestedColumns.size());
        for (String key : requestedColumns) {
            if (StringUtils.isBlank(key) || !seen.add(key)) {
                throw BizException.i18n("export.data.columns.invalid");
            }
            ExportDatasetColumnDTO spec = byKey.get(key);
            if (spec == null) {
                throw BizException.i18n("export.data.columns.invalid");
            }
            if (spec.locked()) {
                actualLockedKeys.add(key);
            }
            ordered.add(spec);
        }

        // 3. 确认必选列没有遗漏，且锁定列的相对顺序未变
        if (!seen.containsAll(requiredKeys) || !actualLockedKeys.equals(expectedLockedKeys)) {
            throw BizException.i18n("export.data.columns.locked-invalid");
        }
        return List.copyOf(ordered);
    }

    /**
     * 校验日期跨度时计入首尾两天，再按发起人时区换算为查询区间 {@code [startAt, endAt)}
     *
     * @param exporter         业务导出器
     * @param defaultTimeField 模板的默认时间字段，可为空
     * @param maxSpanDays      模板允许的最长时间跨度（天），为空表示不限
     * @param timeRange        用户提交的本地日期范围，可为空
     * @param zone             用户时区
     * @return {@link HalfOpenTimeRange} 换算后的半开时间区间，未传日期范围且未设跨度上限时为空
     * @throws BizException 日期范围不符合要求、时间字段无效或跨度超限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static HalfOpenTimeRange validateAndBuildTimeRange(Exporter<?> exporter, String defaultTimeField,
                                                              Integer maxSpanDays, ExportTimeRangeDTO timeRange,
                                                              ZoneId zone) {
        // 1. 检查是否必须填写日期范围，以及起止日期是否有效
        boolean hasRange = timeRange != null && (timeRange.start() != null || timeRange.end() != null);
        if (!hasRange) {
            if (maxSpanDays != null) {
                throw BizException.i18n("export.data.time-range.required");
            }
            return null;
        }
        if (timeRange.start() == null || timeRange.end() == null || timeRange.start().isAfter(timeRange.end())) {
            throw BizException.i18n("export.data.time-range.invalid");
        }

        // 2. 检查导出器是否支持所选时间字段
        String field = StringUtils.defaultIfBlank(timeRange.field(), defaultTimeField);
        List<ExportTimeFieldDTO> allowedFields = exporter.timeFields();
        if (ObjectUtils.isNotEmpty(allowedFields)) {
            boolean supported = allowedFields.stream().anyMatch(item -> Objects.equals(item.key(), field));
            if (StringUtils.isBlank(field) || !supported) {
                throw BizException.i18n("export.data.time-field.invalid");
            }
        } else if (StringUtils.isBlank(field)) {
            throw BizException.i18n("export.data.time-field.invalid");
        }

        // 3. 检查日期跨度是否超限，按用户时区换算为半开时间区间
        long spanDays = ChronoUnit.DAYS.between(timeRange.start(), timeRange.end()) + 1L;
        if (maxSpanDays != null && spanDays > maxSpanDays) {
            throw BizException.i18n("export.data.span-exceeded", String.valueOf(maxSpanDays));
        }
        // 夏令时切换时一天可能不足或超过 24 小时，因此取结束日期的次日零点作为上界
        Instant startAt = timeRange.start().atStartOfDay(zone).toInstant();
        Instant endAt = timeRange.end().plusDays(1L).atStartOfDay(zone).toInstant();
        return new HalfOpenTimeRange(field, List.of(startAt, endAt));
    }

    /**
     * CSV 按所选列顺序直接写出，XLSX 先调整模板列和公式引用，再分批填入数据
     *
     * @param format          目标格式（XLSX 或 CSV）
     * @param xlsxTemplate    XLSX 模板字节（CSV 时可为空）
     * @param templateColumns 模板全部列定义
     * @param selectedColumns 已通过校验的选中列，按导出顺序排列
     * @param model           列表外的模型变量（brand / custom / label / meta）
     * @param batches         按批提供的业务记录模型迭代器
     * @param output          成品输出流，由调用方关闭
     * @throws IOException 流写出异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public void generate(FileFormat format, byte[] xlsxTemplate, List<ExportDatasetColumnDTO> templateColumns,
                         List<ExportDatasetColumnDTO> selectedColumns, Map<String, Object> model,
                         Iterator<List<Map<String, Object>>> batches, OutputStream output) throws IOException {
        if (format == FileFormat.CSV) {
            writeCsv(selectedColumns, batches, output);
            return;
        }
        if (format == FileFormat.XLSX) {
            byte[] rebuiltTemplate = rebuildXlsxColumns(xlsxTemplate, templateColumns, selectedColumns);
            templateRenderer.fillWorkbookInBatches(rebuiltTemplate, model, RECORDS_KEY, batches, output);
            return;
        }
        throw BizException.i18n("export.format.invalid");
    }

    /**
     * 根据所选列重建 XLSX 模板，删除或移动列时同步更新公式引用，避免出现 {@code #REF!}
     *
     * @param source          原始 XLSX 模板字节
     * @param templateColumns 模板全部列定义
     * @param selectedColumns 已通过校验的选中列，按导出顺序排列
     * @return {@code byte[]} 调整列顺序和公式引用后的 XLSX 模板字节
     * @throws BizException 模板原件损坏或公式引用无法映射时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public byte[] rebuildXlsxColumns(byte[] source, List<ExportDatasetColumnDTO> templateColumns,
                                     List<ExportDatasetColumnDTO> selectedColumns) {
        if (source == null || source.length == 0) {
            throw BizException.i18n("file.template.source.invalid");
        }
        ColumnMapping mapping = buildColumnMapping(templateColumns, selectedColumns);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(source));
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            XSSFEvaluationWorkbook evaluationWorkbook = XSSFEvaluationWorkbook.create(workbook);
            for (int sheetIndex = 0; sheetIndex < workbook.getNumberOfSheets(); sheetIndex++) {
                XSSFSheet sheet = workbook.getSheetAt(sheetIndex);
                rebuildSheetColumns(workbook, evaluationWorkbook, sheet, sheetIndex, mapping);
            }
            workbook.setForceFormulaRecalculation(true);
            workbook.write(output);
            return output.toByteArray();
        } catch (BizException ex) {
            throw ex;
        } catch (IOException ex) {
            throw BizException.i18n("file.template.source.invalid");
        }
    }

    /**
     * 重排工作表中的列，同步调整列宽、样式、合并区域和公式引用
     *
     * @param workbook           当前工作簿
     * @param evaluationWorkbook 公式解析器
     * @param sheet              目标工作表
     * @param sheetIndex         工作表索引
     * @param mapping            旧列下标到新列下标的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void rebuildSheetColumns(XSSFWorkbook workbook, XSSFEvaluationWorkbook evaluationWorkbook,
                                            XSSFSheet sheet, int sheetIndex, ColumnMapping mapping) {
        // 1. 保存原列属性，按新列位置重新计算合并区域
        Map<Integer, ColumnProps> oldColumnProps = snapshotColumnProps(sheet, mapping.managedOldCols());
        List<CellRangeAddress> rebuiltRegions = rebuildMergedRegions(sheet.getMergedRegions(), mapping);

        // 先删除原有合并区域，避免移动行内单元格时发生合并冲突
        for (int i = sheet.getNumMergedRegions() - 1; i >= 0; i--) {
            sheet.removeMergedRegion(i);
        }

        // 2. 逐行将保留的单元格移到新位置
        CreationHelper creationHelper = workbook.getCreationHelper();
        Drawing<?> drawing = sheet.getDrawingPatriarch();
        for (int rowIndex = sheet.getFirstRowNum(); rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            List<CellData> keptCells = extractKeptCells(
                evaluationWorkbook, sheet.getSheetName(), sheetIndex, row, mapping);

            for (int oldCol : mapping.managedOldCols()) {
                Cell cell = row.getCell(oldCol);
                if (cell != null) {
                    row.removeCell(cell);
                }
            }
            for (CellData data : keptCells) {
                Cell target = row.createCell(data.newCol());
                writeCellData(target, data, creationHelper, drawing);
            }
        }

        // 3. 重置原列的宽度和可见性，按新位置恢复保留列的属性和合并区域
        int defaultWidth = sheet.getDefaultColumnWidth() * 256;
        for (int oldCol : mapping.managedOldCols()) {
            sheet.setColumnWidth(oldCol, defaultWidth);
            sheet.setColumnHidden(oldCol, false);
        }
        mapping.oldToNew().forEach((oldCol, newCol) -> {
            ColumnProps props = oldColumnProps.get(oldCol);
            if (props != null) {
                sheet.setColumnWidth(newCol, props.width());
                sheet.setColumnHidden(newCol, props.hidden());
                if (props.style() != null) {
                    sheet.setDefaultColumnStyle(newCol, props.style());
                }
            }
        });
        rebuiltRegions.forEach(sheet::addMergedRegion);
    }

    /**
     * 读取当前行中需要保留的单元格，按新列位置更新公式引用
     *
     * @param evaluationWorkbook 公式上下文
     * @param sheetName          工作表名称
     * @param sheetIndex         工作表下标
     * @param row                当前行
     * @param mapping            列映射
     * @return {@link List} 需要写回新位置的单元格数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<CellData> extractKeptCells(XSSFEvaluationWorkbook evaluationWorkbook,
                                                   String sheetName, int sheetIndex, Row row, ColumnMapping mapping) {
        List<CellData> kept = new ArrayList<>();
        for (Cell cell : row) {
            int oldCol = cell.getColumnIndex();
            if (!mapping.managedOldCols().contains(oldCol)) {
                continue;
            }
            Integer newCol = mapping.oldToNew().get(oldCol);
            if (newCol == null) {
                continue;
            }
            kept.add(readCellData(evaluationWorkbook, sheetName, sheetIndex, row.getRowNum(), cell, newCol,
                mapping));
        }
        return kept;
    }

    /**
     * 复制单元格的值、格式或调整列引用后的公式
     *
     * @param evaluationWorkbook 公式上下文
     * @param sheetName          工作表名称
     * @param sheetIndex         工作表下标
     * @param rowNum             行号
     * @param cell               原单元格
     * @param newCol             目标列号
     * @param mapping            列映射
     * @return {@link CellData} 单元格内容快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static CellData readCellData(XSSFEvaluationWorkbook evaluationWorkbook,
                                         String sheetName, int sheetIndex, int rowNum, Cell cell,
                                         int newCol, ColumnMapping mapping) {
        CellType type = cell.getCellType();
        Object value = switch (type) {
            case STRING -> cell.getRichStringCellValue().getString();
            case NUMERIC -> DateUtil.isCellDateFormatted(cell) ? cell.getLocalDateTimeCellValue()
                : cell.getNumericCellValue();
            case BOOLEAN -> cell.getBooleanCellValue();
            case ERROR -> cell.getErrorCellValue();
            case FORMULA -> remapFormula(evaluationWorkbook, sheetName, sheetIndex, rowNum,
                cell.getCellFormula(), mapping);
            case BLANK, _NONE -> null;
        };
        boolean dateNumeric = type == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell);
        Comment comment = cell.getCellComment();
        String commentText = comment != null && comment.getString() != null ? comment.getString().getString() : null;
        String commentAuthor = comment != null ? comment.getAuthor() : null;
        return new CellData(newCol, type, dateNumeric, value, cell.getCellStyle(), cell.getHyperlink(),
            commentText, commentAuthor);
    }

    /**
     * 使用 POI {@link FormulaParser} 与 {@link FormulaRenderer} 解析并重映射公式中的列引用
     *
     * @param evaluationWorkbook 公式评估上下文
     * @param sheetName          当前工作表名称
     * @param sheetIndex         工作表下标
     * @param rowNum             当前行号
     * @param formula            原公式文本
     * @param mapping            列映射
     * @return {@link String} 列引用重映射后的公式文本
     * @throws BizException 公式引用的受管列被删除导致引用失效时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static String remapFormula(XSSFEvaluationWorkbook evaluationWorkbook, String sheetName, int sheetIndex,
                                       int rowNum, String formula, ColumnMapping mapping) {
        Ptg[] ptgs = FormulaParser.parse(formula, evaluationWorkbook, FormulaType.CELL, sheetIndex, rowNum);
        for (Ptg ptg : ptgs) {
            if (ptg instanceof RefPtgBase ref) {
                if (isExternalSheet(ref, sheetName)) {
                    continue;
                }
                int oldCol = ref.getColumn();
                if (!mapping.managedOldCols().contains(oldCol)) {
                    continue;
                }
                Integer newCol = mapping.oldToNew().get(oldCol);
                if (newCol == null) {
                    throw BizException.i18n("export.data.columns.locked-invalid");
                }
                ref.setColumn(newCol);
            } else if (ptg instanceof AreaPtgBase area) {
                if (isExternalSheet(area, sheetName)) {
                    continue;
                }
                int mappedFirst = mapAreaColumn(area.getFirstColumn(), mapping);
                int mappedLast = mapAreaColumn(area.getLastColumn(), mapping);
                area.setFirstColumn(Math.min(mappedFirst, mappedLast));
                area.setLastColumn(Math.max(mappedFirst, mappedLast));
            }
        }
        return FormulaRenderer.toFormulaString(evaluationWorkbook, ptgs);
    }

    /**
     * 更新公式引用区域起止位置的列下标
     *
     * @param oldCol  原列索引
     * @param mapping 列映射
     * @return {@code int} 映射后的列索引
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static int mapAreaColumn(int oldCol, ColumnMapping mapping) {
        if (!mapping.managedOldCols().contains(oldCol)) {
            return oldCol;
        }
        Integer mapped = mapping.oldToNew().get(oldCol);
        if (mapped == null) {
            throw BizException.i18n("export.data.columns.locked-invalid");
        }
        return mapped;
    }

    /**
     * 判断 3D 引用是否指向其他工作表，跨表引用不随本表列重排改动
     *
     * @param ptg       POI 公式标记
     * @param sheetName 当前工作表名
     * @return {@code boolean} 明确指向其他工作表时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean isExternalSheet(Ptg ptg, String sheetName) {
        if (ptg instanceof Ref3DPxg ref3d && StringUtils.isNotBlank(ref3d.getSheetName())) {
            return !ref3d.getSheetName().equalsIgnoreCase(sheetName);
        }
        if (ptg instanceof Area3DPxg area3d && StringUtils.isNotBlank(area3d.getSheetName())) {
            return !area3d.getSheetName().equalsIgnoreCase(sheetName);
        }
        return false;
    }

    /**
     * 将单元格内容和样式写入目标列
     *
     * @param target         目标单元格
     * @param data           单元格数据快照
     * @param creationHelper 创建超链接与批注的辅助器
     * @param drawing        当前表批注画布（无批注时为空）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void writeCellData(Cell target, CellData data, CreationHelper creationHelper, Drawing<?> drawing) {
        // 1. 复制原单元格样式、超链接与批注
        if (data.style() != null) {
            target.setCellStyle(data.style());
        }
        if (data.hyperlink() != null) {
            Hyperlink link = creationHelper.createHyperlink(data.hyperlink().getType());
            link.setAddress(data.hyperlink().getAddress());
            link.setLabel(data.hyperlink().getLabel());
            target.setHyperlink(link);
        }
        if (data.commentText() != null && drawing != null) {
            ClientAnchor anchor = creationHelper.createClientAnchor();
            anchor.setCol1(target.getColumnIndex());
            anchor.setCol2(target.getColumnIndex() + 2);
            anchor.setRow1(target.getRowIndex());
            anchor.setRow2(target.getRowIndex() + 2);
            Comment comment = drawing.createCellComment(anchor);
            comment.setString(creationHelper.createRichTextString(data.commentText()));
            comment.setAuthor(data.commentAuthor());
            target.setCellComment(comment);
        }
        // 2. 按原值类型回写单元格内容与公式
        switch (data.type()) {
            case STRING -> target.setCellValue((String) data.value());
            case NUMERIC -> {
                if (data.dateNumeric() && data.value() instanceof LocalDateTime ldt) {
                    target.setCellValue(ldt);
                } else if (data.value() instanceof Number num) {
                    target.setCellValue(num.doubleValue());
                }
            }
            case BOOLEAN -> {
                if (data.value() instanceof Boolean flag) {
                    target.setCellValue(flag);
                }
            }
            case ERROR -> {
                if (data.value() instanceof Byte errorCode) {
                    target.setCellErrorValue(errorCode);
                }
            }
            case FORMULA -> target.setCellFormula((String) data.value());
            case BLANK, _NONE -> target.setBlank();
        }
    }

    /**
     * 重建合并区域，跳过所有列都已删除或只剩一个单元格的区域
     *
     * @param existing 原合并区域列表
     * @param mapping  列映射
     * @return {@link List} 重建后的合并区域列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<CellRangeAddress> rebuildMergedRegions(List<CellRangeAddress> existing, ColumnMapping mapping) {
        if (ObjectUtils.isEmpty(existing)) {
            return List.of();
        }
        List<CellRangeAddress> result = new ArrayList<>(existing.size());
        for (CellRangeAddress region : existing) {
            // 1. 找出涉及模板列的合并区域，重新计算起止列
            int firstCol = region.getFirstColumn();
            int lastCol = region.getLastColumn();
            int mappedMin = Integer.MAX_VALUE;
            int mappedMax = Integer.MIN_VALUE;
            boolean touchesManaged = false;
            for (int col = firstCol; col <= lastCol; col++) {
                if (mapping.managedOldCols().contains(col)) {
                    touchesManaged = true;
                    Integer mapped = mapping.oldToNew().get(col);
                    if (mapped != null) {
                        mappedMin = Math.min(mappedMin, mapped);
                        mappedMax = Math.max(mappedMax, mapped);
                    }
                } else {
                    mappedMin = Math.min(mappedMin, col);
                    mappedMax = Math.max(mappedMax, col);
                }
            }
            // 2. 只保留仍跨越多个单元格的有效合并区域
            if (!touchesManaged) {
                result.add(region);
            } else if (mappedMin <= mappedMax && (region.getFirstRow() < region.getLastRow() || mappedMin < mappedMax)) {
                result.add(new CellRangeAddress(region.getFirstRow(), region.getLastRow(), mappedMin, mappedMax));
            }
        }
        return result;
    }

    /**
     * 在移动列之前保存列宽、隐藏状态和默认样式
     *
     * @param sheet          工作表
     * @param managedOldCols 模板列的原始下标集合
     * @return {@link Map} 按原列下标索引的列属性
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Map<Integer, ColumnProps> snapshotColumnProps(XSSFSheet sheet, Set<Integer> managedOldCols) {
        Map<Integer, ColumnProps> props = new HashMap<>(managedOldCols.size());
        for (int col : managedOldCols) {
            props.put(col, new ColumnProps(sheet.getColumnWidth(col), sheet.isColumnHidden(col),
                sheet.getColumnStyle(col)));
        }
        return props;
    }

    /**
     * 建立模板原列号与导出列号的对应关系
     *
     * @param templateColumns 模板中的全部列定义
     * @param selectedColumns 已通过校验的选中列，按导出顺序排列
     * @return {@link ColumnMapping} 模板列的原始下标及其与新下标的对应关系
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static ColumnMapping buildColumnMapping(List<ExportDatasetColumnDTO> templateColumns,
                                                    List<ExportDatasetColumnDTO> selectedColumns) {
        Map<String, Integer> oldColByKey = new LinkedHashMap<>(templateColumns.size());
        List<Integer> sortedSlots = new ArrayList<>(templateColumns.size());
        for (int index = 0; index < templateColumns.size(); index++) {
            ExportDatasetColumnDTO column = templateColumns.get(index);
            int colIndex = StringUtils.isNotBlank(column.letter())
                ? CellReference.convertColStringToIndex(column.letter().trim())
                : index;
            oldColByKey.put(column.key(), colIndex);
            sortedSlots.add(colIndex);
        }
        Collections.sort(sortedSlots);

        Map<Integer, Integer> oldToNew = new LinkedHashMap<>(selectedColumns.size());
        for (int newPos = 0; newPos < selectedColumns.size(); newPos++) {
            int oldCol = oldColByKey.get(selectedColumns.get(newPos).key());
            int targetCol = sortedSlots.get(newPos);
            oldToNew.put(oldCol, targetCol);
        }
        return new ColumnMapping(Set.copyOf(sortedSlots), Map.copyOf(oldToNew));
    }

    /**
     * 按所选列的顺序流式写出带 BOM 的 UTF-8 CSV 文件
     *
     * @param selectedColumns 已通过校验的选中列，按导出顺序排列
     * @param batches         分批记录模型迭代器
     * @param output          输出流，由调用方关闭
     * @throws IOException 写入异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void writeCsv(List<ExportDatasetColumnDTO> selectedColumns,
                                 Iterator<List<Map<String, Object>>> batches, OutputStream output) throws IOException {
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
        writer.write(Utf8Utils.BOM);
        List<String> headers = selectedColumns.stream()
            .map(column -> StringUtils.defaultIfBlank(column.header(), column.key()))
            .toList();
        writer.write(CsvUtils.joinRow(headers));
        writer.write(Chars.CRLF);

        while (batches.hasNext()) {
            for (Map<String, Object> recordModel : batches.next()) {
                List<Object> rowValues = selectedColumns.stream()
                    .map(column -> lookupPathValue(recordModel, column.key()))
                    .toList();
                writer.write(CsvUtils.joinRow(rowValues));
                writer.write(Chars.CRLF);
            }
            writer.flush();
        }
        writer.flush();
    }

    /**
     * 按字段名或点号分隔的路径读取列值
     *
     * @param recordModel 单条记录模型
     * @param key         字段路径，如 {@code order.billNo}
     * @return {@link Object} 提取的字段值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Object lookupPathValue(Map<String, Object> recordModel, String key) {
        Object direct = MapPathUtils.readPath(recordModel, key);
        if (direct != null || recordModel == null || StringUtils.isBlank(key) || key.contains(Chars.DOT)) {
            return direct;
        }
        // 顶层未读到值且字段名不含点号时，再到下一层 Map 中查找同名字段
        for (Object value : recordModel.values()) {
            if (value instanceof Map<?, ?> nested && nested.containsKey(key)) {
                return nested.get(key);
            }
        }
        return null;
    }

    /**
     * 换算后的半开时间查询区间
     *
     * @param field 时间字段名
     * @param range 换算后的半开区间 {@code [开始, 结束)}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public record HalfOpenTimeRange(String field, List<Instant> range) {
    }

    /**
     * 模板列的原始下标及重排后的位置
     *
     * @param managedOldCols 模板列的原始下标集合
     * @param oldToNew       保留列的新旧下标对应关系
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record ColumnMapping(Set<Integer> managedOldCols, Map<Integer, Integer> oldToNew) {
    }

    /**
     * 重排前的列宽、可见性和默认样式
     *
     * @param width  列宽（1/256 字符单位）
     * @param hidden 是否隐藏
     * @param style  列默认样式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record ColumnProps(int width, boolean hidden, CellStyle style) {
    }

    /**
     * 移动单元格前保存的内容和样式
     *
     * @param newCol        目标列号
     * @param type          单元格类型
     * @param dateNumeric   是否为日期格式数值
     * @param value         单元格原值或更新列引用后的公式
     * @param style         单元格样式
     * @param hyperlink     超链接，可为空
     * @param commentText   批注文本，可为空
     * @param commentAuthor 批注作者，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record CellData(int newCol, CellType type, boolean dateNumeric, Object value, CellStyle style,
                            Hyperlink hyperlink, String commentText, String commentAuthor) {
    }
}
