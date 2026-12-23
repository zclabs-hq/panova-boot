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

import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimits;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.application.service.SysSettingValueService;
import cn.zclabs.panova.modules.system.domain.setting.TableFilterSetting;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 从设置中心取出高级筛选上限，给编译器使用
 * <p>
 * 由独立组件读取设置，避免表格视图服务与编译器形成构造器循环依赖
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Component
@RequiredArgsConstructor
public class SysTableFilterLimitProvider implements TableFilterLimitProvider {

    private final SysSettingValueService sysSettingValueService;

    private final SysSettingAssembler sysSettingAssembler;

    @Override
    public TableFilterLimits currentLimits() {
        TableFilterSetting policy = sysSettingValueService.getPlatformTableFilterSetting();
        return sysSettingAssembler.toLimits(policy);
    }
}
