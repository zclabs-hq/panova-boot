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

package cn.zclabs.panova.modules.system.infrastructure.task;

import cn.zclabs.panova.modules.system.api.task.spi.TaskHandler;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 处理器按类型登记，同一类型重复登记时启动失败
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
class TaskHandlerRegistryTest {

    /** 测试使用的任务类型 */
    private static final TaskType ZIP = new TaskType("demo", "zip");

    @Test
    void findsRegisteredHandlerByKey() {
        TaskHandler handler = () -> ZIP;
        TaskHandlerRegistry registry = new TaskHandlerRegistry(List.of(handler));

        assertThat(registry.find("demo:zip")).containsSame(handler);
        assertThat(registry.require(ZIP)).isSameAs(handler);
        assertThat(registry.find("demo:other")).isEmpty();
        assertThatThrownBy(() -> registry.require(new TaskType("demo", "other")))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void duplicateTypeFailsStartup() {
        TaskHandler first = () -> ZIP;
        TaskHandler second = () -> ZIP;

        assertThatThrownBy(() -> new TaskHandlerRegistry(List.of(first, second)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("demo:zip");
    }
}
