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

package cn.zclabs.panova.modules.system.api.file.spi;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.modules.system.api.enums.FileBusinessSource;
import cn.zclabs.panova.modules.system.api.enums.FileRemovePolicy;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 文件的业务归属类型及删除策略，由业务模块定义为常量复用
 * 显示名称登记在 file_business_source 字典，附件类型词条见 {@link #categoryNameKey(FileCategory)}
 *
 * @param module       业务模块，例如 sales
 * @param type         模块内的业务类型，例如 order；可为空
 * @param removePolicy 业务记录删除后附件的处理方式，为空时按 {@link FileRemovePolicy#KEEP}
 * @param categories   可选的附件类型，按显示顺序排列；为空表示不区分附件类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
public record FileBusinessType(String module, String type, FileRemovePolicy removePolicy,
                               List<FileCategory> categories) {

    /**
     * 来源编码中模块与类型的分隔符
     */
    public static final String SEPARATOR = Chars.COLON;

    /**
     * 附件类型保存值的最大长度，与 sys_file.category 一致
     */
    public static final int CATEGORY_MAX_LENGTH = 32;

    /**
     * 模块是附件归属的必要分类，定义常量时即拒绝空值
     */
    public FileBusinessType {
        if (StringUtils.isBlank(module)) {
            throw new IllegalArgumentException("文件业务类型必须指定业务模块");
        }
        if (module.contains(SEPARATOR) || (type != null && type.contains(SEPARATOR))) {
            throw new IllegalArgumentException("文件业务模块和类型不能包含 %s".formatted(SEPARATOR));
        }
        if (removePolicy == null) {
            removePolicy = FileRemovePolicy.KEEP;
        }
        categories = CollectionUtils.copyList(categories);
        if (categories.stream().anyMatch(category -> category.name().length() > CATEGORY_MAX_LENGTH)) {
            throw new IllegalArgumentException("附件类型名称不能超过 %d 个字符".formatted(CATEGORY_MAX_LENGTH));
        }
    }

    /**
     * 由文件来源创建类型，各模块的类型常量都这样写，删除业务记录后默认保留附件
     *
     * @param source 文件来源
     * @return {@link FileBusinessType} 不区分附件类型、删除后保留附件的类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public static FileBusinessType of(FileBusinessSource source) {
        return of(source.getModule(), source.getType());
    }

    /**
     * 按保存的模块和类型还原，删除业务记录后默认保留附件
     *
     * @param module 业务模块，例如 sales
     * @param type   模块内的业务类型，例如 order；可为空
     * @return {@link FileBusinessType} 不区分附件类型、删除后保留附件的类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public static FileBusinessType of(String module, String type) {
        return new FileBusinessType(module, type, FileRemovePolicy.KEEP, List.of());
    }

    /**
     * 指定业务记录删除后附件的处理方式
     *
     * @param removePolicy 处理方式，为空时按 {@link FileRemovePolicy#KEEP}
     * @return {@link FileBusinessType} 只改删除策略的新常量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public FileBusinessType withRemovePolicy(FileRemovePolicy removePolicy) {
        return new FileBusinessType(module, type, removePolicy, categories);
    }

    /**
     * 登记附件类型，返回的新常量包含该枚举的全部取值，顺序即显示顺序
     *
     * @param categoryType 实现 {@link FileCategory} 的枚举
     * @param <E>          枚举类型
     * @return {@link FileBusinessType} 带附件类型的新常量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public <E extends Enum<E> & FileCategory> FileBusinessType withCategories(Class<E> categoryType) {
        return new FileBusinessType(module, type, removePolicy, List.of(categoryType.getEnumConstants()));
    }

    /**
     * 按保存值查找已登记的附件类型
     *
     * @param name 附件类型的枚举名
     * @return {@link Optional} 已登记的附件类型；未登记或为空时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public Optional<FileCategory> findCategory(String name) {
        return categories.stream().filter(category -> category.name().equals(name)).findFirst();
    }

    /**
     * 附件类型显示名称的 i18n 键，格式为 file.category.模块.类型.名称，名称转小写并以连字符分隔
     *
     * @param category 已登记的附件类型
     * @return {@link String} 例如 file.category.sales.order.import-data
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public String categoryNameKey(FileCategory category) {
        String name = category.name().toLowerCase(Locale.ROOT).replace(Chars.UNDERSCORE, Chars.HYPHEN);
        return String.join(Chars.DOT, "file.category", code().replace(SEPARATOR, Chars.DOT), name);
    }

    /**
     * 解析文件来源编码，与 {@link #code()} 互逆；结果只用于来源筛选，删除策略取默认值
     *
     * @param code 来源编码，例如 sales:order 或 sales
     * @return {@link FileBusinessType} 对应的模块与类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public static FileBusinessType parse(String code) {
        int index = code.indexOf(SEPARATOR);
        if (index < 0) {
            return of(code, null);
        }
        return of(code.substring(0, index), code.substring(index + 1));
    }

    /**
     * 文件来源编码，作为来源筛选值和 file_business_source 字典项的值
     *
     * @return {@link String} 有类型时为 模块:类型，否则只有模块
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public String code() {
        return StringUtils.isBlank(type) ? module : module + SEPARATOR + type;
    }
}
