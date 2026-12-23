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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.modules.system.api.coderule.CodeRules;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.api.enums.CodeResetCycle;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.enums.CodeDateFormat;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysCodeRuleDO;
import cn.zclabs.panova.modules.system.support.SysCodeRuleBuilder;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 规则转换测试，覆盖 JSON 往返、枚举识别、租户行置空，以及迁移脚本中的种子规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
class SysCodeRuleAssemblerTest {

    /**
     * 平台编码规则所在的初始数据迁移脚本路径
     */
    private static final List<Path> MIGRATIONS = List.of(
        Path.of("src", "main", "resources", "db", "migration", "V1.0.0_2__seed_data.sql"),
        Path.of("..", "panova-boot-modules", "sales-core", "src", "main", "resources",
            "db", "module-migration", "sales", "V1.0.0_2__seed_sales_data.sql"));

    /**
     * 被测转换器
     */
    private final SysCodeRuleAssembler assembler = new SysCodeRuleAssemblerImpl();

    @Test
    void roundTripsAPlatformRuleThroughTheDataObject() {
        SysCodeRule rule = SysCodeRuleBuilder.rule().text("PO-").variable(CodeVariables.BILL_TYPE, 2)
            .mapping("category", Map.of("A", "SO")).date(CodeDateFormat.YYMM).sequence(5, 10, 5, false)
            .resetCycle(CodeResetCycle.MONTH).sequenceDimensions(CodeVariables.BILL_TYPE).build();

        SysCodeRuleDO dataObject = assembler.toDO(rule);
        SysCodeRule restored = assembler.toEntity(dataObject);

        assertEquals(rule.getSegments(), restored.getSegments());
        assertEquals(rule.getVariables(), restored.getVariables());
        assertEquals(rule.getSequenceDimensions(), restored.getSequenceDimensions());
        assertEquals(rule.getResetCycle(), restored.getResetCycle());
        assertEquals(rule.getDateSource(), restored.getDateSource());
        assertEquals(rule.getOverflowPolicy(), restored.getOverflowPolicy());
        assertEquals(rule.getMaxLength(), restored.getMaxLength());
        assertEquals("MONTH", dataObject.getResetCycle());
    }

    @Test
    void tenantRowKeepsNoNameLengthOrVariables() {
        SysCodeRule tenant = SysCodeRuleBuilder.rule().tenantId(7L).text("A").sequence(3).build();
        tenant.setRuleName("code.rule.sales.order");
        tenant.setMaxLength(32);
        tenant.setVariables(List.of(new SysCodeRule.Variable(CodeVariables.BILL_TYPE, "code.var.bill-type")));

        SysCodeRuleDO dataObject = assembler.toDO(tenant);

        assertNull(dataObject.getRuleName());
        assertNull(dataObject.getMaxLength());
        assertNull(dataObject.getVariables());
    }

    @Test
    void theSalesOrderSeedIsValidAndRendersTheDocumentedNumber() throws IOException {
        SysCodeRule rule = seedRule(CodeRules.SALES_ORDER, "DAY", 32, new SysCodeRule.Variable(CodeVariables.BILL_TYPE, "code.var.bill-type"));

        assertDoesNotThrow(rule::validate);
        assertEquals("SO202610110421", rule.render(LocalDate.of(2026, 10, 11), Map.of(), 421));
    }

    @Test
    void theAnnouncementSeedIsValidAndRendersTheDocumentedNumber() throws IOException {
        SysCodeRule rule = seedRule(CodeRules.SYSTEM_ANNOUNCEMENT, "YEAR", 64,
            new SysCodeRule.Variable("category", "code.var.category"));

        assertDoesNotThrow(rule::validate);
        assertEquals("〔2026〕12号", rule.render(LocalDate.of(2026, 10, 11), Map.of(), 12));
    }

    private SysCodeRule seedRule(String ruleCode, String resetCycle, int maxLength, SysCodeRule.Variable variable)
        throws IOException {
        StringBuilder sql = new StringBuilder();
        for (Path migration : MIGRATIONS) {
            sql.append(Files.readString(migration)).append('\n');
        }
        Matcher matcher = Pattern.compile("'%s',[^\\[]*?'\\[[^\\]]*\\]'::jsonb,\\s*'(\\[.*?\\])'::jsonb"
            .formatted(Pattern.quote(ruleCode)), Pattern.DOTALL).matcher(sql);
        assertTrue(matcher.find(), "seed rule not found: %s".formatted(ruleCode));
        SysCodeRuleDO dataObject = new SysCodeRuleDO();
        dataObject.setRuleCode(ruleCode);
        dataObject.setSegments(matcher.group(1));
        dataObject.setResetCycle(resetCycle);
        dataObject.setSequenceDimensions("[]");
        dataObject.setDateSource("CURRENT_DATE");
        dataObject.setOverflowPolicy("EXPAND");
        dataObject.setRuleName(ruleCode);
        dataObject.setMaxLength(maxLength);
        SysCodeRule rule = assembler.toEntity(dataObject);
        rule.setVariables(List.of(variable));
        return rule;
    }
}
