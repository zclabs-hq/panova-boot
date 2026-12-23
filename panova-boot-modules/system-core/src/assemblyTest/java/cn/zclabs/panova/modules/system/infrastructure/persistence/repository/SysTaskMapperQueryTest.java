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

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import cn.zclabs.panova.modules.system.application.dto.task.SysTaskMineQueryDTO;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTaskDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTaskMapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.type.InstantTypeHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 用 H2 验证 {@link SysTaskMapper#selectOwnerFilteredPage} 的时间范围包含起点、不含终点
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class SysTaskMapperQueryTest {

    /**
     * 使用 H2 数据库的后台任务 Mapper
     */
    private static SysTaskMapper mapper;

    @BeforeAll
    static void initialize() throws Exception {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
            "jdbc:h2:mem:sys-task-query;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
            CREATE TABLE sys_task (
                id BIGINT PRIMARY KEY, type VARCHAR(64) NOT NULL, status VARCHAR(16) NOT NULL,
                business_module VARCHAR(32), business_type VARCHAR(64), business_id BIGINT, business_no VARCHAR(128),
                total INT NOT NULL DEFAULT 0, succeeded INT NOT NULL DEFAULT 0, failed INT NOT NULL DEFAULT 0,
                payload VARCHAR(4000) NOT NULL DEFAULT '{}', result VARCHAR(4000) NOT NULL DEFAULT '{}',
                result_file_id BIGINT, error_code VARCHAR(128),
                expires_at TIMESTAMP WITH TIME ZONE, started_at TIMESTAMP WITH TIME ZONE,
                heartbeat_at TIMESTAMP WITH TIME ZONE, finished_at TIMESTAMP WITH TIME ZONE,
                tenant_id BIGINT, created_at TIMESTAMP WITH TIME ZONE NOT NULL, created_by BIGINT,
                created_by_name VARCHAR(64), updated_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_by BIGINT,
                updated_by_name VARCHAR(64), version INT NOT NULL DEFAULT 0, deleted SMALLINT NOT NULL DEFAULT 0
            )
            """);
        jdbc.execute("""
            INSERT INTO sys_task (id, type, status, tenant_id, created_at, created_by, updated_at) VALUES
                (1, 'system:export', 'SUCCEEDED', 88, '2026-12-01 00:00:00+00', 10, '2026-12-01 00:00:00+00'),
                (2, 'system:export', 'SUCCEEDED', 88, '2026-12-01 23:59:59.999500+00', 10, '2026-12-01 23:59:59.999500+00'),
                (3, 'system:export', 'SUCCEEDED', 88, '2026-12-02 00:00:00+00', 10, '2026-12-02 00:00:00+00')
            """);

        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setConfiguration(configuration);
        factoryBean.setPlugins(interceptor);
        factoryBean.setTypeHandlers(new InstantTypeHandler());
        factoryBean.setMapperLocations(new ClassPathResource("mapper/system/SysTaskMapper.xml"));
        SqlSessionFactory factory = Objects.requireNonNull(factoryBean.getObject());
        @SuppressWarnings("resource")
        SqlSessionTemplate session = new SqlSessionTemplate(factory);
        mapper = session.getMapper(SysTaskMapper.class);
    }

    @Test
    void filtersCreatedAtAsHalfOpenAndIncludesLastSubMillisecondRecord() {
        SysTaskMineQueryDTO query = new SysTaskMineQueryDTO();
        query.setCreatedAt(List.of(
            Instant.parse("2026-12-01T00:00:00Z"),
            Instant.parse("2026-12-02T00:00:00Z")));

        IPage<SysTaskDO> page = mapper.selectOwnerFilteredPage(
            new Page<>(1, 20), 88L, 10L, null, query, null, SystemFileTypes.TASK_RESULT);

        // 保留起点的 id=1 和当天最后 1 毫秒内的 id=2，排除次日零点的 id=3
        assertThat(page.getRecords()).extracting(SysTaskDO::getId).containsExactly(2L, 1L);
    }

    @Test
    void supportsSingleSidedLowerBoundOnCreatedAt() {
        SysTaskMineQueryDTO query = new SysTaskMineQueryDTO();
        query.setCreatedAt(List.of(Instant.parse("2026-12-02T00:00:00Z")));

        IPage<SysTaskDO> page = mapper.selectOwnerFilteredPage(
            new Page<>(1, 20), 88L, 10L, null, query, null, SystemFileTypes.TASK_RESULT);

        assertThat(page.getRecords()).extracting(SysTaskDO::getId).containsExactly(3L);
    }
}
