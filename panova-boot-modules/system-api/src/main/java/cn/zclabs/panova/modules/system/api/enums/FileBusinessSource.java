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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.ContractEnum;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import lombok.Getter;

/**
 * 文件来源，即各模块登记的文件业务类型，对应 file_business_source 字典
 * <p>
 * 模块的 {@link FileBusinessType} 常量由这里构造，来源编码只在这里写一次
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Getter
@ContractEnum(dict = true)
public enum FileBusinessSource {

    /**
     * 销售订单附件
     */
    SALES_ORDER("sales", "order"),

    /**
     * 后台任务的结果文件
     */
    SYSTEM_TASK("system", "task"),

    /**
     * 单据模板的文件
     */
    SYSTEM_TEMPLATE("system", "template"),

    /**
     * 公告附件
     */
    SYSTEM_ANNOUNCEMENT("system", "announcement"),

    /**
     * 邮件页眉 Logo
     */
    SYSTEM_MESSAGE_EMAIL_LOGO("system", "message-email-logo"),

    /**
     * 用户手写签名
     */
    SYSTEM_SIGNATURE("system", "signature");

    /**
     * 业务模块，例如 sales
     */
    private final String module;

    /**
     * 模块内的业务类型，例如 order
     */
    private final String type;

    /**
     * 来源编码，格式为 模块:类型，与 {@link FileBusinessType#code()} 一致
     */
    private final String code;

    /**
     * 登记模块和类型，并拼出来源编码
     *
     * @param module 业务模块
     * @param type   模块内的业务类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    FileBusinessSource(String module, String type) {
        this.module = module;
        this.type = type;
        this.code = module + Chars.COLON + type;
    }
}
