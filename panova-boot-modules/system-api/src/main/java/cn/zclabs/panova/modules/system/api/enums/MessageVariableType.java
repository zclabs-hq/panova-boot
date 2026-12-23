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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 场景变量类型；业务代码传入原始值，消息中心按每个接收人的语言和时区格式化
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@ContractEnum(dict = true)
public enum MessageVariableType {

    /**
     * 文本，原样输出，超过最大长度时拒绝发送
     */
    STRING,

    /**
     * 数值，按语言加千分位
     */
    NUMBER,

    /**
     * 金额加币种，按币种和语言格式化
     */
    MONEY,

    /**
     * 日期，按语言格式化
     */
    DATE,

    /**
     * 时间点，按接收人时区和语言格式化
     */
    DATETIME,

    /**
     * 真假，按语言输出是或否
     */
    BOOLEAN,

    /**
     * 枚举值，场景声明 i18n 键前缀，按语言输出名称
     */
    ENUM,

    /**
     * 行数据，只能整体引用；邮件生成固定样式的表格，纯文本渠道渲染为多行文本
     */
    TABLE
}
