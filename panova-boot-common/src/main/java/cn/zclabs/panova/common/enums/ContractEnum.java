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

package cn.zclabs.panova.common.enums;

import java.lang.annotation.*;

/**
 * 导出前后端共享的枚举定义，前端开发时按它生成对应的 TS 枚举
 * <p>
 * 只在后端内部使用的枚举不加；{@link #dict()} 打开时另外绑定一个数据字典，启动时只补齐缺少的字典和字典项，
 * 文案、多语言和颜色仍在字典管理中维护，这些字典项的值不能在管理端修改、停用或删除
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ContractEnum {

    /**
     * 取值字段的默认名称
     */
    String DEFAULT_CODE = "code";

    /**
     * 枚举键，决定前端枚举名和类型名，启用字典同步时也是字典编码
     * <p>
     * 空时由类名推导：MenuType 推导为 menu_type，内部枚举带上外层类名，TableSort.Direction 推导为 table_sort_direction；
     * 名称不合适时改类名，不用它迁就旧名；只有推导结果确实不能用时才写，目前只有 job-bridge 插件为保留调度协议与前端字典编码在用
     *
     * @return {@link String} 枚举键
     */
    String key() default "";

    /**
     * 取值字段名，默认是 code；枚举没有 code 字段时取常量名；字段名不是 code 时才写，写了但字段不存在时启动失败
     *
     * @return {@link String} 枚举字段名
     */
    String code() default DEFAULT_CODE;

    /**
     * 是否同步到数据字典，前端要显示文案、徽标或下拉选项的枚举打开；只用于判断的枚举保持关闭
     *
     * @return {@code boolean} 同步时为 {@code true}
     */
    boolean dict() default false;
}
