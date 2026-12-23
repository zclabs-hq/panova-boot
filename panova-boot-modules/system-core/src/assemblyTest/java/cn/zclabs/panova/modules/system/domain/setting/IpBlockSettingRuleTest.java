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

package cn.zclabs.panova.modules.system.domain.setting;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 前端输入备注时保留空格，首尾空白在规则构造时统一去掉
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
class IpBlockSettingRuleTest {

    @Test
    void remarkIsStrippedButKeepsInnerSpaces() {
        assertEquals("扫描 来源", new IpBlockSetting.Rule("203.0.113.7", "  扫描 来源  ").remark());
    }

    @Test
    void blankRemarkMeansNoRemark() {
        assertNull(new IpBlockSetting.Rule("203.0.113.7", "   ").remark());
    }
}
