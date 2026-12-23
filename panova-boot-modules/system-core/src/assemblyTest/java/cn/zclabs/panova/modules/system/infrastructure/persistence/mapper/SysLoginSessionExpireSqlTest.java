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

package cn.zclabs.panova.modules.system.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import cn.zclabs.panova.common.constants.Chars;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.ParameterMapping;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 过期更新必须再次核对 expired_at，并用 RETURNING 交回实际更新行
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
class SysLoginSessionExpireSqlTest {

    @Test
    void markExpiredReturningRechecksExpiryAndReturnsRows() throws Exception {
        var configuration = new MybatisConfiguration();
        var resource = new ClassPathResource("mapper/system/SysLoginSessionMapper.xml");
        try (var input = resource.getInputStream()) {
            new XMLMapperBuilder(input, configuration, resource.getPath(), configuration.getSqlFragments()).parse();
        }

        var statement = configuration.getMappedStatement(
            SysLoginSessionMapper.class.getName() + ".updateMarkExpiredReturning");
        var boundSql = statement.getBoundSql(Map.of("ids", List.of(23L, 29L)));
        assertThat(boundSql.getSql().replaceAll("\\s+", Chars.SPACE))
            .containsPattern("WHERE id IN \\( \\?\\s*,\\s*\\? \\) AND status = \\? AND expired_at < \\? RETURNING");
        assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getProperty)
            .endsWith("activeStatus", "now");
        assertThat(statement.isDirtySelect()).isTrue();
        assertThat(statement.isFlushCacheRequired()).isTrue();
        assertThat(statement.isUseCache()).isFalse();
    }
}
