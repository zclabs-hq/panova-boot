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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.common.util.Utf8Utils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportErrorDTO;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportContext;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportSourceFile;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportWorkbookBatch;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportWorkbookReader;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.annotation.ExcelProperty;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.event.AnalysisEventListener;
import org.apache.fesod.sheet.exception.ExcelDataConvertException;
import org.apache.fesod.sheet.read.builder.ExcelReaderBuilder;
import org.apache.fesod.sheet.read.listener.ReadListener;
import org.apache.fesod.sheet.support.ExcelTypeEnum;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * 读取 XLSX 或 CSV，校验表头和整批数据行数，并记录出错的行列位置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@Component
public class ImportWorkbook implements ImportWorkbookReader {

    /**
     * 模板可配置的最大表头行数
     */
    public static final int MAX_HEAD_ROW_NUMBER = 20;

    /**
     * 不限制数据行数时传给读取器的值
     */
    private static final int UNLIMITED_ROWS = -1;

    /**
     * CSV 文件无法按 UTF-8 解码时使用的 GB18030 字符集
     */
    private static final Charset GB18030 = Charset.forName("GB18030");

    /**
     * Bean 校验器
     */
    private final Validator validator;

    /**
     * 任务仓储（用于写入总行数，单元测试可为空）
     */
    private final SysTaskRepository sysTaskRepository;

    /**
     * 国际化消息源
     */
    private final MessageSource messageSource;

    /**
     * Spring 注入构造器
     *
     * @param validator         Bean 校验器
     * @param sysTaskRepository 任务仓储
     * @param messageSource     国际化消息源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Autowired
    public ImportWorkbook(Validator validator, SysTaskRepository sysTaskRepository, MessageSource messageSource) {
        this.validator = validator;
        this.sysTaskRepository = sysTaskRepository;
        this.messageSource = Objects.requireNonNullElseGet(messageSource, I18nUtils::fallbackMessageSource);
    }

    /**
     * 供单元测试直接创建读取器，无需启动 Spring
     *
     * @param validator Bean 校验器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    ImportWorkbook(Validator validator) {
        this(validator, null, I18nUtils.fallbackMessageSource());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public <R> ImportWorkbookBatch<R> read(
        ImportContext ctx,
        Class<R> rowType,
        TaskProgress progress,
        BiConsumer<R, Consumer<String>> rowValidator
    ) {
        Locale effectiveLocale = LocaleUtils.normalize(ctx == null ? null : ctx.locale());
        if (ctx == null || ObjectUtils.isEmpty(ctx.files())) {
            String reason = message(messageSource, effectiveLocale, "import.file.empty");
            return new ImportWorkbookBatch<>(List.of(), List.of(ImportErrorDTO.builder().reason(reason).build()));
        }
        int headerRow = ctx.headerRow();
        if (headerRow < 1 || headerRow > MAX_HEAD_ROW_NUMBER) {
            String reason = message(
                messageSource,
                effectiveLocale,
                "import.header-row.invalid",
                String.valueOf(MAX_HEAD_ROW_NUMBER)
            );
            return new ImportWorkbookBatch<>(List.of(), List.of(ImportErrorDTO.builder().reason(reason).build()));
        }

        Integer maxRowsCap = ctx.maxRows() != null && ctx.maxRows() > 0 ? ctx.maxRows() : null;
        BatchReadResult<R> batch = I18nUtils.callWithLocale(effectiveLocale,
            () -> readAllFiles(ctx, rowType, headerRow, maxRowsCap, effectiveLocale, progress, rowValidator));

        if (sysTaskRepository != null && ctx.taskId() != null && batch.totalDataRows() > 0) {
            sysTaskRepository.recordTotal(ctx.taskId(), batch.totalDataRows());
        }
        return new ImportWorkbookBatch<>(batch.rows(), batch.errors());
    }

    /**
     * 依次读取并校验本批上传的文件，所有文件共用一个行数上限
     *
     * @param ctx             导入上下文
     * @param rowType         行映射 DTO 类型
     * @param headerRow       表头行号（从 1 开始）
     * @param maxRowsCap      总行数上限，无上限时为空
     * @param effectiveLocale 目标语言环境
     * @param progress        任务进度回调，允许为空
     * @param rowValidator    业务行校验器
     * @param <R>             行数据类型
     * @return {@link BatchReadResult} 汇总后的有效行、错误明细及总行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private <R> BatchReadResult<R> readAllFiles(
        ImportContext ctx,
        Class<R> rowType,
        int headerRow,
        Integer maxRowsCap,
        Locale effectiveLocale,
        TaskProgress progress,
        BiConsumer<R, Consumer<String>> rowValidator
    ) {
        List<R> allRows = new ArrayList<>();
        List<ImportErrorDTO> allErrors = new ArrayList<>();
        int totalDataRows = 0;

        for (ImportSourceFile sourceFile : ctx.files()) {
            // 1. 从总行数上限中扣除已读行数，按剩余可读行数读取当前文件
            int remainingBudget = maxRowsCap == null ? UNLIMITED_ROWS : Math.max(0, maxRowsCap - totalDataRows);
            FileReadOutcome<R> outcome = readSingleFile(
                sourceFile,
                rowType,
                headerRow,
                remainingBudget,
                maxRowsCap,
                effectiveLocale,
                rowValidator
            );
            // 2. 汇总数据行和错误明细，更新心跳，整批行数超限时停止读取
            totalDataRows += outcome.rowCount();
            allRows.addAll(outcome.rows());
            allErrors.addAll(outcome.errors());
            if (progress != null) {
                progress.heartbeat();
            }
            if (outcome.capExceeded()) {
                break;
            }
        }
        return new BatchReadResult<>(allRows, allErrors, totalDataRows);
    }

    /**
     * 读取并校验单个上传文件，统一处理 XLSX 与 CSV
     *
     * @param sourceFile      导入源文件描述
     * @param rowType         行映射类型
     * @param headerRow       表头行号，从 1 开始
     * @param remainingBudget 剩余允许读取的数据行数（负数表示不限）
     * @param maxRowsCap      整批数据行数上限，超限时用于提示用户，未设上限时为空
     * @param locale          目标语言环境
     * @param rowValidator    单行业务校验回调
     * @param <R>             行数据类型
     * @return {@link FileReadOutcome} 单文件读取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private <R> FileReadOutcome<R> readSingleFile(
        ImportSourceFile sourceFile,
        Class<R> rowType,
        int headerRow,
        int remainingBudget,
        Integer maxRowsCap,
        Locale locale,
        BiConsumer<R, Consumer<String>> rowValidator
    ) {
        String fileName = sourceFile.originalName();
        ExcelTypeEnum excelType = detectExcelType(sourceFile.extension());
        if (excelType == null) {
            String reason = message(messageSource, locale, "import.file.format-invalid", fileName, "XLSX, CSV");
            return FileReadOutcome.failure(fileName, reason, false);
        }

        // 1. 按整批剩余可读行数解析当前工作表
        byte[] content;
        try (InputStream stream = sourceFile.openStream()) {
            content = stream.readAllBytes();
        } catch (IOException ex) {
            String reason = message(messageSource, locale, "import.input.invalid");
            return FileReadOutcome.failure(fileName, reason, false);
        }

        boolean failOnOverflow = maxRowsCap != null;
        try {
            Sheet<R> sheet = readTypedSheet(content, excelType, rowType, headerRow, remainingBudget, failOnOverflow, locale);
            List<ImportErrorDTO> errors = new ArrayList<>();
            List<R> parsed = new ArrayList<>(sheet.rows().size());

            // 2. 逐行汇总类型转换、Bean 校验和业务校验错误
            for (Row<R> row : sheet.rows()) {
                if (row.error() != null) {
                    errors.add(ImportErrorDTO.builder().row(row.number()).file(fileName).reason(row.error()).build());
                    continue;
                }
                R value = row.value();
                if (value == null) {
                    continue;
                }
                List<ConstraintViolation<R>> violations = validator == null
                    ? List.of()
                    : validator.validate(value).stream()
                    .sorted(Comparator.comparing(item -> item.getPropertyPath().toString()))
                    .toList();
                if (!violations.isEmpty()) {
                    for (ConstraintViolation<R> violation : violations) {
                        errors.add(ImportErrorDTO.builder()
                            .row(row.number())
                            .file(fileName)
                            .reason(violationMessage(rowType, violation, locale))
                            .build());
                    }
                    continue;
                }
                if (rowValidator != null) {
                    rowValidator.accept(value, reason -> {
                        if (StringUtils.isNotBlank(reason)) {
                            errors.add(ImportErrorDTO.builder().row(row.number()).file(fileName).reason(reason).build());
                        }
                    });
                }
                parsed.add(value);
            }
            return new FileReadOutcome<>(parsed, errors, sheet.rows().size(), false);
        } catch (BizException ex) {
            boolean capExceeded = "import.rows.exceeded".equals(ex.getMessageKey());
            Object[] args = capExceeded && maxRowsCap != null ? new Object[]{maxRowsCap} : ex.getMessageArgs();
            String reason = message(messageSource, locale, ex.getMessageKey(), args);
            return FileReadOutcome.failure(fileName, reason, capExceeded);
        } catch (RuntimeException ex) {
            String reason = message(messageSource, locale, "import.input.invalid");
            return FileReadOutcome.failure(fileName, reason, false);
        }
    }

    /**
     * 导入行类型声明的列名，按字段顺序
     *
     * @param rowType 导入行类型
     * @return {@link List} 列名，取 {@code @ExcelProperty} 的最后一级
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    public static List<String> columns(Class<?> rowType) {
        return Arrays.stream(rowType.getDeclaredFields())
            .map(ImportWorkbook::columnName)
            .filter(Objects::nonNull)
            .toList();
    }

    /**
     * 导入行类型中必填的列名：带非空校验注解的字段
     *
     * @param rowType 导入行类型
     * @return {@link List} 必填列名，按字段顺序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    public static List<String> requiredColumns(Class<?> rowType) {
        return Arrays.stream(rowType.getDeclaredFields())
            .filter(field -> field.isAnnotationPresent(NotNull.class) || field.isAnnotationPresent(NotBlank.class)
                || field.isAnnotationPresent(NotEmpty.class))
            .map(ImportWorkbook::columnName)
            .filter(Objects::nonNull)
            .toList();
    }

    /**
     * 导入行类型的字段对应的列名，校验失败时用于提示是哪一列
     *
     * @param rowType   导入行类型
     * @param fieldName 字段名
     * @return {@link String} 列名，字段不存在或没有声明列名时返回字段名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    public static String columnOf(Class<?> rowType, String fieldName) {
        return Arrays.stream(rowType.getDeclaredFields())
            .filter(field -> field.getName().equals(fieldName))
            .map(ImportWorkbook::columnName)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(fieldName);
    }

    /**
     * 表头必须包含所有必填列，每个列名都要与导入行类型声明的列名匹配
     *
     * @param headers 表头列名
     * @param rowType 导入行类型
     * @throws BizException 缺少必填列或包含未知列时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    public static void assertHeaders(List<String> headers, Class<?> rowType) {
        assertHeaders(headers, rowType, I18nUtils.fallbackMessageSource(), LocaleContextHolder.getLocale());
    }

    /**
     * 按指定语言环境校对表头列名
     *
     * @param headers       表头列名
     * @param rowType       导入行类型
     * @param messageSource 国际化消息源
     * @param locale        语言环境
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    static void assertHeaders(List<String> headers, Class<?> rowType, MessageSource messageSource, Locale locale) {
        Locale effective = LocaleUtils.normalize(locale);
        Set<String> declared = Set.copyOf(columns(rowType));
        headers.stream().filter(header -> !declared.contains(header)).findFirst().ifPresent(header -> {
            throw BizException.i18n("import.header.unknown", header);
        });
        List<String> missing = requiredColumns(rowType).stream().filter(column -> !headers.contains(column)).toList();
        if (!missing.isEmpty()) {
            String separator = message(messageSource, effective, "import.list.separator");
            throw BizException.i18n("import.header.missing", String.join(separator, missing));
        }
    }

    /**
     * 使用当前消息源校验表头并将数据行转换为指定类型
     *
     * @param content        文件字节内容
     * @param excelType      工作簿类型（XLSX 或 CSV）
     * @param rowType        行映射 DTO 类型
     * @param headRowNumber  表头行号，从 1 开始
     * @param maxRows        允许读取的最大行数（负数表示不限）
     * @param failOnOverflow 是否在超出 {@code maxRows} 时抛出上限异常
     * @param locale         语言环境
     * @param <R>            行数据类型
     * @return {@link Sheet} 表头与行数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private <R> Sheet<R> readTypedSheet(
        byte[] content,
        ExcelTypeEnum excelType,
        Class<R> rowType,
        int headRowNumber,
        int maxRows,
        boolean failOnOverflow,
        Locale locale
    ) {
        return readTypedSheet(content, excelType, rowType, headRowNumber, maxRows, failOnOverflow, messageSource, locale);
    }

    /**
     * 先读取原始行并校验表头，再按行号匹配类型转换结果和错误信息
     *
     * @param content        文件字节内容
     * @param excelType      工作簿类型（XLSX 或 CSV）
     * @param rowType        行映射 DTO 类型
     * @param headRowNumber  表头行号，从 1 开始
     * @param maxRows        允许读取的最大行数（负数表示不限）
     * @param failOnOverflow 是否在超出 {@code maxRows} 时抛出上限异常
     * @param source         国际化消息源
     * @param locale         语言环境
     * @param <R>            行数据类型
     * @return {@link Sheet} 表头与行数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static <R> Sheet<R> readTypedSheet(
        byte[] content,
        ExcelTypeEnum excelType,
        Class<R> rowType,
        int headRowNumber,
        int maxRows,
        boolean failOnOverflow,
        MessageSource source,
        Locale locale
    ) {
        // 1. 按原始文本读取表头和非空数据行，检查表头是否包含必填列
        RawSheet raw = readRaw(content, excelType, headRowNumber, maxRows, failOnOverflow);
        assertHeaders(raw.headers(), rowType, source, locale);
        if (raw.rows().isEmpty()) {
            throw BizException.i18n("import.input.empty");
        }

        // 2. 按目标行类型重新读取，记录单元格类型转换失败的原因
        Map<Integer, R> values = new HashMap<>();
        Map<Integer, String> errors = new HashMap<>();
        buildReader(content, excelType, rowType, new ReadListener<R>() {
            @Override
            public void invoke(R row, AnalysisContext context) {
                values.put(context.readRowHolder().getRowIndex(), row);
            }

            @Override
            public void onException(Exception exception, AnalysisContext context) throws Exception {
                if (!(exception instanceof ExcelDataConvertException convert)) {
                    throw exception;
                }
                String column = raw.headerAt(convert.getColumnIndex());
                errors.putIfAbsent(
                    convert.getRowIndex(),
                    message(source, locale, "import.cell.invalid", Objects.requireNonNullElse(column, Chars.EMPTY))
                );
            }

            @Override
            public void doAfterAllAnalysed(AnalysisContext context) {
                // 读取结束时无需汇总操作
            }
        }).headRowNumber(headRowNumber).sheet(0).doRead();

        List<Row<R>> rows = raw.rows().entrySet().stream()
            .map(entry -> new Row<>(
                entry.getKey() + 1,
                values.get(entry.getKey()),
                raw.cellsOf(entry.getValue()),
                errors.get(entry.getKey())
            ))
            .toList();
        return new Sheet<>(raw.headers(), rows);
    }

    /**
     * 读取表头和原始文本，行数上限为 0 且允许截断时只读取表头
     *
     * @param content        工作簿字节内容
     * @param excelType      工作簿类型（XLSX 或 CSV）
     * @param headRowNumber  表头行号，从 1 开始
     * @param maxRows        数据行上限（负数表示不限）
     * @param failOnOverflow 超出上限时是否抛出异常
     * @return {@link RawSheet} 表头和原始文字
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    private static RawSheet readRaw(
        byte[] content,
        ExcelTypeEnum excelType,
        int headRowNumber,
        int maxRows,
        boolean failOnOverflow
    ) {
        if (headRowNumber < 1 || headRowNumber > MAX_HEAD_ROW_NUMBER) {
            throw BizException.i18n("import.header-row.invalid", String.valueOf(MAX_HEAD_ROW_NUMBER));
        }

        // 1. 按指定的表头行号读取列名，数据行数超限时停止解析
        Map<Integer, String> headers = new TreeMap<>();
        Map<Integer, Map<Integer, String>> rows = new LinkedHashMap<>();
        boolean[] overflow = {false};
        buildReader(content, excelType, null, new AnalysisEventListener<Map<Integer, String>>() {
            @Override
            public void invokeHeadMap(Map<Integer, String> head, AnalysisContext context) {
                if (context.readRowHolder().getRowIndex() == headRowNumber - 1) {
                    headers.clear();
                    head.forEach((index, name) -> {
                        if (StringUtils.isNotBlank(name)) {
                            headers.put(index, name.strip());
                        }
                    });
                }
            }

            @Override
            public void invoke(Map<Integer, String> cells, AnalysisContext context) {
                if (cells.values().stream().allMatch(StringUtils::isBlank)) {
                    return;
                }
                if (maxRows >= 0 && rows.size() >= maxRows) {
                    overflow[0] = true;
                    return;
                }
                rows.put(context.readRowHolder().getRowIndex(), cells);
            }

            @Override
            public boolean hasNext(AnalysisContext context) {
                return !overflow[0];
            }

            @Override
            public void doAfterAllAnalysed(AnalysisContext context) {
                // 读取结束时无需汇总操作
            }
        }).headRowNumber(headRowNumber).sheet(0).doRead();

        // 2. 检查表头是否为空，行数超限且 failOnOverflow 为 true 时抛出异常
        if (headers.isEmpty()) {
            throw BizException.i18n("import.header.empty", String.valueOf(headRowNumber));
        }
        if (overflow[0] && failOnOverflow) {
            throw BizException.i18n("import.rows.exceeded", maxRows);
        }
        return new RawSheet(headers, rows);
    }

    /**
     * 创建 FesodSheet 读取器，CSV 优先按 UTF-8 读取并跳过 BOM，未带 BOM 且编码不符时使用 GB18030
     *
     * @param content   文件字节内容
     * @param excelType 工作簿类型
     * @param headClass 行映射类型，读取原始 Map 时可为空
     * @param listener  读取监听器
     * @return {@link ExcelReaderBuilder} 读取构建器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static ExcelReaderBuilder buildReader(
        byte[] content,
        ExcelTypeEnum excelType,
        Class<?> headClass,
        ReadListener<?> listener
    ) {
        if (excelType == ExcelTypeEnum.CSV) {
            boolean bom = Utf8Utils.hasBom(content);
            int offset = bom ? Utf8Utils.BOM_LENGTH : 0;
            Charset csvCharset = bom || isValidUtf8(content, offset) ? StandardCharsets.UTF_8 : GB18030;
            ByteArrayInputStream input = new ByteArrayInputStream(content, offset, content.length - offset);
            ExcelReaderBuilder builder = headClass == null
                ? FesodSheet.read(input, listener)
                : FesodSheet.read(input, headClass, listener);
            return builder.excelType(ExcelTypeEnum.CSV).charset(csvCharset);
        }
        ByteArrayInputStream input = new ByteArrayInputStream(content);
        ExcelReaderBuilder builder = headClass == null
            ? FesodSheet.read(input, listener)
            : FesodSheet.read(input, headClass, listener);
        return builder.excelType(ExcelTypeEnum.XLSX);
    }

    /**
     * 根据扩展名解析工作簿类型
     *
     * @param extension 文件扩展名
     * @return {@link ExcelTypeEnum} 支持时返回对应枚举，否则返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static ExcelTypeEnum detectExcelType(String extension) {
        if (StringUtils.isBlank(extension)) {
            return null;
        }
        return switch (extension.trim().toLowerCase(Locale.ROOT)) {
            case "xlsx" -> ExcelTypeEnum.XLSX;
            case "csv" -> ExcelTypeEnum.CSV;
            default -> null;
        };
    }

    /**
     * 格式化单条 Bean 校验失败信息
     *
     * @param rowType   行映射 DTO 类型
     * @param violation 校验约束异常
     * @param locale    语言环境
     * @return {@link String} 本地化行校验失败原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private String violationMessage(Class<?> rowType, ConstraintViolation<?> violation, Locale locale) {
        String column = columnOf(rowType, violation.getPropertyPath().toString());
        return message(messageSource, locale, "import.row.invalid", "%s %s".formatted(column, violation.getMessage()));
    }

    /**
     * 检查这段字节能否按 UTF-8 严格解码
     *
     * @param bytes  字节数组
     * @param offset 起始偏移
     * @return {@code boolean} 为有效 UTF-8 序列时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean isValidUtf8(byte[] bytes, int offset) {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.length - offset));
            return true;
        } catch (CharacterCodingException ex) {
            return false;
        }
    }

    /**
     * 读取指定消息源的国际化文案
     *
     * @param source 消息源
     * @param locale 语言环境
     * @param key    消息键
     * @param args   格式化参数
     * @return {@link String} 本地化文案
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static String message(MessageSource source, Locale locale, String key, Object... args) {
        return source.getMessage(key, args, key, LocaleUtils.normalize(locale));
    }

    /**
     * 字段的列名
     *
     * @param field 导入行类型的字段
     * @return {@link String} 列名，没有 {@code @ExcelProperty} 时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    private static String columnName(Field field) {
        ExcelProperty property = field.getAnnotation(ExcelProperty.class);
        if (property == null || property.value().length == 0) {
            return null;
        }
        return property.value()[property.value().length - 1].strip();
    }

    /**
     * 单个文件的读取结果，包含数据行、错误明细和计入整批上限的行数
     *
     * @param rows        已完成类型转换和 Bean 校验的数据行，业务校验结果另见 errors
     * @param errors      校验失败明细
     * @param rowCount    当前文件实际读取数据行数
     * @param capExceeded 整批数据行数是否超限
     * @param <R>         行数据类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record FileReadOutcome<R>(
        List<R> rows,
        List<ImportErrorDTO> errors,
        int rowCount,
        boolean capExceeded
    ) {
        /**
         * 记录读取失败的原因，整批行数超限时不指定出错文件
         *
         * @param fileName    当前文件名
         * @param reason      失败原因
         * @param capExceeded 整批行数是否超限
         * @param <R>         导入行类型
         * @return {@link FileReadOutcome} 包含错误明细的读取结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        private static <R> FileReadOutcome<R> failure(String fileName, String reason, boolean capExceeded) {
            ImportErrorDTO error = ImportErrorDTO.builder()
                .file(capExceeded ? null : fileName)
                .reason(reason)
                .build();
            return new FileReadOutcome<>(List.of(), List.of(error), 0, capExceeded);
        }
    }

    /**
     * 本批所有文件的读取结果，含计入上限的总行数
     *
     * @param rows          全部有效数据行
     * @param errors        全部校验失败明细
     * @param totalDataRows 累计读取的数据行数（含错误行）
     * @param <R>           行数据类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record BatchReadResult<R>(
        List<R> rows,
        List<ImportErrorDTO> errors,
        int totalDataRows
    ) {
    }

    /**
     * 读取到的表头和数据行
     *
     * @param headers 列名，按列顺序
     * @param rows    数据行，按行顺序
     * @param <R>     导入行类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    private record Sheet<R>(List<String> headers, List<Row<R>> rows) {
    }

    /**
     * 单行数据的读取结果
     *
     * @param number 工作表中的行号，从 1 开始
     * @param value  转换后的行，转换失败时可能为空
     * @param cells  原始文字，按表头列序
     * @param error  转换失败的原因，没有时为空
     * @param <R>    导入行类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    private record Row<R>(int number, R value, List<String> cells, String error) {
    }

    /**
     * 原始文字
     *
     * @param headerMap 列序到列名
     * @param rows      行序到各列文字
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    private record RawSheet(Map<Integer, String> headerMap, Map<Integer, Map<Integer, String>> rows) {

        /**
         * 列名，按列顺序
         *
         * @return {@link List} 列名
         * @author payne.zhuang
         * @since 1.0.0 - 2026-09-19
         */
        List<String> headers() {
            return List.copyOf(headerMap.values());
        }

        /**
         * 列序对应的列名
         *
         * @param index 列序
         * @return {@link String} 列名，不是表头列时为空
         * @author payne.zhuang
         * @since 1.0.0 - 2026-09-19
         */
        String headerAt(Integer index) {
            return index == null ? null : headerMap.get(index);
        }

        /**
         * 一行的原始文字，按表头列序
         *
         * @param cells 列序到文字
         * @return {@link List} 原始文字
         * @author payne.zhuang
         * @since 1.0.0 - 2026-09-19
         */
        List<String> cellsOf(Map<Integer, String> cells) {
            return headerMap.keySet().stream()
                .map(index -> Objects.requireNonNullElse(cells.get(index), Chars.EMPTY))
                .collect(Collectors.toCollection(ArrayList::new));
        }
    }
}
