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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.coderule.CodeRules;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.domain.valueobject.CodeSequenceKey;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysCodeSequenceMapper;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.stream.IntStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 计数维度键测试：排序、转义往返与长度上限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
class SysCodeSequenceRepositoryImplTest {

    @Test
    void batchReadKeepsWorkspaceRuleAndDimensionPairs() {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:seq_" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        JdbcTemplate jdbc = new JdbcTemplate(source);
        jdbc.execute("""
            CREATE TABLE sys_code_sequence (id BIGINT, tenant_id BIGINT, rule_code VARCHAR(64),
                period_value VARCHAR(16), dim_key VARCHAR(512), current_value BIGINT)
            """);
        jdbc.update("""
            INSERT INTO sys_code_sequence VALUES
              (1, 7, 'sales.order', '1', 'type=a', 10), (2, 7, 'sales.order', '2', 'type=b', 20),
              (3, 7, 'sales.order', '1', 'type=b', 30), (4, 8, 'sales.order', '2', 'type=b', 40),
              (5, 7, 'other', '2', 'type=b', 50), (6, NULL, 'sales.order', '', '', 60)
            """);
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setEnvironment(new Environment("batch", new JdbcTransactionFactory(), source));
        configuration.addMapper(SysCodeSequenceMapper.class);
        try (var session = new MybatisSqlSessionFactoryBuilder().build(configuration).openSession()) {
            var repository = new SysCodeSequenceRepositoryImpl(session.getMapper(SysCodeSequenceMapper.class));
            var keys = IntStream.rangeClosed(1, 500).mapToObj(i -> new CodeSequenceKey(7L, CodeRules.SALES_ORDER,
                String.valueOf(i), Map.of("type", i % 2 == 1 ? "a" : "b"))).toList();
            assertEquals(Map.of(keys.get(0), 10L, keys.get(1), 20L),
                repository.findCurrentValues(7L, CodeRules.SALES_ORDER, keys));
            var platform = new CodeSequenceKey(null, CodeRules.SALES_ORDER, "", Map.of());
            assertEquals(Map.of(platform, 60L), repository.findCurrentValues(null, CodeRules.SALES_ORDER, List.of(platform)));
        }
    }

    @Test
    void emptyDimensionsGiveEmptyKey() {
        assertEquals("", SysCodeSequenceRepositoryImpl.dimensionKey(Map.of()));
        assertEquals(Map.of(), SysCodeSequenceRepositoryImpl.parseDimensionKey(""));
    }

    @Test
    void keySortsDimensionsByCode() {
        Map<String, String> dimensions = new LinkedHashMap<>();
        dimensions.put("category", "B");
        dimensions.put(CodeVariables.BILL_TYPE, "SO");

        assertEquals("billType=SO;category=B", SysCodeSequenceRepositoryImpl.dimensionKey(dimensions));
    }

    @Test
    void specialCharactersAreEscaped() {
        Map<String, String> dimensions = Map.of("a", "x;y=z\\w");

        assertEquals("a=x\\;y\\=z\\\\w", SysCodeSequenceRepositoryImpl.dimensionKey(dimensions));
    }

    @Test
    void escapedKeyRoundTrips() {
        List<Map<String, String>> samples = List.of(
            Map.of("a", "x;y=z\\w"),
            Map.of("a", "\\", "b", ";", "c", "="),
            Map.of(CodeVariables.BILL_TYPE, "SO", "category", "A=1;B=2"),
            Map.of("a", "尾部反斜杠\\"));
        for (Map<String, String> sample : samples) {
            String key = SysCodeSequenceRepositoryImpl.dimensionKey(sample);

            assertEquals(sample, SysCodeSequenceRepositoryImpl.parseDimensionKey(key), key);
        }
    }

    @Test
    void keyOverLimitIsRejected() {
        Map<String, String> tooLong = Map.of("a", "x".repeat(SysCodeSequenceRepositoryImpl.MAX_DIMENSION_KEY_LENGTH));

        BizException exception = assertThrows(BizException.class,
            () -> SysCodeSequenceRepositoryImpl.checkedDimensionKey(CodeRules.SALES_ORDER, tooLong));

        assertEquals("code.rule.dimension.too-long", exception.getMessageKey());
    }

    @Test
    void keyAtLimitIsAccepted() {
        int valueLength = SysCodeSequenceRepositoryImpl.MAX_DIMENSION_KEY_LENGTH - "a=".length();
        Map<String, String> atLimit = Map.of("a", "x".repeat(valueLength));

        assertEquals(SysCodeSequenceRepositoryImpl.MAX_DIMENSION_KEY_LENGTH,
            SysCodeSequenceRepositoryImpl.checkedDimensionKey(CodeRules.SALES_ORDER, atLimit).length());
    }
}
