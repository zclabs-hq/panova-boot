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

package cn.zclabs.panova.modules.system.api.task;

import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 任务类型键与名称词条的格式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
class TaskTypeTest {

    @Test
    void keyAndNameKeyFollowModuleAndCode() {
        TaskType type = new TaskType("system", "file-zip");

        assertThat(type.key()).isEqualTo("system:file-zip");
        assertThat(type.nameKey()).isEqualTo("task.type.system.file-zip");
        assertThat(TaskType.parse("system:file-zip")).isEqualTo(type);
    }

    @Test
    void rejectsBlankPartsSeparatorsAndMalformedKeys() {
        assertThatThrownBy(() -> new TaskType("system", " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TaskType("sys:tem", "zip")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TaskType.parse("system")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TaskType.parse(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
