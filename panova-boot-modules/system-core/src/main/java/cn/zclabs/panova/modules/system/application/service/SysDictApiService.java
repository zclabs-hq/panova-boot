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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.dict.dto.DictItemDTO;
import cn.zclabs.panova.modules.system.application.assembler.SysDictItemAssembler;
import cn.zclabs.panova.modules.system.controller.vo.dict.item.SysDictItemVO;
import cn.zclabs.panova.modules.system.domain.repository.SysDictItemRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.DictCache;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 字典应用服务，对外实现 {@link SysDictApi}，对内提供缓存加速
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Service
@RequiredArgsConstructor
public class SysDictApiService implements SysDictApi {

    private final SysDictItemRepository sysDictItemRepository;

    private final SysDictItemAssembler sysDictItemAssembler;

    private final DictCache dictCache;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public List<DictItemDTO> listByCode(String dictCode) {
        if (StringUtils.isBlank(dictCode)) {
            return List.of();
        }
        return dictCache.getByCode(dictCode, () -> sysDictItemRepository.findEnabledByCode(dictCode).stream()
            .map(sysDictItemAssembler::toApiDto).toList());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public String getLabel(String dictCode, String value) {
        if (StringUtils.isAnyBlank(dictCode, value)) {
            return null;
        }
        return listByCode(dictCode).stream().filter(item -> value.equals(item.getValue()))
            .map(DictItemDTO::getLabel)
            .findFirst().orElse(null);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public String getLabel(String dictCode, String value, Locale locale) {
        if (StringUtils.isAnyBlank(dictCode, value)) {
            return null;
        }
        DictItemDTO matched = listByCode(dictCode).stream()
            .filter(item -> value.equals(item.getValue()))
            .findFirst()
            .orElse(null);
        if (matched == null) {
            return null;
        }
        if (LocaleUtils.isEnglish(locale) && StringUtils.isNotBlank(matched.getExtra())) {
            Object english = JsonUtils.toObjectMap(matched.getExtra()).get(LocaleUtils.EN_US_TAG);
            if (english instanceof String text && StringUtils.isNotBlank(text)) {
                return text;
            }
        }
        return matched.getLabel();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public Map<String, List<DictItemDTO>> listAll() {
        return dictCache.getAll(this::loadAllGroupedByCode);
    }

    /**
     * 查询全部启用字典项，按字典编码分组，并保持数据库返回的排序
     *
     * @return {@link Map} key=dictCode，value=字典项列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private Map<String, List<DictItemDTO>> loadAllGroupedByCode() {
        List<SysDictItemVO> items = sysDictItemRepository.findAllEnabled();
        if (items.isEmpty()) {
            return Map.of();
        }
        // 按 dictCode 分组，用 LinkedHashMap 保持查询顺序，并把每项转换成提供给其他模块的 DTO
        return items.stream()
            .collect(Collectors.groupingBy(SysDictItemVO::getDictCode, LinkedHashMap::new,
                Collectors.mapping(sysDictItemAssembler::toApiDto, Collectors.toList())));
    }
}
