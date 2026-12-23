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

import cn.zclabs.panova.modules.system.api.dict.dto.DictItemDTO;
import cn.zclabs.panova.modules.system.application.assembler.SysDictItemAssembler;
import cn.zclabs.panova.modules.system.domain.repository.SysDictItemRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.DictCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 按指定语言读取字典标签，缺少英文译文时显示默认中文标签
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class SysDictApiServiceLocaleTest {

    /** 字典应用服务 */
    private SysDictApiService service;

    @BeforeEach
    void setUp() {
        DictCache dictCache = mock(DictCache.class);
        when(dictCache.getByCode(eq("file_business_source"), any())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            Supplier<List<DictItemDTO>> loader = inv.getArgument(1);
            return loader.get();
        });

        DictItemDTO order = new DictItemDTO();
        order.setDictCode("file_business_source");
        order.setValue("sales:order");
        order.setLabel("销售订单");
        order.setExtra("{\"en-US\":\"Sales order\"}");

        DictItemDTO noEnglish = new DictItemDTO();
        noEnglish.setDictCode("file_business_source");
        noEnglish.setValue("system:custom");
        noEnglish.setLabel("自定义单据");
        noEnglish.setExtra("{}");

        SysDictItemAssembler assembler = mock(SysDictItemAssembler.class);
        SysDictItemRepository repository = mock(SysDictItemRepository.class);
        when(repository.findEnabledByCode("file_business_source")).thenReturn(List.of());

        service = new SysDictApiService(repository, assembler, dictCache) {
            @Override
            public List<DictItemDTO> listByCode(String dictCode) {
                return "file_business_source".equals(dictCode) ? List.of(order, noEnglish) : List.of();
            }
        };
    }

    @Test
    void returnsEnglishExtraForEnglishLocalesAndFallsBackToChineseLabel() {
        assertThat(service.getLabel("file_business_source", "sales:order", Locale.US)).isEqualTo("Sales order");
        assertThat(service.getLabel("file_business_source", "sales:order", Locale.ENGLISH)).isEqualTo("Sales order");
        assertThat(service.getLabel("file_business_source", "sales:order", Locale.SIMPLIFIED_CHINESE)).isEqualTo("销售订单");
        assertThat(service.getLabel("file_business_source", "system:custom", Locale.US)).isEqualTo("自定义单据");
        assertThat(service.getLabel("file_business_source", "missing", Locale.US)).isNull();
    }
}
