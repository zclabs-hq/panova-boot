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

package cn.zclabs.panova.bootstrap.migration;

import java.util.List;

/**
 * 各模块测试 SQL 同目录的 expected.json，独立于生产迁移描述，避免漏脚本时测试也跟着漏检
 *
 * @param module            模块编码
 * @param order             迁移顺序
 * @param testScripts       测试库实际执行的脚本顺序
 * @param productionScripts 生产脚本清单
 * @param tables            业务表
 * @param codeRules         编号规则
 * @param messageTemplates  消息模板
 * @param dicts             字典编码
 * @param dictItems         字典项
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-19
 */
record ModuleMigrationSpec(String module, int order, List<String> testScripts, List<String> productionScripts,
                           List<String> tables, List<String> codeRules, List<String> messageTemplates,
                           List<String> dicts, List<DictItemExpectation> dictItems) {

    /**
     * 预期的字典项键值
     *
     * @param dictCode 字典编码
     * @param value    字典项值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    record DictItemExpectation(String dictCode, String value) {
    }
}
