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

package fixture.contractenum;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * ContractEnumRegistry 的测试夹具，放在 cn.zclabs.panova 之外，避免生产扫描和装配测试读到故意写错的枚举
 * 枚举值字段由 ContractEnumRegistry 通过反射读取
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@SuppressWarnings("unused")
public final class ContractEnumFixtures {

    /**
     * 只放夹具，不实例化
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private ContractEnumFixtures() {
    }

    /**
     * 打开字典，没有 code 字段时值取常量名；内部枚举的键带外层类名，推导为 contract_enum_fixtures_sample_level
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum(dict = true)
    public enum SampleLevel {
        /**
         * 低
         */
        LOW,
        /**
         * 高
         */
        HIGH
    }

    /**
     * Long 字段按字符串输出
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum(key = "sample_long", code = "id")
    public enum LongValue {
        /**
         * 第一个
         */
        FIRST(10L);

        /**
         * 值字段
         */
        private final long id;

        /**
         * 登记值
         *
         * @param id 值
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-31
         */
        LongValue(long id) {
            this.id = id;
        }
    }

    /**
     * Short 字段按数字输出
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum(key = "sample_short", code = "level")
    public enum ShortValue {
        /**
         * 第一个
         */
        FIRST((short) 3);

        /**
         * 值字段
         */
        private final Short level;

        /**
         * 登记值
         *
         * @param level 值
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-31
         */
        ShortValue(Short level) {
            this.level = level;
        }
    }

    /**
     * 注解指定的字段不存在
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum(code = "missing")
    public enum MissingField {
        /**
         * 唯一常量
         */
        ONLY
    }

    /**
     * 字段类型不支持
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum(code = "flag")
    public enum UnsupportedType {
        /**
         * 唯一常量
         */
        ONLY(true);

        /**
         * 布尔字段
         */
        private final boolean flag;

        /**
         * 登记值
         *
         * @param flag 值
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-31
         */
        UnsupportedType(boolean flag) {
            this.flag = flag;
        }
    }

    /**
     * 值为空
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum
    public enum NullValue {
        /**
         * 唯一常量
         */
        ONLY(null);

        /**
         * 值字段
         */
        private final String code;

        /**
         * 登记值
         *
         * @param code 值
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-31
         */
        NullValue(String code) {
            this.code = code;
        }
    }

    /**
     * 值重复
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum(code = "value")
    public enum DuplicateValue {
        /**
         * 第一个
         */
        FIRST(1),
        /**
         * 第二个，值与第一个相同
         */
        SECOND(1);

        /**
         * 值字段
         */
        private final int value;

        /**
         * 登记值
         *
         * @param value 值
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-31
         */
        DuplicateValue(int value) {
            this.value = value;
        }
    }

    /**
     * 值超过 64 个字符
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum
    public enum TooLongValue {
        /**
         * 唯一常量
         */
        ONLY("x".repeat(65));

        /**
         * 值字段
         */
        private final String code;

        /**
         * 登记值
         *
         * @param code 值
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-31
         */
        TooLongValue(String code) {
            this.code = code;
        }
    }

    /**
     * 枚举键含大写字母和连字符
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum(key = "Bad-Code")
    public enum BadKey {
        /**
         * 唯一常量
         */
        ONLY
    }

    /**
     * 与 {@link SampleLevel} 占用同一个枚举键
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum(key = "contract_enum_fixtures_sample_level")
    public enum DuplicateKey {
        /**
         * 唯一常量
         */
        ONLY
    }

    /**
     * 只导出给前端，不同步字典
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum
    public enum SampleMode {
        /**
         * 自动
         */
        AUTO
    }

    /**
     * 有 code 字段时不写注解参数也取它
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum
    public enum SampleCode {
        /**
         * 第一个
         */
        FIRST(7);

        /**
         * 值字段
         */
        private final int code;

        /**
         * 登记值
         *
         * @param code 值
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-31
         */
        SampleCode(int code) {
            this.code = code;
        }
    }

    /**
     * 注解标在普通类上
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @ContractEnum
    public static final class NotEnum {
    }
}
