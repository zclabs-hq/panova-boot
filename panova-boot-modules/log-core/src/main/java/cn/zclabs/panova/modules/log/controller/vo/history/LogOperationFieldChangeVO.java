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
 * 一次修改中的单个字段，取自数据变更记录
 *
 * @param field         驼峰属性名，由列名转换
 * @param valueType     值的 JSON 类型，如 string、number、boolean、null
 * @param before        修改前的值；脱敏字段不返回
 * @param after         修改后的值；脱敏字段不返回
 * @param beforePresent 修改前是否有整行快照，新增时为 false
 * @param afterPresent  修改后是否有整行快照，删除时为 false
 * @param masked        是否为只记录发生变化、不保存取值的脱敏字段
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public record LogOperationFieldChangeVO(String field, String valueType, Object before, Object after,
                                        Boolean beforePresent, Boolean afterPresent,
                                        Boolean masked) implements Serializable {

    @Serial
    private static final long serialVersionUID = -1012763559319228732L;
}
