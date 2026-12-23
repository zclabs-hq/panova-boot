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

package cn.zclabs.panova.modules.system.api.exports.spi;


import java.lang.annotation.*;

/**
 * 声明导出 VO 的字段可以用在导出模板里，以及填充时怎么转换值
 * <p>
 * 标在字段上，继承来的字段标在重写的 getter 上；模板编辑页的字段列表、保存时的占位符校验和导出填充都按它取字段；
 * 带 {@link #dict()} 时填字典名称，时间类型按发起人时区转换，文字沿用列表的脱敏规则；表头、列顺序和版式由模板决定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-26
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD})
public @interface ExportColumn {

    /**
     * 字典编码，填充时把值换成字典名称，找不到时保留原值
     *
     * @return {@link String} 字典编码，为空时不转换
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    String dict() default "";

    /**
     * 字段在模板编辑页的显示名称，可以是 i18n key
     *
     * @return {@link String} 显示名称，为空时只显示字段路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    String label() default "";
}
