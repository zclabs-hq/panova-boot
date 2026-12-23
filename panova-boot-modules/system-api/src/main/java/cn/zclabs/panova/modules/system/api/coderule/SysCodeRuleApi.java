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

package cn.zclabs.panova.modules.system.api.coderule;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 业务模块取号接口，规则编码见 {@link CodeRules}，变量编码见 {@link CodeVariables}
 * 取号独立提交，业务回滚不退号；同名变量优先使用调用方传值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
public interface SysCodeRuleApi {

    /**
     * 取一个号，规则只用文本、日期、流水号或内置变量
     *
     * @param ruleCode 规则编码，见 {@link CodeRules}
     * @return {@link String} 新编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    default String next(String ruleCode) {
        return next(ruleCode, Map.of(), null);
    }

    /**
     * 取一个号，传入变量
     *
     * @param ruleCode  规则编码
     * @param variables 变量取值，键为变量编码，可为空 Map
     * @return {@link String} 新编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    default String next(String ruleCode, Map<String, String> variables) {
        return next(ruleCode, variables, null);
    }

    /**
     * 取一个号，传入变量和业务日期
     *
     * @param ruleCode     规则编码
     * @param variables    变量取值，可为空 Map
     * @param businessDate 业务日期，为 {@code null} 时用当前日期
     * @return {@link String} 新编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    String next(String ruleCode, Map<String, String> variables, LocalDate businessDate);

    /**
     * 按传入顺序逐个取号，本批共用工作区的生效规则
     *
     * @param ruleCode 规则编码
     * @param rows     每行的变量取值
     * @return {@link List} 与各行一一对应的编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    default List<String> nextBatch(String ruleCode, List<Map<String, String>> rows) {
        return rows.stream().map(row -> next(ruleCode, row)).toList();
    }
}
