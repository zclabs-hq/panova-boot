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

package cn.zclabs.panova.plugins.ip.region.api;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.plugins.ip.region.api.dto.IpRegionDTO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 展示文本按固定顺序拼接并跳过空段；countryCode 不参与展示和空判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-24
 */
class IpRegionTest {

    @Test
    void displayJoinsNonBlankSegmentsInOrder() {
        assertEquals("中国|上海|上海|电信", new IpRegionDTO("中国", "CN", "上海", "上海", "电信").display());
        assertEquals("中国|电信", new IpRegionDTO("中国", null, " ", "", "电信").display());
        assertEquals("United States", new IpRegionDTO(" United States ", "US", null, null, null).display());
    }

    @Test
    void emptyIgnoresCountryCode() {
        assertTrue(IpRegionDTO.EMPTY.isEmpty());
        assertEquals(Chars.EMPTY, IpRegionDTO.EMPTY.display());
        assertTrue(new IpRegionDTO(null, "CN", null, null, null).isEmpty());
        assertFalse(new IpRegionDTO(null, null, null, "上海", null).isEmpty());
    }
}
