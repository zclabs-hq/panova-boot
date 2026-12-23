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

package cn.zclabs.panova.modules.system.infrastructure.tablefilter;

import cn.zclabs.panova.infrastructure.tablefilter.compile.EffectiveFilterField;
import cn.zclabs.panova.infrastructure.tablefilter.compile.FilterFieldConfigProvider;
import cn.zclabs.panova.modules.system.application.service.SysTableFilterFieldService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 从库里读出当前能用来编译的字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Component
@RequiredArgsConstructor
public class SysFilterFieldConfigProvider implements FilterFieldConfigProvider {

    private final SysTableFilterFieldService sysTableFilterFieldService;

    @Override
    public Map<String, EffectiveFilterField> listFields(String tableKey) {
        return sysTableFilterFieldService.listCompilableFields(tableKey);
    }

}
