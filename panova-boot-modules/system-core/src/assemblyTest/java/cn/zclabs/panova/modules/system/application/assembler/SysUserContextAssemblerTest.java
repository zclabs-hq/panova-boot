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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.modules.system.controller.vo.setting.SysExcelSettingVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingViewVO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 验证用户上下文包含会话所需的系统设置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
class SysUserContextAssemblerTest {

    /**
     * 用户上下文转换器
     */
    private final SysUserContextAssembler assembler = new SysUserContextAssemblerImpl();

    @Test
    void runtimeSettingsCarryTheTaskPanelDays() {
        SysSettingViewVO view = SysSettingViewVO.builder()
            .excelPolicy(new SysExcelSettingVO(10_000, 1_000, 500, 2_000, 2, 45))
            .build();

        assertEquals(45, assembler.toRuntimeSettings(view).taskListDays());
        assertEquals(10_000, assembler.toRuntimeSettings(view).maxExportDocuments());
    }
}
