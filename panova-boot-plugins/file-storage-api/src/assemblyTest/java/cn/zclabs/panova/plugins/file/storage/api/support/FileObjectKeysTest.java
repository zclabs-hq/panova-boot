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

package cn.zclabs.panova.plugins.file.storage.api.support;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 路径段改用短路检查后仍拒绝越界、空段和控制字符
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
class FileObjectKeysTest {
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\u3000", "/absolute", "file/", "nested//file", "nested/./file", "nested/../file",
        "back\\slash", "control\nline"})
    void rejectsInvalidSegmentsAndBlankKeys(String key) {
        assertThatThrownBy(() -> FileObjectKeys.check(key)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void prefixIsOnlyAddedWhenProvidedAndUnicodeNamesRemainValid() {
        String key = "tenant/10/报告.csv";
        assertThat(FileObjectKeys.check(key)).isEqualTo(key);
        assertThat(FileObjectKeys.withPrefix(null, key)).isEqualTo(key);
        assertThat(FileObjectKeys.withPrefix("\u3000", key)).isEqualTo(key);
        assertThat(FileObjectKeys.withPrefix("panova", key)).isEqualTo("panova/" + key);
        assertThatThrownBy(() -> FileObjectKeys.check("x".repeat(513))).isInstanceOf(IllegalArgumentException.class);
    }
}
