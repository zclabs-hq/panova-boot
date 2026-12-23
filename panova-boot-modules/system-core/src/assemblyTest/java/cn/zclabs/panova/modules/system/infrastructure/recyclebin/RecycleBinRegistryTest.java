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

package cn.zclabs.panova.modules.system.infrastructure.recyclebin;

import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRestoreCheckDTO;
import cn.zclabs.panova.modules.system.api.recyclebin.spi.RecycleBinHandler;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * 校验回收站处理器注册表的唯一性约束、工作区过滤，以及可选模块未装配时的处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class RecycleBinRegistryTest {

    @Test
    void rejectsDuplicateBizTypeOnStartup() {
        RecycleBinHandler first = stubHandler("sales.order", WorkspaceType.TENANT);
        RecycleBinHandler second = stubHandler("sales.order", WorkspaceType.TENANT);

        assertThatIllegalStateException()
            .isThrownBy(() -> new RecycleBinRegistry(List.of(first, second)))
            .withMessageContaining("sales.order");
    }

    @Test
    void rejectsBlankBizTypeOrMissingWorkspace() {
        RecycleBinHandler blank = stubHandler("  ", WorkspaceType.ALL);
        RecycleBinHandler noWorkspace = stubHandler("system.demo", null);

        assertThatIllegalStateException().isThrownBy(() -> new RecycleBinRegistry(List.of(blank)));
        assertThatIllegalStateException().isThrownBy(() -> new RecycleBinRegistry(List.of(noWorkspace)));
    }

    @Test
    void filtersByWorkspaceAndReturnsEmptyWhenOptionalModuleAbsent() {
        RecycleBinHandler announcement = stubHandler("system.announcement", WorkspaceType.ALL);
        RecycleBinHandler platformOnly = stubHandler("system.platform-only", WorkspaceType.PLATFORM);

        RecycleBinRegistry registry = new RecycleBinRegistry(List.of(platformOnly, announcement));

        assertThat(registry.find("system.announcement")).isPresent();
        assertThat(registry.find("sales.order")).isEmpty();
        assertThat(registry.listByWorkspace(WorkspaceType.PLATFORM))
            .extracting(RecycleBinHandler::bizType)
            .containsExactly("system.announcement", "system.platform-only");
        assertThat(registry.listByWorkspace(WorkspaceType.TENANT))
            .extracting(RecycleBinHandler::bizType)
            .containsExactly("system.announcement");
    }

    private static RecycleBinHandler stubHandler(String bizType, WorkspaceType workspaceType) {
        return new RecycleBinHandler() {
            @Override
            public String bizType() {
                return bizType;
            }

            @Override
            public String labelI18nKey() {
                return "test.label." + bizType;
            }

            @Override
            public WorkspaceType supportedWorkspace() {
                return workspaceType;
            }

            @Override
            public RecycleBinRestoreCheckDTO checkRestore(Long bizId) {
                return RecycleBinRestoreCheckDTO.ok();
            }

            @Override
            public void restore(Long bizId) {
            }

            @Override
            public void purge(Long bizId) {
            }
        };
    }
}
