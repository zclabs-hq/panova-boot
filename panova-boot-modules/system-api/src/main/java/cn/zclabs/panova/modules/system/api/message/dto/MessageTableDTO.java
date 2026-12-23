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

package cn.zclabs.panova.modules.system.api.message.dto;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 表格变量的取值；邮件由消息中心生成固定样式的表格，纯文本渠道输出为多行文本
 * <p>
 * 单元格只接受结构化的值，按单元格类型格式化并转义，不接受业务拼好的 HTML
 *
 * @param headers 表头，可以是 i18n 键或直接显示的文字
 * @param rows    行数据，每行的单元格与表头一一对应；单元格可以为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageTableDTO(List<String> headers, List<List<Object>> rows) implements Serializable {

    @Serial
    private static final long serialVersionUID = -1561409784406016807L;

    /**
     * 复制为不可变列表，并检查每行的列数与表头一致
     *
     * @param headers 表头
     * @param rows    行数据
     */
    public MessageTableDTO {
        headers = List.copyOf(headers);
        List<List<Object>> copied = new ArrayList<>();
        for (List<Object> row : Objects.requireNonNull(rows, "rows")) {
            if (row == null || row.size() != headers.size()) {
                throw new IllegalArgumentException("表格每行的列数必须与表头一致");
            }
            copied.add(Collections.unmodifiableList(new ArrayList<>(row)));
        }
        rows = List.copyOf(copied);
    }

    /**
     * 创建表格
     *
     * @param headers 表头
     * @param rows    行数据
     * @return {@link MessageTableDTO} 表格
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static MessageTableDTO of(List<String> headers, List<List<Object>> rows) {
        return new MessageTableDTO(headers, rows);
    }
}
