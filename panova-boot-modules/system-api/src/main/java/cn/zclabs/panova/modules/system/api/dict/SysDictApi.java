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

package cn.zclabs.panova.modules.system.api.dict;

import cn.zclabs.panova.modules.system.api.dict.dto.DictItemDTO;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 其他模块查询字典时使用的接口，通过它读取字典而无需直接访问 {@code system-core} 中的数据库代码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
public interface SysDictApi {

    /**
     * 根据字典编码查询所有已启用的字典项，结果按排序值从小到大排列
     *
     * @param dictCode 字典编码，例如 {@code user_gender}
     * @return {@link List} 已启用的字典项；找不到字典或没有启用项时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<DictItemDTO> listByCode(String dictCode);

    /**
     * 根据字典编码和字典值查询对应的显示文字
     *
     * @param dictCode 字典编码
     * @param value    字典值
     * @return {@link String} 对应的显示文字；找不到时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    String getLabel(String dictCode, String value);

    /**
     * 查询所有已启用的字典项，并按字典编码分组；前端可以一次获取全部下拉选项
     *
     * @return {@link Map} 以字典编码为键、字典项列表为值；每组都按排序值从小到大排列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    Map<String, List<DictItemDTO>> listAll();

    /**
     * 按指定语言读取字典项的显示名称，缺少译文时使用默认名称
     *
     * @param dictCode 字典编码
     * @param value    字典值
     * @param locale   目标语言环境
     * @return {@link String} 本地化显示文字，找不到时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default String getLabel(String dictCode, String value, Locale locale) {
        return getLabel(dictCode, value);
    }
}
