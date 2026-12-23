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

import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionResource;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionSerializerModifier;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.dict.dto.DictItemDTO;
import cn.zclabs.panova.modules.system.api.exports.spi.ExportColumn;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.ser.BeanPropertyWriter;
import tools.jackson.databind.ser.BeanSerializer;
import tools.jackson.databind.ser.jdk.StringSerializer;

import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 按导出 VO 上的 {@link ExportColumn} 生成模板字段和填充数据
 * <p>
 * 字段路径为 {@code 记录名.字段名}，字典值转换为名称，时间按指定时区转换
 * 需要脱敏或自定义转换的文本沿用接口的序列化规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-26
 */
@Component
@RequiredArgsConstructor
public class ExportModelBuilder {

    /**
     * 按 VO 类型缓存的导出字段
     */
    private static final Map<Class<?>, List<Column>> COLUMNS = new ConcurrentHashMap<>();

    /**
     * 业务对象存放租户自定义字段映射的默认属性名
     */
    private static final String EXT_FIELDS_PROPERTY = "extFields";

    private final SysDictApi sysDictApi;

    private final JsonMapper jsonMapper;
    private final MessageSource messageSource;

    private final FieldPermissionCatalog fieldPermissionCatalog;
    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;

    /**
     * 模板可用的字段路径及值类型
     *
     * @param exporter 业务的导出器
     * @return {@link Map} 字段路径与值类型，按路径排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public Map<String, Class<?>> variables(Exporter<?> exporter) {
        ExporterRegistry.assertValidRecordKey(exporter);
        return fieldPermissionAuthorizer.inBatch(() -> buildVariables(exporter));
    }

    /**
     * 合并本批可用的固定列和自定义字段
     *
     * @param exporter 业务导出器
     * @return {@link Map} 可用变量及其类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private Map<String, Class<?>> buildVariables(Exporter<?> exporter) {
        Map<String, Class<?>> result = visibleColumns(exporter).stream().collect(Collectors.toMap(
            column -> path(exporter, column), Column::valueType, (first, _) -> first, TreeMap::new));
        for (SysCustomFieldDef def : visibleCustomDefs(exporter)) {
            Class<?> javaType = switch (def.getFieldType()) {
                case NUMBER -> Long.class;
                case DECIMAL -> BigDecimal.class;
                case BOOLEAN -> Boolean.class;
                case TEXT, DATE, SELECT, DICT -> String.class;
            };
            result.putIfAbsent("%s.%s.%s".formatted(exporter.recordKey(), EXT_FIELDS_PROPERTY, def.getFieldKey()), javaType);
        }
        return result;
    }

    /**
     * 翻译字段显示名称，以字段路径为键返回
     *
     * @param exporter 业务的导出器
     * @param locale   目标语言，为空时沿用上下文语言
     * @return {@link Map} 字段路径与翻译后的显示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public Map<String, String> labels(Exporter<?> exporter, Locale locale) {
        Locale targetLocale = Objects.requireNonNullElseGet(locale, LocaleContextHolder::getLocale);
        return fieldPermissionAuthorizer.inBatch(() -> buildLabels(exporter, targetLocale));
    }

    /**
     * 翻译固定列名称，自定义字段沿用用户填写的名称
     *
     * @param exporter     业务导出器
     * @param targetLocale 目标语言
     * @return {@link Map} 字段路径与显示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private Map<String, String> buildLabels(Exporter<?> exporter, Locale targetLocale) {
        ExporterRegistry.assertValidRecordKey(exporter);
        Map<String, String> result = visibleColumns(exporter).stream()
            .filter(column -> StringUtils.isNotBlank(column.label()))
            .collect(Collectors.toMap(
                column -> path(exporter, column),
                column -> translateLabel(column.label(), targetLocale),
                (first, _) -> first,
                TreeMap::new));
        for (SysCustomFieldDef def : visibleCustomDefs(exporter)) {
            result.putIfAbsent("%s.%s.%s".formatted(exporter.recordKey(), EXT_FIELDS_PROPERTY, def.getFieldKey()),
                def.getLabel());
        }
        return result;
    }

    /**
     * 示例记录的填充数据，管理员预览和保存校验时使用
     *
     * @param exporter 业务的导出器
     * @param zone     时间转换使用的时区
     * @return {@link Map} 以记录名为键的字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public Map<String, Object> buildExample(Exporter<?> exporter, ZoneId zone) {
        return buildExample(exporter, zone, LocaleContextHolder.getLocale());
    }

    /**
     * 按指定文档语言构建示例记录的填充数据
     *
     * @param exporter 业务的导出器
     * @param zone     时间转换使用的时区
     * @param locale   目标文档语言
     * @return {@link Map} 以记录名为键的字段（并附带翻译后的 {@code label}）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public Map<String, Object> buildExample(Exporter<?> exporter, ZoneId zone, Locale locale) {
        ExporterRegistry.assertValidRecordKey(exporter);
        Locale targetLocale = Objects.requireNonNullElseGet(locale, LocaleContextHolder::getLocale);
        return fieldPermissionAuthorizer.inBatch(() -> example(exporter, zone, targetLocale));
    }

    /**
     * 按当前数据权限批量读取记录，按传入 ID 的顺序生成填充数据
     *
     * @param exporter 业务的导出器
     * @param ids      记录 ID，已去重
     * @param zone     时间转换使用的时区
     * @return {@link List} 每条记录的 ID、单号和填充数据
     * @throws BizException 有记录不存在或不可读时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public List<ExportRecord> buildRecords(Exporter<?> exporter, List<Long> ids, ZoneId zone) {
        return buildRecords(exporter, ids, zone, LocaleContextHolder.getLocale());
    }

    /**
     * 按指定文档语言和当前数据权限批量读取记录，按传入 ID 的顺序生成填充数据
     *
     * @param exporter 业务的导出器
     * @param ids      记录 ID，已去重
     * @param zone     时间转换使用的时区
     * @param locale   目标文档语言
     * @return {@link List} 每条记录的 ID、单号和填充数据
     * @throws BizException 有记录不存在或不可读时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public List<ExportRecord> buildRecords(Exporter<?> exporter, List<Long> ids, ZoneId zone, Locale locale) {
        return buildRecords(exporter, ids, zone, locale, Set.of());
    }

    /**
     * 在当前发起人可见的列中按路径选取本批要转换的字段
     *
     * @param exporter 业务导出器
     * @param ids      本批记录 ID
     * @param zone     时间转换使用的时区
     * @param locale   目标文档语言
     * @param paths    所选列路径，空集表示全部可见列
     * @return {@link List} 本批记录模型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public List<ExportRecord> buildRecords(Exporter<?> exporter, List<Long> ids, ZoneId zone, Locale locale,
                                           Set<String> paths) {
        ExporterRegistry.assertValidRecordKey(exporter);
        Locale targetLocale = Objects.requireNonNullElseGet(locale, LocaleContextHolder::getLocale);
        // 每批按发起人当前权限取数，下一批重新核验
        return fieldPermissionAuthorizer.inBatch(() -> records(exporter, ids, zone, targetLocale, paths));
    }

    /**
     * 示例记录的填充数据
     *
     * @param exporter 业务的导出器
     * @param zone     时区
     * @param locale   目标语言
     * @param <V>      导出 VO
     * @return {@link Map} 填充数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    private <V> Map<String, Object> example(Exporter<V> exporter, ZoneId zone, Locale locale) {
        V sample = Objects.requireNonNullElseGet(exporter.example(locale), exporter::example);
        List<Column> columns = visibleColumns(exporter);
        Map<String, Object> fields = buildFields(columns, sample, zone, locale, requiresJson(sample.getClass(), columns),
            new HashMap<>());
        if (fields.containsKey(EXT_FIELDS_PROPERTY) && fieldResource(exporter).isPresent()) {
            Map<String, Object> exampleExt = new LinkedHashMap<>();
            for (SysCustomFieldDef def : visibleCustomDefs(exporter)) {
                exampleExt.put(def.getFieldKey(), sampleValueForCustomField(def, locale));
            }
            fields.put(EXT_FIELDS_PROPERTY, exampleExt);
        }
        return Map.of(exporter.recordKey(), fields);
    }

    /**
     * 读取并转换记录
     *
     * @param exporter 业务的导出器
     * @param ids      记录 ID
     * @param zone     时区
     * @param locale   目标语言
     * @param paths    选中的列路径，空集表示全部可见列
     * @param <V>      导出 VO
     * @return {@link List} 每条记录的 ID、单号和填充数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    private <V> List<ExportRecord> records(Exporter<V> exporter, List<Long> ids, ZoneId zone, Locale locale,
                                           Set<String> paths) {
        Map<Long, V> byId = loadById(exporter, ids);
        Set<String> roots = new HashSet<>();
        for (String path : paths) {
            int nested = path.indexOf('.', exporter.recordKey().length() + 1);
            roots.add(nested < 0 ? path : path.substring(0, nested));
        }
        List<Column> columns = visibleColumns(exporter).stream()
            .filter(column -> roots.isEmpty() || roots.contains(path(exporter, column))).toList();
        Map<String, Map<String, String>> labels = new HashMap<>();
        Class<V> type = exporter.recordType();
        boolean serializeText = requiresJson(type, columns);
        Optional<Set<String>> visibleKeys = fieldResource(exporter)
            .map(resource -> fieldPermissionAuthorizer.visibleCustomFieldKeys(resource.resourceCode()).orElse(Set.of()));
        return ids.stream().map(byId::get).map(record -> {
            // 子类可能单独声明脱敏规则
            Map<String, Object> fields = buildFields(columns, record, zone, locale, serializeText || record.getClass() != type, labels);
            if (visibleKeys.isPresent() && fields.containsKey(EXT_FIELDS_PROPERTY)) {
                fields.put(EXT_FIELDS_PROPERTY, visibleExtFields(fields.get(EXT_FIELDS_PROPERTY), visibleKeys.get()));
            }
            return new ExportRecord(exporter.recordId(record), exporter.recordNo(record), Map.of(exporter.recordKey(), fields));
        }).toList();
    }

    /**
     * 业务已按可见键补齐空值时直接复用，否则只取模板可读的键
     *
     * @param raw  记录中的扩展字段
     * @param keys 当前可见的原始键
     * @return {@link Map} 模板可用的扩展字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static Map<?, ?> visibleExtFields(Object raw, Set<String> keys) {
        Map<?, ?> source = raw instanceof Map<?, ?> map ? map : Map.of();
        if (source.keySet().equals(keys)) {
            return source;
        }
        Map<String, Object> visible = new LinkedHashMap<>();
        keys.forEach(key -> visible.put(key, source.get(key)));
        return visible;
    }

    /**
     * 每批检查一次 Jackson 使用的文本序列化器，普通字符串直接读 getter
     *
     * @param type    导出 VO 类型
     * @param columns 当前用户可见的导出列
     * @return {@code boolean} 有脱敏、字段别名或其他定制输出时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private boolean requiresJson(Class<?> type, List<Column> columns) {
        Map<String, Method> text = columns.stream()
            .filter(column -> column.textual() && StringUtils.isBlank(column.dict()))
            .collect(Collectors.toMap(Column::name, Column::getter));
        if (text.isEmpty()) {
            return false;
        }
        var serializer = jsonMapper._serializationContext().findRootValueSerializer(type);
        if (!(serializer instanceof BeanSerializer bean) || bean.getFilterId() != null) {
            return true;
        }
        // 受控字段已按当前权限筛选，其他定制写入器仍走原序列化流程
        bean.properties().forEachRemaining(property -> {
            if (property instanceof BeanPropertyWriter writer && writer.getSerializer() instanceof StringSerializer
                && !writer.willSuppressNulls() && (writer.getClass() == BeanPropertyWriter.class
                || FieldPermissionSerializerModifier.isPermissionWriter(writer))) {
                text.remove(writer.getName(), writer.getMember().getMember());
            }
        });
        return !text.isEmpty();
    }

    /**
     * 按模板列提取记录值，文本沿用接口序列化时的脱敏规则
     *
     * @param columns       当前用户可见的导出列
     * @param record        记录
     * @param zone          时间转换使用的时区
     * @param locale        目标语言，用于字典名称转换
     * @param serializeText 是否需要通过 Jackson 获取文本
     * @param labels        当前批次和语言的字典标签
     * @return {@link Map} 按字段名索引的模板值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    private Map<String, Object> buildFields(List<Column> columns, Object record, ZoneId zone, Locale locale,
                                            boolean serializeText, Map<String, Map<String, String>> labels) {
        JsonNode visible = serializeText ? jsonMapper.valueToTree(record) : null;
        Map<String, Object> fields = new LinkedHashMap<>();
        columns.forEach(column -> fields.put(column.name(), value(column, record, visible, zone, locale, labels)));
        return fields;
    }

    /**
     * 变量、标签、预览和实际导出使用相同的固定列
     *
     * @param exporter 业务导出器
     * @return {@link List} 当前用户可见的导出列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private List<Column> visibleColumns(Exporter<?> exporter) {
        var levels = fieldResource(exporter)
            .map(resource -> fieldPermissionAuthorizer.getResourceLevels(resource.resourceCode()))
            .orElse(Map.of());
        return columns(exporter.recordType()).stream()
            .filter(column -> levels.get(column.name()) != FieldPermissionLevel.HIDDEN)
            .toList();
    }

    /**
     * 读取导出记录对应的字段权限资源
     *
     * @param exporter 业务导出器
     * @return {@link Optional} 未标注字段权限的记录不展开自定义字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static Optional<FieldPermissionResource> fieldResource(Exporter<?> exporter) {
        return Optional.ofNullable(AnnotationUtils.findAnnotation(exporter.recordType(), FieldPermissionResource.class));
    }

    /**
     * 模板的变量、标签和示例共用与导出数据相同的可见字段范围
     *
     * @param exporter 业务导出器
     * @return {@link List} 可见的自定义字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private List<SysCustomFieldDef> visibleCustomDefs(Exporter<?> exporter) {
        return fieldResource(exporter).map(resource -> {
            String code = resource.resourceCode();
            Set<String> keys = fieldPermissionAuthorizer.visibleCustomFieldKeys(code).orElse(Set.of());
            return fieldPermissionCatalog.listEnabledCustomDefsForResource(code).stream()
                .filter(def -> keys.contains(def.getFieldKey()))
                .toList();
        }).orElse(List.of());
    }

    /**
     * 为可见自定义字段生成预览与模板校验使用的样例值
     *
     * @param def    自定义字段定义
     * @param locale 文档语言
     * @return {@link Object} 示例值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private Object sampleValueForCustomField(SysCustomFieldDef def, Locale locale) {
        return switch (def.getFieldType()) {
            case TEXT -> "DEMO";
            case NUMBER -> 1L;
            case DECIMAL -> new BigDecimal("10.00");
            case DATE -> "2026-11-18";
            case BOOLEAN -> Boolean.TRUE;
            case SELECT -> ObjectUtils.isNotEmpty(def.getOptions()) ? def.getOptions().getFirst() : "OPTION";
            case DICT -> {
                var items = StringUtils.isBlank(def.getDictCode()) ? List.<DictItemDTO>of()
                    : sysDictApi.listByCode(def.getDictCode());
                if (ObjectUtils.isEmpty(items)) {
                    yield "VALUE";
                }
                String code = items.getFirst().getValue();
                String label = sysDictApi.getLabel(def.getDictCode(), code, locale);
                yield Objects.requireNonNullElse(label, code);
            }
        };
    }

    /**
     * 按当前数据权限批量读取记录，生成文件和下载时共用此校验
     *
     * @param exporter 业务的导出器
     * @param ids      记录 ID，已去重
     * @param <V>      导出 VO
     * @return {@link Map} 按 ID 索引的记录
     * @throws BizException 有记录不存在或不可读时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public static <V> Map<Long, V> loadById(Exporter<V> exporter, List<Long> ids) {
        Map<Long, V> byId = exporter.load(ids).stream()
            .collect(Collectors.toMap(exporter::recordId, Function.identity(), (first, _) -> first));
        if (!byId.keySet().containsAll(ids)) {
            throw BizException.i18n("common.row.not-accessible");
        }
        return byId;
    }

    /**
     * 字段路径
     *
     * @param exporter 业务的导出器
     * @param column   导出字段
     * @return {@link String} 记录名加字段名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    private static String path(Exporter<?> exporter, Column column) {
        return "%s.%s".formatted(exporter.recordKey(), column.name());
    }

    /**
     * 转换一个字段的值
     *
     * @param column  导出字段
     * @param record  记录
     * @param visible 序列化后的记录，取脱敏后的文字
     * @param zone    时区
     * @param locale  目标语言
     * @param labels  本批共用的字典标签
     * @return {@link Object} 填进模板的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    private Object value(Column column, Object record, JsonNode visible, ZoneId zone, Locale locale,
                         Map<String, Map<String, String>> labels) {
        Object raw = read(column.getter(), record);
        if (StringUtils.isNotBlank(column.dict())) {
            if (raw == null) {
                return null;
            }
            String code = raw instanceof Enum<?> constant ? constant.name() : raw.toString();
            return labels.computeIfAbsent(column.dict(), _ -> new HashMap<>()).computeIfAbsent(code, _ -> {
                String translated = sysDictApi.getLabel(column.dict(), code, locale);
                if (translated == null) {
                    translated = sysDictApi.getLabel(column.dict(), code);
                }
                return Objects.requireNonNullElse(translated, code);
            });
        }
        return switch (raw) {
            case null -> null;
            case Instant instant -> LocalDateTime.ofInstant(instant, zone);
            case OffsetDateTime time -> time.atZoneSameInstant(zone).toLocalDateTime();
            case ZonedDateTime time -> time.withZoneSameInstant(zone).toLocalDateTime();
            case Enum<?> constant -> constant.name();
            case CharSequence text -> visible == null ? text.toString() : visible.path(column.name()).asString(null);
            default -> raw;
        };
    }

    /**
     * 按目标语言翻译字段标签，无对应词条时回退原文
     *
     * @param keyOrText 消息键或原文
     * @param locale    目标语言
     * @return {@link String} 翻译后的显示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private String translateLabel(String keyOrText, Locale locale) {
        if (StringUtils.isBlank(keyOrText)) {
            return keyOrText;
        }
        return messageSource.getMessage(keyOrText, null, keyOrText, locale);
    }

    /**
     * 调用 getter 取值
     *
     * @param getter getter
     * @param record 记录
     * @return {@link Object} 原始值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    private static Object read(Method getter, Object record) {
        try {
            return getter.invoke(record);
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw new IllegalStateException("无法读取导出字段: %s".formatted(getter.getName()), ex);
        }
    }

    /**
     * VO 上标了 {@link ExportColumn} 的字段，含父类字段和重写的 getter
     *
     * @param type VO 类型
     * @return {@link List} 导出字段，按声明顺序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    private static List<Column> columns(Class<?> type) {
        return COLUMNS.computeIfAbsent(type, ExportModelBuilder::scan);
    }

    /**
     * 扫描 VO 的导出字段
     *
     * @param type VO 类型
     * @return {@link List} 导出字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    private static List<Column> scan(Class<?> type) {
        // 1. 取得 VO 可读取的属性，导出时通过 getter 取值
        Map<String, PropertyDescriptor> properties;
        try {
            properties = Arrays.stream(Introspector.getBeanInfo(type).getPropertyDescriptors())
                .filter(property -> property.getReadMethod() != null)
                .collect(Collectors.toMap(PropertyDescriptor::getName, Function.identity()));
        } catch (IntrospectionException ex) {
            throw new IllegalStateException("无法读取导出 VO: %s".formatted(type.getName()), ex);
        }

        // 2. 先收集字段上的注解，同名时优先使用子类的声明
        Map<String, Column> columns = new LinkedHashMap<>();
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            Arrays.stream(current.getDeclaredFields())
                .filter(field -> field.isAnnotationPresent(ExportColumn.class))
                .forEach(field -> Optional.ofNullable(properties.get(field.getName())).ifPresent(property ->
                    columns.putIfAbsent(field.getName(), column(property, field.getAnnotation(ExportColumn.class)))));
        }

        // 3. 再收集 getter 上的注解，供继承属性等没有字段注解的属性使用
        properties.values().stream()
            .filter(property -> property.getReadMethod().isAnnotationPresent(ExportColumn.class))
            .sorted(Comparator.comparing(PropertyDescriptor::getName))
            .forEach(property -> columns.putIfAbsent(property.getName(),
                column(property, property.getReadMethod().getAnnotation(ExportColumn.class))));

        if (columns.isEmpty()) {
            throw new IllegalStateException("导出 VO 没有标注导出字段: %s".formatted(type.getName()));
        }
        return List.copyOf(columns.values());
    }

    /**
     * 组装导出字段
     *
     * @param property   属性
     * @param annotation 字段上的声明
     * @return {@link Column} 导出字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    private static Column column(PropertyDescriptor property, ExportColumn annotation) {
        return Column.builder()
            .name(property.getName())
            .type(property.getPropertyType())
            .getter(property.getReadMethod())
            .dict(annotation.dict())
            .label(annotation.label())
            .build();
    }

    /**
     * 一个导出字段
     *
     * @param name   字段名
     * @param type   字段类型
     * @param getter 取值方法
     * @param dict   字典编码，为空时不转换
     * @param label  显示名称，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Builder
    private record Column(String name, Class<?> type, Method getter, String dict, String label) {

        /**
         * 填进模板的值类型：字典和枚举为文字，带时区的时间转为本地时间
         *
         * @return {@link Class} 值类型
         * @author payne.zhuang
         * @since 1.0.0 - 2026-09-26
         */
        Class<?> valueType() {
            if (StringUtils.isNotBlank(dict) || type.isEnum()) {
                return String.class;
            }
            boolean zoned = type == Instant.class || type == OffsetDateTime.class || type == ZonedDateTime.class;
            return zoned ? LocalDateTime.class : type;
        }

        /**
         * 是否为文字字段
         *
         * @return {@code boolean} 是否为文字
         * @author payne.zhuang
         * @since 1.0.0 - 2026-09-26
         */
        boolean textual() {
            return CharSequence.class.isAssignableFrom(type);
        }
    }

    /**
     * 一条记录的填充数据
     *
     * @param id       记录 ID
     * @param recordNo 单号，没有时为空
     * @param model    以记录名为键的字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public record ExportRecord(Long id, String recordNo, Map<String, Object> model) {
    }
}
