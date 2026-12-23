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

package cn.zclabs.panova.modules.system.api.imports;

import cn.zclabs.panova.modules.system.api.imports.dto.ImportErrorDTO;
import lombok.Getter;

import java.io.Serial;
import java.util.List;
import java.util.Objects;

/**
 * 导入器拒绝某行或整批数据时抛出的异常，可附带消息键和多条错误明细
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Getter
public class ImportRejectedException extends RuntimeException {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 7419283746501928374L;

    /**
     * 国际化消息键，可为空
     */
    private final String messageKey;

    /**
     * 国际化消息格式化参数
     */
    private final Object[] messageArgs;

    /**
     * 结构化错误明细列表
     */
    private final List<ImportErrorDTO> errors;

    /**
     * 复制传入的数组和列表，避免外部修改异常内容
     *
     * @param messageKey  消息键
     * @param messageArgs 消息参数
     * @param errors      结构化错误列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private ImportRejectedException(String messageKey, Object[] messageArgs, List<ImportErrorDTO> errors) {
        super(Objects.requireNonNullElse(messageKey, "import.row.invalid"));
        this.messageKey = messageKey;
        this.messageArgs = messageArgs == null ? new Object[0] : messageArgs.clone();
        this.errors = List.copyOf(Objects.requireNonNullElseGet(errors, List::of));
    }

    /**
     * 使用国际化消息键和参数创建导入拒绝异常
     *
     * @param messageKey  消息键
     * @param messageArgs 消息参数
     * @return {@link ImportRejectedException} 异常实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static ImportRejectedException ofKey(String messageKey, Object... messageArgs) {
        return new ImportRejectedException(messageKey, messageArgs, List.of());
    }

    /**
     * 使用结构化错误列表创建导入拒绝异常
     *
     * @param errors 错误明细列表
     * @return {@link ImportRejectedException} 异常实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static ImportRejectedException ofErrors(List<ImportErrorDTO> errors) {
        return new ImportRejectedException(null, new Object[0], errors);
    }

    /**
     * 同时指定消息键与结构化错误列表创建导入拒绝异常
     *
     * @param messageKey  消息键
     * @param errors      错误明细列表
     * @param messageArgs 消息参数
     * @return {@link ImportRejectedException} 异常实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static ImportRejectedException of(String messageKey, List<ImportErrorDTO> errors, Object... messageArgs) {
        return new ImportRejectedException(messageKey, messageArgs, errors);
    }

    /**
     * 返回消息参数数组副本
     *
     * @return {@link Object} 参数数组副本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public Object[] getMessageArgs() {
        return messageArgs.clone();
    }
}
