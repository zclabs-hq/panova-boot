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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.Utf8Utils;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysDatasetInspectVO;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.poi.ss.formula.FormulaParser;
import org.apache.poi.ss.formula.FormulaType;
import org.apache.poi.ss.formula.ptg.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFEvaluationWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 识别 XLSX 或 CSV 模板的表头和占位符列，确定 XLSX 中因公式需要锁定的列
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public final class DatasetTemplateInspector {

    /**
     * 匹配单元格中的占位符，支持 {records.order.billNo} 和 {order.billNo}
     */
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{([a-zA-Z_][a-zA-Z0-9_.]*)}");

    /**
     * POI 无法解析公式时，用此正则查找单元格引用
     */
    private static final Pattern CELL_REF_FALLBACK = Pattern.compile("(?<![A-Z0-9_])\\$?([A-Z]{1,3})\\$?[0-9]+");

    /**
     * 按坐标匹配前先去掉公式中的字符串，避免将引号内的文本当作单元格引用
     */
    private static final Pattern STRING_LITERAL = Pattern.compile("\"[^\"]*\"");

    /**
     * Excel 列表模板明细前缀
     */
    private static final String RECORDS_PREFIX = "records.";

    /**
     * 公式列没有字段名时使用的默认键前缀
     */
    private static final String FORMULA_KEY_PREFIX = "formula.";

    /**
     * 全局变量前缀，识别数据行时跳过品牌、自定义字段、标签和元信息中的占位符
     */
    private static final Set<String> GLOBAL_PREFIXES = Set.of("brand.", "custom.", "label.", "meta.");

    /**
     * 工具类禁止实例化
     */
    private DatasetTemplateInspector() {
    }

    /**
     * 识别上传的数据模板文件，返回表头行号、数据行号、列清单及未声明占位符
     *
     * @param fileName   原始文件名
     * @param content    文件内容字节
     * @param knownPaths 导出器声明且当前用户可见的合法字段路径集合
     * @return {@link SysDatasetInspectVO} 识别结果
     * @throws BizException 文件为空、格式不受支持或读取失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static SysDatasetInspectVO inspect(String fileName, byte[] content, Set<String> knownPaths) {
        if (StringUtils.isBlank(fileName) || content == null || content.length == 0) {
            throw BizException.i18n("file.template.source.invalid");
        }
        Set<String> declared = Objects.requireNonNullElse(knownPaths, Set.of());
        if (Strings.CI.endsWith(fileName, Chars.DOT + FileFormat.XLSX.extension())) {
            return inspectXlsx(content, declared);
        }
        if (Strings.CI.endsWith(fileName, Chars.DOT + FileFormat.CSV.extension())) {
            return inspectCsv(content, declared);
        }
        throw BizException.i18n("file.template.source.invalid");
    }

    /**
     * 从第一张工作表识别模板列，扫描整个工作簿的公式，锁定首表中的公式列及其引用列
     *
     * @param content    XLSX 字节内容
     * @param knownPaths 合法字段路径集合
     * @return {@link SysDatasetInspectVO} 识别结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static SysDatasetInspectVO inspectXlsx(byte[] content, Set<String> knownPaths) {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            if (workbook.getNumberOfSheets() == 0) {
                throw BizException.i18n("file.template.source.invalid");
            }
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            int lastRow = sheet.getLastRowNum();
            TreeMap<Integer, TreeMap<Integer, String>> textGrid = new TreeMap<>();
            Set<Integer> formulaOnRowCols = new HashSet<>();
            int dataRowIdx = -1;

            for (int r = 0; r <= lastRow; r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                TreeMap<Integer, String> rowTexts = new TreeMap<>();
                short lastCell = row.getLastCellNum();
                for (int c = 0; c < lastCell; c++) {
                    Cell cell = row.getCell(c);
                    if (cell == null || cell.getCellType() == CellType.BLANK) {
                        continue;
                    }
                    if (cell.getCellType() == CellType.FORMULA) {
                        rowTexts.put(c, Chars.EMPTY);
                        continue;
                    }
                    String text = StringUtils.trimToNull(formatter.formatCellValue(cell));
                    if (text != null) {
                        rowTexts.put(c, text);
                    }
                }
                dataRowIdx = recordRow(textGrid, r, rowTexts, dataRowIdx);
            }

            if (dataRowIdx < 0) {
                return invalidInspectResult();
            }

            Row dataSheetRow = sheet.getRow(dataRowIdx);
            if (dataSheetRow != null) {
                for (int c = 0; c < dataSheetRow.getLastCellNum(); c++) {
                    Cell cell = dataSheetRow.getCell(c);
                    if (cell != null && cell.getCellType() == CellType.FORMULA) {
                        formulaOnRowCols.add(c);
                    }
                }
            }

            Set<Integer> lockedCols = scanLockedColumns(workbook);
            return buildInspectResult(textGrid, formulaOnRowCols, dataRowIdx, lockedCols, knownPaths);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw BizException.i18n("file.template.source.invalid");
        }
    }

    /**
     * CSV 模板不解析公式，因此无需锁定列
     *
     * @param content    CSV 字节内容
     * @param knownPaths 合法字段路径集合
     * @return {@link SysDatasetInspectVO} 识别结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static SysDatasetInspectVO inspectCsv(byte[] content, Set<String> knownPaths) {
        String text = Utf8Utils.stripBom(new String(content, StandardCharsets.UTF_8));
        List<List<String>> rows = parseCsvRows(text);
        TreeMap<Integer, TreeMap<Integer, String>> textGrid = new TreeMap<>();
        int dataRowIdx = -1;

        for (int r = 0; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            TreeMap<Integer, String> rowTexts = new TreeMap<>();
            for (int c = 0; c < row.size(); c++) {
                String cell = StringUtils.trimToNull(row.get(c));
                if (cell != null) {
                    rowTexts.put(c, cell);
                }
            }
            dataRowIdx = recordRow(textGrid, r, rowTexts, dataRowIdx);
        }

        if (dataRowIdx < 0) {
            return invalidInspectResult();
        }
        return buildInspectResult(textGrid, Set.of(), dataRowIdx, Set.of(), knownPaths);
    }

    /**
     * 根据数据行、表头和锁定列生成模板检查结果
     *
     * @param textGrid         非空单元格文本索引
     * @param formulaOnRowCols 数据行中含公式的列下标
     * @param dataRowIdx       数据行下标，从 0 开始
     * @param lockedCols       公式列及其引用列的下标集合，从 0 开始
     * @param knownPaths       导出器声明字段集合
     * @return {@link SysDatasetInspectVO} 识别结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static SysDatasetInspectVO buildInspectResult(TreeMap<Integer, TreeMap<Integer, String>> textGrid,
                                                          Set<Integer> formulaOnRowCols,
                                                          int dataRowIdx,
                                                          Set<Integer> lockedCols,
                                                          Set<String> knownPaths) {
        // 1. 从数据行向上查找最近的表头，汇总含数据占位符或公式的列下标
        int headerRowIdx = lookupHeaderRowIndex(textGrid, dataRowIdx);
        TreeMap<Integer, String> headerCells = headerRowIdx >= 0 ? textGrid.getOrDefault(headerRowIdx, new TreeMap<>())
            : new TreeMap<>();
        TreeMap<Integer, String> dataCells = textGrid.getOrDefault(dataRowIdx, new TreeMap<>());

        Set<Integer> columnIndices = new LinkedHashSet<>(dataCells.keySet());
        columnIndices.addAll(formulaOnRowCols);
        List<Integer> orderedIndices = columnIndices.stream().sorted().toList();

        // 2. 按列读取字段名和表头，检查占位符是否有效并标记锁定列
        List<ExportDatasetColumnDTO> columns = new ArrayList<>();
        Set<String> unknown = new LinkedHashSet<>();

        for (int colIdx : orderedIndices) {
            String dataText = dataCells.get(colIdx);
            List<String> placeholders = extractRecordPlaceholders(dataText);
            boolean formulaColumn = formulaOnRowCols.contains(colIdx);
            if (placeholders.isEmpty() && !formulaColumn) {
                continue;
            }
            String letter = CellReference.convertNumToColString(colIdx);
            String key;
            if (!placeholders.isEmpty()) {
                key = placeholders.getFirst();
                for (String placeholder : placeholders) {
                    if (!knownPaths.contains(placeholder)) {
                        unknown.add(placeholder);
                    }
                }
            } else {
                key = FORMULA_KEY_PREFIX + letter;
            }
            String header = StringUtils.defaultIfBlank(headerCells.get(colIdx), key);
            boolean locked = formulaColumn || lockedCols.contains(colIdx);
            columns.add(ExportDatasetColumnDTO.builder()
                .key(key)
                .header(header)
                .letter(letter)
                .optional(!locked)
                .defaultSelected(true)
                .locked(locked)
                .build());
        }

        boolean valid = headerRowIdx >= 0 && !columns.isEmpty() && unknown.isEmpty();
        return SysDatasetInspectVO.builder()
            .valid(valid)
            .headerRow(headerRowIdx >= 0 ? headerRowIdx + 1 : null)
            .dataRow(dataRowIdx + 1)
            .columns(List.copyOf(columns))
            .unknownPlaceholders(List.copyOf(unknown))
            .build();
    }

    /**
     * 从数据行向上查找最近的表头行
     *
     * @param textGrid   单元格文本网格
     * @param dataRowIdx 数据行下标，从 0 开始
     * @return {@code int} 表头行下标，找不到时返回 -1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static int lookupHeaderRowIndex(TreeMap<Integer, TreeMap<Integer, String>> textGrid, int dataRowIdx) {
        for (int r = dataRowIdx - 1; r >= 0; r--) {
            TreeMap<Integer, String> candidate = textGrid.get(r);
            if (ObjectUtils.isEmpty(candidate)) {
                continue;
            }
            boolean hasLiteralHeader = candidate.values().stream()
                .anyMatch(value -> StringUtils.isNotBlank(value) && !PLACEHOLDER_PATTERN.matcher(value).find());
            if (hasLiteralHeader) {
                return r;
            }
        }
        return -1;
    }

    /**
     * 扫描工作簿中全部公式，收集首张工作表上应锁定的列（含公式所在列和被引用的列）
     *
     * @param workbook 工作簿
     * @return {@link Set} 列下标集合，从 0 开始
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Set<Integer> scanLockedColumns(Workbook workbook) {
        Set<Integer> locked = new HashSet<>();
        String firstSheetName = workbook.getSheetName(0);
        XSSFEvaluationWorkbook evalWorkbook = workbook instanceof XSSFWorkbook xssf
            ? XSSFEvaluationWorkbook.create(xssf) : null;

        for (int sheetIdx = 0; sheetIdx < workbook.getNumberOfSheets(); sheetIdx++) {
            Sheet sheet = workbook.getSheetAt(sheetIdx);
            String currentSheetName = workbook.getSheetName(sheetIdx);
            for (Row row : sheet) {
                for (Cell cell : row) {
                    if (cell.getCellType() != CellType.FORMULA) {
                        continue;
                    }
                    if (sheetIdx == 0) {
                        locked.add(cell.getColumnIndex());
                    }
                    collectReferencedColumns(cell.getCellFormula(), sheetIdx, currentSheetName, firstSheetName,
                        evalWorkbook, locked);
                }
            }
        }
        return locked;
    }

    /**
     * 解析单个公式引用的目标列并加入锁定集合
     *
     * @param formula          公式正文
     * @param sheetIdx         公式所在工作表下标
     * @param currentSheetName 公式所在工作表名称
     * @param firstSheetName   首张数据表名称
     * @param evalWorkbook     XSSF 公式解析上下文
     * @param locked           已锁定列下标集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void collectReferencedColumns(String formula, int sheetIdx, String currentSheetName,
                                                 String firstSheetName, XSSFEvaluationWorkbook evalWorkbook,
                                                 Set<Integer> locked) {
        if (StringUtils.isBlank(formula)) {
            return;
        }
        if (evalWorkbook != null) {
            try {
                Ptg[] ptgs = FormulaParser.parse(formula, evalWorkbook, FormulaType.CELL, sheetIdx);
                for (Ptg ptg : ptgs) {
                    if (ptg instanceof Ref3DPxg ref) {
                        String targetSheet = StringUtils.defaultIfBlank(ref.getSheetName(), currentSheetName);
                        if (firstSheetName.equals(targetSheet) && ref.getColumn() >= 0) {
                            locked.add(ref.getColumn());
                        }
                    } else if (ptg instanceof Area3DPxg area) {
                        String targetSheet = StringUtils.defaultIfBlank(area.getSheetName(), currentSheetName);
                        if (firstSheetName.equals(targetSheet)) {
                            addAreaColumns(area, locked);
                        }
                    } else if (sheetIdx == 0 && ptg instanceof RefPtgBase ref && ref.getColumn() >= 0) {
                        locked.add(ref.getColumn());
                    } else if (sheetIdx == 0 && ptg instanceof AreaPtgBase area) {
                        addAreaColumns(area, locked);
                    }
                }
                return;
            } catch (RuntimeException ignored) {
                // POI 无法解析公式时，改用正则提取单元格坐标
            }
        }
        if (sheetIdx != 0) {
            return;
        }
        String stripped = STRING_LITERAL.matcher(formula).replaceAll(Chars.EMPTY);
        Matcher matcher = CELL_REF_FALLBACK.matcher(stripped);
        while (matcher.find()) {
            int col = CellReference.convertColStringToIndex(matcher.group(1));
            if (col >= 0) {
                locked.add(col);
            }
        }
    }

    /**
     * 将公式区域涵盖的所有列下标写入锁定集合
     *
     * @param area   区域公式 token
     * @param locked 已锁定列下标集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void addAreaColumns(AreaPtgBase area, Set<Integer> locked) {
        int first = area.getFirstColumn();
        int last = area.getLastColumn();
        if (first < 0 || last < first) {
            return;
        }
        for (int col = first; col <= last; col++) {
            locked.add(col);
        }
    }

    /**
     * 提取业务字段占位符，去掉 records. 前缀并跳过全局变量
     *
     * @param text 单元格文本
     * @return {@link List} 规范化后的字段路径列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<String> extractRecordPlaceholders(String text) {
        if (StringUtils.isBlank(text)) {
            return List.of();
        }
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(text);
        List<String> keys = new ArrayList<>();
        while (matcher.find()) {
            String raw = matcher.group(1);
            String normalized = raw.startsWith(RECORDS_PREFIX) ? raw.substring(RECORDS_PREFIX.length()) : raw;
            if (isRecordTemplateVariable(normalized)) {
                keys.add(normalized);
            }
        }
        return keys;
    }

    /**
     * 未找到数据行时，返回模板校验失败的结果
     *
     * @return {@link SysDatasetInspectVO} 无效校验结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static SysDatasetInspectVO invalidInspectResult() {
        return SysDatasetInspectVO.builder()
            .valid(false)
            .columns(List.of())
            .unknownPlaceholders(List.of())
            .build();
    }

    /**
     * 记录非空单元格的文本，检查当前行是否包含记录占位符
     *
     * @param textGrid       非空单元格文本索引
     * @param rowIdx         当前行下标，从 0 开始
     * @param rowTexts       当前行非空单元格文本映射
     * @param currentDataRow 当前已识别的数据行下标
     * @return {@code int} 包含记录占位符时返回当前行下标，否则保留原值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static int recordRow(TreeMap<Integer, TreeMap<Integer, String>> textGrid, int rowIdx,
                                 TreeMap<Integer, String> rowTexts, int currentDataRow) {
        if (rowTexts.isEmpty()) {
            return currentDataRow;
        }
        textGrid.put(rowIdx, rowTexts);
        boolean hasRecordPlaceholder = rowTexts.values().stream()
            .anyMatch(text -> !extractRecordPlaceholders(text).isEmpty());
        return hasRecordPlaceholder ? rowIdx : currentDataRow;
    }

    /**
     * 判断占位符是否属于当前业务记录字段（排除品牌、自定义、标签与元信息全局变量）
     *
     * @param path 规范化后的占位符路径
     * @return {@code boolean} 属于记录字段时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean isRecordTemplateVariable(String path) {
        return GLOBAL_PREFIXES.stream().noneMatch(path::startsWith);
    }

    /**
     * 按 RFC 4180 解析 CSV，支持用双引号包裹字段和转义双引号
     *
     * @param text CSV 全文
     * @return {@link List} 二维单元格文本列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<List<String>> parseCsvRows(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        int len = text.length();

        for (int i = 0; i < len; i++) {
            char ch = text.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(ch);
                }
            } else if (ch == '"') {
                inQuotes = true;
            } else if (ch == ',') {
                currentRow.add(field.toString());
                field.setLength(0);
            } else if (ch == '\r' || ch == '\n') {
                if (ch == '\r' && i + 1 < len && text.charAt(i + 1) == '\n') {
                    i++;
                }
                currentRow.add(field.toString());
                field.setLength(0);
                rows.add(currentRow);
                currentRow = new ArrayList<>();
            } else {
                field.append(ch);
            }
        }
        if (!field.isEmpty() || !currentRow.isEmpty()) {
            currentRow.add(field.toString());
            rows.add(currentRow);
        }
        return rows;
    }
}
