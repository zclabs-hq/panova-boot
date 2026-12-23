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

package cn.zclabs.panova.modules.sales.infrastructure.customfield;

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.domain.constants.SalesTableKeys;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.system.api.customfield.spi.CustomFieldEntityProvider;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 注册销售订单的自定义字段，防止新字段沿用历史订单中的字段键
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Component
@RequiredArgsConstructor
public class SalesOrderCustomFieldEntityProvider implements CustomFieldEntityProvider {

    private final ObjectProvider<SalesOrderRepository> salesOrderRepositoryProvider;

    @Override
    public String entityCode() {
        return SalesDataResources.ORDER;
    }

    @Override
    public String labelKey() {
        return "data-resource.sales.order";
    }

    @Override
    public String tableKey() {
        return SalesTableKeys.ORDER;
    }

    @Override
    public boolean hasStoredFieldValue(String fieldKey) {
        if (StringUtils.isBlank(fieldKey)) {
            return false;
        }
        Long tenantId = WorkspaceContextGuard.assertTenant();
        // 仓储依赖筛选目录，等目录注册完成后再取仓储
        SalesOrderRepository repository = salesOrderRepositoryProvider.getObject();
        // 当前用户看不到的订单也可能保存旧值，检查范围覆盖本租户全部订单
        return DataScopeContextHolder.callUnscoped(() -> repository.existsExtFieldKey(tenantId, fieldKey));
    }
}
