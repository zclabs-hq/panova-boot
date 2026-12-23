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

package cn.zclabs.panova.modules.system.domain.entity;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 新建字典的默认排序：内置字典从 10000 起每个加 10，自有字典先 1 再取下一个 10 的倍数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
class SysDictTest {

    @Test
    void builtinSortStartsAt10000AndStepsBy10() {
        assertThat(SysDict.nextSort(true, null)).isEqualTo(10000);
        assertThat(SysDict.nextSort(true, 10200)).isEqualTo(10210);
    }

    @Test
    void ownSortStartsAt1ThenNextMultipleOf10() {
        assertThat(SysDict.nextSort(false, null)).isEqualTo(1);
        assertThat(SysDict.nextSort(false, 1)).isEqualTo(10);
        assertThat(SysDict.nextSort(false, 10)).isEqualTo(20);
        assertThat(SysDict.nextSort(false, 25)).isEqualTo(30);
    }
}
