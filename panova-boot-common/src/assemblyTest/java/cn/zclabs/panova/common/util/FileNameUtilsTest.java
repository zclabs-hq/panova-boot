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

package cn.zclabs.panova.common.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link FileNameUtils} 单元测试，覆盖去除路径、提取扩展名和清理文件名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class FileNameUtilsTest {

    @Test
    void extractsBaseNameAndLowercaseExtension() {
        assertThat(FileNameUtils.baseName(null)).isEmpty();
        assertThat(FileNameUtils.baseName("   ")).isEmpty();
        assertThat(FileNameUtils.baseName("/var/data/orders.xlsx")).isEqualTo("orders.xlsx");
        assertThat(FileNameUtils.baseName("C:\\uploads\\orders.CSV")).isEqualTo("orders.CSV");

        assertThat(FileNameUtils.extension("orders.XLSX")).isEqualTo("xlsx");
        assertThat(FileNameUtils.extension("/tmp/dir/a.b.csv")).isEqualTo("csv");
        assertThat(FileNameUtils.extension(".xlsx")).isEmpty();
        assertThat(FileNameUtils.extension("/dir/.gitignore")).isEmpty();
        assertThat(FileNameUtils.extension("noext")).isEmpty();
        assertThat(FileNameUtils.extension("trailing.")).isEmpty();
        assertThat(FileNameUtils.extension(null)).isEmpty();
    }

    @Test
    void stripsExtensionsAndSanitizesBaseName() {
        assertThat(FileNameUtils.stripExtension("orders.xlsx")).isEqualTo("orders");
        assertThat(FileNameUtils.stripExtension("/dir.v1/orders.xlsx")).isEqualTo("/dir.v1/orders");
        assertThat(FileNameUtils.stripExtension("dir.v1/noext")).isEqualTo("dir.v1/noext");
        assertThat(FileNameUtils.stripExtension(".hidden")).isEqualTo(".hidden");
        assertThat(FileNameUtils.stripExtension("  ")).isEmpty();

        assertThat(FileNameUtils.stripSuffix("export-pack.zip", ".zip")).isEqualTo("export-pack");
        assertThat(FileNameUtils.stripSuffix("export-pack.zip", ".pdf")).isEqualTo("export-pack.zip");
        assertThat(FileNameUtils.stripSuffix(null, ".zip")).isEmpty();

        assertThat(FileNameUtils.sanitizeBaseName("/tmp/Sales Orders.xlsx", "import"))
            .isEqualTo("Sales Orders");
        assertThat(FileNameUtils.sanitizeBaseName("/tmp/a<b>:c?.xlsx", "import"))
            .isEqualTo("a_b_c_");
        assertThat(FileNameUtils.sanitizeBaseName(".xlsx", "import")).isEqualTo(".xlsx");
        assertThat(FileNameUtils.sanitizeBaseName("/dir/", "import")).isEqualTo("import");
        assertThat(FileNameUtils.sanitizeBaseName("   ", "import")).isEqualTo("import");
    }
}
