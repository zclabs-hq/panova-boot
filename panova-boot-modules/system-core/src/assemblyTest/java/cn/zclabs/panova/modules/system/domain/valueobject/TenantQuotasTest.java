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

package cn.zclabs.panova.modules.system.domain.valueobject;

import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.modules.system.api.enums.TenantQuotaType;
import cn.zclabs.panova.modules.system.application.assembler.TenantQuotasJson;
import cn.zclabs.panova.modules.system.controller.SysContractEnumController;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;
import tools.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 配额继承、容量边界，以及请求严格校验、库中数据容错读取
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
class TenantQuotasTest {

    /** 用作示例的配额种类 */
    private static final TenantQuotaType MEMBER = TenantQuotaType.MEMBER_COUNT;

    @Test
    void zeroOverridesPlanAndNegativeOneIsUnlimited() {
        TenantQuotas plan = new TenantQuotas(Map.of(MEMBER, 20L));
        assertThat(TenantQuotas.empty().limitOf(MEMBER, plan)).isEqualTo(20);
        assertThat(new TenantQuotas(Map.of(MEMBER, 0L)).limitOf(MEMBER, plan)).isZero();
        assertThat(new TenantQuotas(Map.of(MEMBER, -1L)).limitOf(MEMBER, plan)).isEqualTo(-1);
        assertThat(TenantQuotas.empty().limitOf(MEMBER, TenantQuotas.empty())).isEqualTo(-1);
        assertThat(TenantQuotas.empty().limitOf(MEMBER, null)).isEqualTo(-1);
    }

    @Test
    void rejectsNullFractionStringUnknownAndOutOfRangeValuesInRequest() {
        for (String value : new String[]{"null", "1.5", "1.0", "\"20\"", "-2", "9223372036854775808", "true"}) {
            JsonNode node = JsonUtils.fromJson("{\"member.count\":%s}".formatted(value), JsonNode.class);
            assertThatThrownBy(() -> TenantQuotasJson.parseRequest(node)).isInstanceOf(BizException.class);
        }
        assertThatThrownBy(() -> TenantQuotasJson.parseRequest(JsonUtils.fromJson("{\"not.registered\":10}", JsonNode.class)))
            .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> TenantQuotasJson.parseRequest(null)).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> TenantQuotasJson.parseRequest(JsonUtils.fromJson("[]", JsonNode.class)))
            .isInstanceOf(BizException.class);
        assertThat(TenantQuotasJson.parseRequest(JsonUtils.fromJson("{\"member.count\":10737418240}", JsonNode.class))
            .limitOf(MEMBER, null)).isEqualTo(10737418240L);
    }

    @Test
    void storedValuesAreReadLenientlyAndInvalidItemsFallBackToInheritance() {
        assertThat(TenantQuotasJson.parseStored(null).values()).isEmpty();
        assertThat(TenantQuotasJson.parseStored("").values()).isEmpty();
        assertThat(TenantQuotasJson.parseStored("[]").values()).isEmpty();
        assertThat(TenantQuotasJson.parseStored("{\"not.registered\":10}").values()).isEmpty();
        TenantQuotas dirty = TenantQuotasJson.parseStored("{\"member.count\":1.5}");
        assertThat(dirty.has(MEMBER)).isFalse();
        assertThat(dirty.limitOf(MEMBER, new TenantQuotas(Map.of(MEMBER, 20L)))).isEqualTo(20);
    }

    @Test
    void outputKeepsNumbersAndRoundTrips() {
        TenantQuotas quotas = new TenantQuotas(Map.of(MEMBER, 20L, TenantQuotaType.FILE_STORAGE_BYTES, 10737418240L));
        JsonNode node = TenantQuotasJson.toNode(quotas);
        assertThat(node.get("member.count").isNumber()).isTrue();
        assertThat(node.get("file.storage-bytes").longValue()).isEqualTo(10737418240L);
        assertThat(TenantQuotasJson.parseStored(TenantQuotasJson.toJson(quotas))).isEqualTo(quotas);
    }

    @Test
    void checksCapacityWithoutOverflow() {
        assertThat(TenantQuotas.permits(10, 9, 1)).isTrue();
        assertThat(TenantQuotas.permits(10, 9, 2)).isFalse();
        assertThat(TenantQuotas.permits(0, 0, 1)).isFalse();
        assertThat(TenantQuotas.permits(-1, 100, 300)).isTrue();
        assertThat(TenantQuotas.permits(-1, Long.MAX_VALUE, 1)).isFalse();
        assertThat(TenantQuotas.permits(10, 11, 1)).isFalse();
    }

    @Test
    void exposesImplementedQuotaAndMessageContracts() throws Exception {
        var contract = new SysContractEnumController(new CapabilityRegistry(
            new StaticApplicationContext())).list().data();
        assertThat(contract).anySatisfy(definition -> {
            assertThat(definition.getKey()).isEqualTo("tenant_quota_type");
            assertThat(definition.getItems()).hasSize(4);
        });
        assertThat(contract).anySatisfy(definition -> {
            assertThat(definition.getKey()).isEqualTo("message_delivery_status");
            assertThat(JsonUtils.toJson(definition.getItems())).doesNotContain("UNKNOWN");
        });
        String output = System.getenv("PANOVA_CONTRACT_EXPORT");
        if (output != null) {
            Files.writeString(Path.of(output), JsonUtils.toJson(contract));
        }
    }
}
