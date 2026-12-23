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

package cn.zclabs.panova.modules.log.controller.vo.history;

import java.io.Serial;
import java.io.Serializable;

/**
 * 同一次请求中其他数据的变更数量；只校验了本单据的读取权限，因此不返回取值
 *
 * @param tableName 物理表名
 * @param rowCount  变更的行数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public record LogOperationRelatedChangeVO(String tableName, long rowCount) implements Serializable {

    @Serial
    private static final long serialVersionUID = -7212609849095336651L;
}
