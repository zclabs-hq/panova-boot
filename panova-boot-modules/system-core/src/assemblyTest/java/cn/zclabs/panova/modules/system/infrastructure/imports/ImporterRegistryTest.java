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

package cn.zclabs.panova.modules.system.infrastructure.imports;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportContext;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportPurpose;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportResult;
import cn.zclabs.panova.modules.system.api.imports.spi.Importer;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link ImporterRegistry} 单元测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@DisplayName("业务导入器注册表测试")
class ImporterRegistryTest {

    @Test
    @DisplayName("按业务模块和业务类型查找唯一的导入器及其支持的用途")
    void shouldRegisterAndLookupByBusinessAndPurpose() {
        ImportPurpose create = new ImportPurpose("order.create", "sales.order.import.create",
            ImportScope.LIST, List.of(FileFormat.XLSX), null);
        ImportPurpose attach = new ImportPurpose("order.attach", "sales.order.import.attach",
            ImportScope.RECORD, List.of(FileFormat.PDF), 3);

        Importer importer = stub("sales", "order", "sls:order:import", List.of(create, attach));
        ImporterRegistry registry = new ImporterRegistry(List.of(importer));

        assertThat(registry.find("sales", "order")).contains(importer);
        assertThat(registry.require("sales", "order")).isSameAs(importer);
        assertThat(registry.listPurposes("sales", "order")).containsExactly(create, attach);
        assertThat(registry.findPurpose("sales", "order", "order.attach")).contains(attach);
        assertThat(registry.findByPurpose("sales", "order", "order.create")).contains(importer);
        assertThat(registry.findByPurpose("sales", "order", "missing")).isEmpty();

        assertThatThrownBy(() -> registry.require("sales", "missing"))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "import.importer.invalid");
    }

    @Test
    @DisplayName("同一业务重复注册导入器或同一导入器重复声明用途时立即报错")
    void shouldRejectDuplicateBusinessOrDuplicatePurpose() {
        ImportPurpose first = new ImportPurpose("dup", "k1", ImportScope.LIST, List.of(FileFormat.XLSX), null);
        ImportPurpose second = new ImportPurpose("dup", "k2", ImportScope.LIST, List.of(FileFormat.CSV), null);

        Importer one = stub("sales", "order", "p1", List.of(first));
        Importer another = stub("sales", "order", "p2", List.of(second));

        assertThatThrownBy(() -> new ImporterRegistry(List.of(one, another)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("sales:order");

        Importer duplicatePurposes = stub("sales", "order", "p1", List.of(first, second));
        assertThatThrownBy(() -> new ImporterRegistry(List.of(duplicatePurposes)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("dup");
    }

    private Importer stub(String module, String type, String permission, List<ImportPurpose> purposes) {
        return new Importer() {
            @Override
            public String businessModule() {
                return module;
            }

            @Override
            public String businessType() {
                return type;
            }

            @Override
            public String importPermission() {
                return permission;
            }

            @Override
            public List<ImportPurpose> purposes() {
                return purposes;
            }

            @Override
            public ImportResult handle(ImportContext ctx, TaskProgress progress) {
                return ImportResult.ok(0);
            }
        };
    }
}
