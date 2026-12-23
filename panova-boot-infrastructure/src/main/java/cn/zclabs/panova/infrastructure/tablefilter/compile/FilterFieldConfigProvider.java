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

package cn.zclabs.panova.infrastructure.tablefilter.compile;

import java.util.Map;

/**
 * 向编译器提供当前表格的生效字段配置
 * <p>
 * 业务模块按 tableKey 返回服务端目录中已开放的字段，编译器不直接读取配置表
 * 结果包含筛选字段和查询参数，并携带操作符、提交位置及必填规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
public interface FilterFieldConfigProvider {

    /**
     * 按表格读取当前开放的字段，供本次编译会话复用
     *
     * @param tableKey 表格标识
     * @return {@link Map} 字段标识到字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    Map<String, EffectiveFilterField> listFields(String tableKey);

}
