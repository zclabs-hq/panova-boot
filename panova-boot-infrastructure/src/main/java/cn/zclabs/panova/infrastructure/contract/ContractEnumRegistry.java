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

package cn.zclabs.panova.infrastructure.contract;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.ContractEnum;
import com.google.common.base.CaseFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.util.ClassUtils;

import java.lang.reflect.Field;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 前后端共享枚举的注册表：收集带 {@link ContractEnum} 的枚举，推导枚举键、所属模块和各常量的值
 * <p>
 * 首次调用时扫描一次，结果只读；前端枚举生成读取全部定义，字典同步和字典项取值校验只读取启用字典同步的定义，
 * 启动时的字典同步会调用本类，枚举定义不符合规则时启动失败
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ContractEnumRegistry {

    /**
     * 扫描根包，覆盖 common、infrastructure、业务模块和插件
     */
    public static final String DEFAULT_SCAN_PACKAGE = "cn.zclabs.panova";

    /**
     * 枚举键和值的长度上限，与 sys_dict.code、sys_dict_item.value 的列宽一致
     */
    public static final int MAX_LENGTH = 64;

    /**
     * 不属于业务模块或插件的枚举归入此模块
     */
    public static final String COMMON_MODULE = "common";

    /**
     * 枚举键格式：小写字母开头，只含小写字母、数字和下划线
     */
    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z][a-z0-9_]*$");

    /**
     * 从包名截取模块名，cn.zclabs.panova.modules.system.api.enums 截取为 system
     */
    private static final Pattern MODULE_PATTERN = Pattern.compile("^cn\\.zclabs\\.panova\\.(?:modules|plugins)\\.([^.]+)(?:\\..*)?$");

    /**
     * 按数字输出的字段类型
     */
    private static final Set<Class<?>> NUMBER_TYPES = Set.of(int.class, Integer.class, short.class, Short.class);

    /**
     * 按字符串输出的字段类型，Long 按项目约定以字符串传输
     */
    private static final Set<Class<?>> STRING_TYPES = Set.of(String.class, long.class, Long.class);

    /**
     * 全部定义，按枚举键排序
     *
     * @return {@link Collection} 前后端共享的枚举定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static Collection<Definition> all() {
        return Holder.DEFINITIONS.values();
    }

    /**
     * 启用字典同步的枚举定义，按字典编码排序
     *
     * @return {@link List} 需要同步到字典的定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static List<Definition> dictDefinitions() {
        return all().stream().filter(Definition::dict).toList();
    }

    /**
     * 按字典编码查找启用字典同步的枚举定义
     *
     * @param dictCode 字典编码
     * @return {@link Optional} 字典未绑定枚举，或枚举未启用字典同步时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static Optional<Definition> find(String dictCode) {
        return Optional.ofNullable(dictCode).map(Holder.DEFINITIONS::get).filter(Definition::dict);
    }

    /**
     * 判断字典是否绑定了枚举
     *
     * @param dictCode 字典编码
     * @return {@code boolean} 已绑定时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static boolean isBound(String dictCode) {
        return find(dictCode).isPresent();
    }

    /**
     * 判断值是否属于字典所绑定枚举的取值
     *
     * @param dictCode 字典编码
     * @param value    字典项值
     * @return {@code boolean} 字典未绑定枚举、或枚举中没有该值时返回 {@code false}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static boolean contains(String dictCode, String value) {
        return find(dictCode).map(definition -> definition.contains(value)).orElse(false);
    }

    /**
     * 解析给定枚举，按枚举键建立只读的定义表；单测通过它传入夹具
     *
     * @param enumTypes 带 {@link ContractEnum} 的枚举类
     * @return {@link SortedMap} 按枚举键排序的定义
     * @throws IllegalStateException 枚举不符合规则，或两个枚举使用同一个枚举键时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    static SortedMap<String, Definition> load(Collection<Class<?>> enumTypes) {
        // 逐个解析枚举，按枚举键放进有序表；同一个键出现两次时由合并函数直接抛异常
        return enumTypes.stream()
            .map(ContractEnumRegistry::inspect)
            .collect(Collectors.collectingAndThen(
                Collectors.toMap(Definition::key, Function.identity(), ContractEnumRegistry::rejectSharedKey, TreeMap::new),
                Collections::unmodifiableSortedMap));
    }

    /**
     * 解析单个枚举的枚举键、所属模块和全部取值
     *
     * @param enumType 带 {@link ContractEnum} 的类
     * @return {@link Definition} 前后端共享的枚举定义
     * @throws IllegalStateException 标注对象不是枚举、枚举键格式不对，或取值为空、重复、超长时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static Definition inspect(Class<?> enumType) {
        // 1. 注解只能标在枚举上；扫描按注解过滤，类、接口误加注解也会被扫到，在这里拦下
        ContractEnum annotation = enumType.getAnnotation(ContractEnum.class);
        if (!enumType.isEnum() || annotation == null) {
            throw new IllegalStateException("@ContractEnum 只能标注在枚举上: %s".formatted(enumType.getName()));
        }

        // 2. 确定枚举键，注解写了 key 用注解的，没写时由类名推导
        String key = StringUtils.defaultIfBlank(annotation.key(), deriveKey(enumType));

        // 3. 校验枚举键格式，前端据此生成枚举名；启用字典同步时也作为字典编码，长度受 sys_dict.code 列宽限制
        if (key.length() > MAX_LENGTH || !KEY_PATTERN.matcher(key).matches()) {
            throw new IllegalStateException("枚举键 %s 不符合格式，只能用小写字母、数字和下划线，以字母开头，不超过 %d 个字符: %s"
                .formatted(key, MAX_LENGTH, enumType.getName()));
        }

        // 4. 找到取值字段，默认读 code 字段，枚举没有 code 字段时取常量名，注解另行指定时读指定字段
        Field codeField = findCodeField(enumType, annotation.code());

        // 5. 按声明顺序读取每个常量的值，顺序决定前端选项和补建字典项的默认排序
        List<Item> items = Arrays.stream(enumType.getEnumConstants())
            .map(constant -> toItem(enumType, (Enum<?>) constant, codeField))
            .toList();

        // 6. 同一枚举内的值不能重复，否则字典项会冲突，前端也无法区分
        rejectDuplicateValue(enumType, items);

        // 7. 组装定义，模块名取自包名，前端按模块拆分生成文件
        return Definition.builder()
            .key(key)
            .module(moduleOf(enumType))
            .enumType(enumType)
            .dict(annotation.dict())
            .items(items)
            .build();
    }

    /**
     * 由类名推导枚举键，嵌套枚举从最外层类开始拼接，FilterExpression.Logic 推导为 filter_expression_logic
     *
     * @param enumType 枚举类
     * @return {@link String} 枚举键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static String deriveKey(Class<?> enumType) {
        // 1. 从枚举本身逐层向外取外层类，每层类名由大驼峰转为下划线小写
        List<String> names = Stream.<Class<?>>iterate(enumType, Objects::nonNull, Class::getEnclosingClass)
            .map(type -> CaseFormat.UPPER_CAMEL.to(CaseFormat.LOWER_UNDERSCORE, type.getSimpleName()))
            .collect(Collectors.toCollection(ArrayList::new));

        // 2. 取到的顺序是由内向外，反转成由外向内后用下划线拼接
        Collections.reverse(names);
        return String.join(Chars.UNDERSCORE, names);
    }

    /**
     * 查找取值字段并校验类型；使用默认的 code 而枚举没有该字段时返回 {@code null}，表示取常量名
     *
     * @param enumType  枚举类
     * @param fieldName 字段名
     * @return {@link Field} 取值字段，取常量名时为 {@code null}
     * @throws IllegalStateException 显式指定的字段不存在，或字段类型不受支持时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static Field findCodeField(Class<?> enumType, String fieldName) {
        // 1. 查找字段，默认的 code 不存在说明枚举没有值字段，按约定取常量名；显式指定的字段不存在属于写错，直接失败
        Field field;
        try {
            field = enumType.getDeclaredField(fieldName);
        } catch (NoSuchFieldException exception) {
            if (ContractEnum.DEFAULT_CODE.equals(fieldName)) {
                return null;
            }
            throw new IllegalStateException("枚举 %s 没有字段 %s".formatted(enumType.getName(), fieldName), exception);
        }

        // 2. 只支持能原样写进字典项值的类型，其他类型无法保证前后端一致
        if (!NUMBER_TYPES.contains(field.getType()) && !STRING_TYPES.contains(field.getType())) {
            throw new IllegalStateException("枚举 %s 的字段 %s 类型为 %s，只支持 int、Integer、Short、String、Long"
                .formatted(enumType.getName(), fieldName, field.getType().getSimpleName()));
        }

        // 3. 值字段通常是 private，打开访问权限后供后续逐个常量读取
        field.setAccessible(true);
        return field;
    }

    /**
     * 读取单个常量的值：int、Short 保持数字，String、Long 转为字符串
     *
     * @param enumType  枚举类
     * @param constant  枚举常量
     * @param codeField 取值字段，为 {@code null} 时取常量名
     * @return {@link Item} 常量定义
     * @throws IllegalStateException 值为空或超长时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static Item toItem(Class<?> enumType, Enum<?> constant, Field codeField) {
        // 1. 没有值字段时值就是常量名
        if (codeField == null) {
            return Item.builder().name(constant.name()).value(constant.name()).build();
        }

        // 2. 读取字段值，空值会让字典项和前端枚举都没有可用的值，直接失败
        Object raw;
        try {
            raw = codeField.get(constant);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("无法读取枚举 %s.%s 的值".formatted(enumType.getName(), constant.name()), exception);
        }
        if (raw == null || StringUtils.isBlank(raw.toString())) {
            throw new IllegalStateException("枚举 %s.%s 的值为空".formatted(enumType.getName(), constant.name()));
        }

        // 3. int、Short 保持数字，前端生成数字枚举；String、Long 转为字符串，Long 按项目约定以字符串传输
        Object value = raw instanceof Number number && NUMBER_TYPES.contains(codeField.getType())
            ? (Object) number.intValue()
            : raw.toString();

        // 4. 值的长度受 sys_dict_item.value 列宽限制
        if (value.toString().length() > MAX_LENGTH) {
            throw new IllegalStateException("枚举 %s.%s 的值超过 %d 个字符"
                .formatted(enumType.getName(), constant.name(), MAX_LENGTH));
        }

        return Item.builder().name(constant.name()).value(value).build();
    }

    /**
     * 同一枚举内的值不能重复，按字典项值比较
     *
     * @param enumType 枚举类
     * @param items    常量定义
     * @throws IllegalStateException 有重复值时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static void rejectDuplicateValue(Class<?> enumType, List<Item> items) {
        // 按字典项值分组计数，找出第一个出现多次的值；数字 1 和字符串 "1" 写进字典后相同，按字符串比较
        items.stream()
            .collect(Collectors.groupingBy(Item::dictValue, LinkedHashMap::new, Collectors.counting()))
            .entrySet().stream()
            .filter(entry -> entry.getValue() > 1)
            .map(Map.Entry::getKey)
            .findFirst()
            .ifPresent(value -> {
                throw new IllegalStateException("枚举 %s 的值 %s 重复".formatted(enumType.getName(), value));
            });
    }

    /**
     * 两个枚举不能使用同一个枚举键，作为建表时的键冲突处理
     *
     * @param occupied  已登记的定义
     * @param duplicate 后出现的定义
     * @return {@link Definition} 不会返回，总是抛出异常
     * @throws IllegalStateException 总是抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static Definition rejectSharedKey(Definition occupied, Definition duplicate) {
        throw new IllegalStateException("枚举键 %s 同时被 %s 和 %s 使用"
            .formatted(occupied.key(), occupied.enumType().getName(), duplicate.enumType().getName()));
    }

    /**
     * 按包名推导所属模块
     *
     * @param enumType 枚举类
     * @return {@link String} 业务模块或插件名，其余为 {@link #COMMON_MODULE}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static String moduleOf(Class<?> enumType) {
        Matcher matcher = MODULE_PATTERN.matcher(enumType.getPackageName());
        return matcher.matches() ? matcher.group(1) : COMMON_MODULE;
    }

    /**
     * 扫描包下全部带 {@link ContractEnum} 的类，不维护登记清单
     *
     * @return {@link List} 扫描到的类
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static List<Class<?>> scan() {
        // 1. 不使用默认过滤器，只收集带 @ContractEnum 的类，不需要维护登记清单
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(ContractEnum.class));

        // 2. 扫描结果只有类名，逐个加载成 Class
        return scanner.findCandidateComponents(ContractEnumRegistry.DEFAULT_SCAN_PACKAGE).stream()
            .map(BeanDefinition::getBeanClassName)
            .filter(Objects::nonNull)
            .<Class<?>>map(ContractEnumRegistry::loadClass)
            .toList();
    }

    /**
     * 按类名加载扫描到的类
     *
     * @param className 全限定类名
     * @return {@link Class} 加载后的类
     * @throws IllegalStateException 类无法加载时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static Class<?> loadClass(String className) {
        try {
            return ClassUtils.forName(className, ContractEnumRegistry.class.getClassLoader());
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException("无法加载契约枚举 %s".formatted(className), exception);
        }
    }

    /**
     * 延迟扫描 {@link #DEFAULT_SCAN_PACKAGE}：首次访问时才加载，由类加载机制保证只扫描一次
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static final class Holder {

        /**
         * 按枚举键排序的全部定义
         */
        private static final SortedMap<String, Definition> DEFINITIONS = load(scan());
    }

    /**
     * 单个前后端共享枚举的定义
     *
     * @param key      枚举键，启用字典同步时也是字典编码
     * @param module   所属模块，取自包名
     * @param enumType 枚举类
     * @param dict     是否同步到数据字典
     * @param items    常量，按声明顺序排列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Builder
    public record Definition(String key, String module, Class<?> enumType, boolean dict, List<Item> items) {

        /**
         * 判断值是否属于本枚举的取值
         *
         * @param value 字典项值
         * @return {@code boolean} 属于时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-31
         */
        public boolean contains(String value) {
            return items.stream().map(Item::dictValue).anyMatch(itemValue -> itemValue.equals(value));
        }
    }

    /**
     * 单个枚举常量
     *
     * @param name  常量名
     * @param value 值，数字字段为 Integer，其余为 String
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Builder
    @Schema(description = "枚举常量")
    public record Item(
        @Schema(description = "常量名", example = "DIRECTORY") String name,
        @Schema(description = "值，数字字段输出数字，其余输出字符串", example = "0") Object value) {

        /**
         * 值的字符串形式，与 sys_dict_item.value 一致，也用于判断重复
         *
         * @return {@link String} 字典项值
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-31
         */
        public String dictValue() {
            return String.valueOf(value);
        }
    }
}
