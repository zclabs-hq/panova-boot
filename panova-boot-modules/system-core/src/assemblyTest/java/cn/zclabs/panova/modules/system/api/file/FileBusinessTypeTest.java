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

package cn.zclabs.panova.modules.system.api.file;

import cn.zclabs.panova.modules.sales.domain.enums.SalesOrderFileCategory;
import cn.zclabs.panova.modules.system.api.enums.FileRemovePolicy;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.api.file.spi.FileCategory;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 业务类型上登记附件类型的测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class FileBusinessTypeTest {

    @Test
    void categoriesKeepEnumOrderAndAreFoundBySavedName() {
        FileBusinessType type = FileBusinessType.of("sales", "order").withRemovePolicy(FileRemovePolicy.REMOVE)
            .withCategories(SalesOrderFileCategory.class);

        assertThat(type.categories()).containsExactly(SalesOrderFileCategory.values());
        assertThat(type.removePolicy()).isEqualTo(FileRemovePolicy.REMOVE);
        assertThat(type.findCategory("CONTRACT")).contains(SalesOrderFileCategory.CONTRACT);
        assertThat(type.findCategory("contract")).isEmpty();
        assertThat(type.findCategory(null)).isEmpty();
        assertThat(FileBusinessType.of("sales", "order").categories()).isEmpty();
        assertThat(type.categoryNameKey(SalesOrderFileCategory.IMPORT_DATA))
            .isEqualTo("file.category.sales.order.import-data");
    }

    @Test
    void categoryNamesLongerThanTheColumnAreRejected() {
        FileCategory tooLong = () -> "X".repeat(FileBusinessType.CATEGORY_MAX_LENGTH + 1);

        assertThatThrownBy(() -> new FileBusinessType("sales", "order", null, List.of(tooLong)))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
