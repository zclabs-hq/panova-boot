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
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantLineScopeHandler;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageDeliveryAssembler;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDeliveryDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageDeliveryMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 按业务键前缀把站内信记为已读：用真实 XML 和租户拦截器检查范围只到本人、本工作区、本场景和字面前缀；数据库为隔离 H2
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
class SysMessageInboxBizKeyReadSqlSessionTest {

    /** 测试工作区 */
    private static final Long TENANT = 10L;

    /** 审批事项的消息场景 */
    private static final String SCENE = "flow.matter.sales";

    /** 实例 1 的待办通知前缀 */
    private static final String PREFIX = "todo:1:";

    /** 本次办结待办的用户 */
    private static final Long USER = 7L;

    /** 之前已经打开过通知的用户 */
    private static final Long READER = 9L;

    /** 本次记为已读的时间 */
    private static final Instant READ_AT = Instant.parse("2026-11-04T08:00:00Z");

    /** 之前打开通知的时间 */
    private static final Instant FIRST_READ_AT = Instant.parse("2026-11-01T08:00:00Z");

    /** 隔离数据库会话 */
    private SqlSession session;

    /** 使用真实 Mapper 的仓储实现 */
    private SysMessageDeliveryRepositoryImpl repository;

    @BeforeEach
    void setup() throws Exception {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:message_read_%s;MODE=PostgreSQL;DB_CLOSE_DELAY=-1".formatted(UUID.randomUUID()));
        try (Connection connection = source.getConnection(); Statement sql = connection.createStatement()) {
            // 只建本查询用到的列，PostgreSQL 的 JSONB 检查约束在 H2 中无法执行
            sql.execute("""
                CREATE TABLE sys_message (id BIGINT PRIMARY KEY, scene_code VARCHAR(64) NOT NULL,
                    biz_key VARCHAR(192) NOT NULL, tenant_id BIGINT, deleted SMALLINT NOT NULL DEFAULT 0)
                """);
            sql.execute("""
                CREATE TABLE sys_message_delivery (id BIGINT PRIMARY KEY, message_id BIGINT NOT NULL,
                    source_type VARCHAR(16) NOT NULL, channel VARCHAR(16) NOT NULL, user_id BIGINT,
                    status VARCHAR(16) NOT NULL, read_at TIMESTAMP(6) WITH TIME ZONE, tenant_id BIGINT,
                    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP)
                """);
            sql.execute("""
                INSERT INTO sys_message (id, scene_code, biz_key, tenant_id, deleted) VALUES
                (100, 'flow.matter.sales', 'todo:1:11:todo', 10, 0),
                (101, 'flow.matter.sales', 'todo:1:12:timeout', 10, 0),
                (102, 'flow.matter.sales', 'todo:12:13:todo', 10, 0),
                (103, 'flow.matter.other', 'todo:1:14:todo', 10, 0),
                (104, 'flow.matter.sales', 'done:1:15:approved', 10, 0),
                (105, 'flow.matter.sales', 'todo:1:16:todo', 20, 0),
                (106, 'flow.matter.sales', 'todo:1:17:todo', 10, 1),
                (107, 'flow.matter.sales', 'todo:x_y%:18:todo', 10, 0),
                (108, 'flow.matter.sales', 'todo:xAyB:19:todo', 10, 0)
                """);
            sql.execute("""
                INSERT INTO sys_message_delivery (id, message_id, source_type, channel, user_id, status, tenant_id) VALUES
                (1, 100, 'BUSINESS', 'IN_APP', 7, 'SUCCEEDED', 10),
                (2, 100, 'BUSINESS', 'IN_APP', 8, 'SUCCEEDED', 10),
                (3, 100, 'BUSINESS', 'EMAIL', 7, 'SUCCEEDED', 10),
                (4, 101, 'BUSINESS', 'IN_APP', 7, 'PENDING', 10),
                (5, 102, 'BUSINESS', 'IN_APP', 7, 'SUCCEEDED', 10),
                (6, 103, 'BUSINESS', 'IN_APP', 7, 'SUCCEEDED', 10),
                (7, 104, 'BUSINESS', 'IN_APP', 7, 'SUCCEEDED', 10),
                (8, 105, 'BUSINESS', 'IN_APP', 7, 'SUCCEEDED', 20),
                (9, 106, 'BUSINESS', 'IN_APP', 7, 'SUCCEEDED', 10),
                (10, 101, 'BUSINESS', 'IN_APP', 9, 'SUCCEEDED', 10),
                (11, 107, 'BUSINESS', 'IN_APP', 7, 'SUCCEEDED', 10),
                (12, 108, 'BUSINESS', 'IN_APP', 7, 'SUCCEEDED', 10)
                """);
            sql.execute("UPDATE sys_message_delivery SET read_at = TIMESTAMP WITH TIME ZONE '2026-11-01 08:00:00+00' "
                + "WHERE id = 10");
        }

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setEnvironment(new Environment("message-read-test", new JdbcTransactionFactory(), source));
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), SysMessageDeliveryDO.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), SysMessageDO.class);

        TenantIgnoreTableRegistry ignoreTables = new TenantIgnoreTableRegistry(List.of());
        ignoreTables.afterSingletonsInstantiated();
        MybatisPlusInterceptor interceptors = new MybatisPlusInterceptor();
        interceptors.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineScopeHandler(ignoreTables)));
        configuration.addInterceptor(interceptors);
        try (InputStream xml = getClass().getResourceAsStream("/mapper/system/SysMessageDeliveryMapper.xml")) {
            new XMLMapperBuilder(xml, configuration, "mapper/system/SysMessageDeliveryMapper.xml",
                configuration.getSqlFragments()).parse();
        }

        session = new SqlSessionFactoryBuilder().build(configuration).openSession(true);
        repository = new SysMessageDeliveryRepositoryImpl(session.getMapper(SysMessageDeliveryMapper.class),
            mock(SysMessageMapper.class), mock(SysMessageDeliveryAssembler.class));
        WorkspaceTestSupport.enter(TENANT);
    }

    @AfterEach
    void clear() {
        if (session != null) {
            session.close();
        }
        UserContextHolder.clear();
    }

    @Test
    void onlyMatchingInAppRowsOfTheUserInTheSceneAndWorkspaceAreRead() throws SQLException {
        Set<Long> changed = repository.updateInboxReadByBizKeyPrefix(TENANT, List.of(USER), SCENE, PREFIX, READ_AT);

        assertThat(changed).containsExactly(USER);
        Map<Long, Instant> readTimes = readTimes();
        // 投递还没完成的站内信同样记为已读
        assertThat(readTimes).containsEntry(1L, READ_AT).containsEntry(4L, READ_AT);
        // 其他用户、邮件、其他实例、其他场景、非待办前缀、其他租户和已删除消息都不受影响
        for (long id : List.of(2L, 3L, 5L, 6L, 7L, 8L, 9L, 11L, 12L)) {
            assertThat(readTimes.get(id)).as("delivery %s", id).isNull();
        }
    }

    @Test
    void alreadyReadRowsKeepTheirFirstReadTime() throws SQLException {
        Set<Long> changed = repository.updateInboxReadByBizKeyPrefix(TENANT, List.of(READER), SCENE, PREFIX, READ_AT);

        assertThat(changed).isEmpty();
        assertThat(readTimes()).containsEntry(10L, FIRST_READ_AT);

        Set<Long> both = repository.updateInboxReadByBizKeyPrefix(TENANT, List.of(USER, READER), SCENE, PREFIX,
            READ_AT);
        assertThat(both).containsExactly(USER);
        assertThat(readTimes()).containsEntry(10L, FIRST_READ_AT).containsEntry(1L, READ_AT);
        assertThat(readTimes().get(2L)).isNull();
    }

    @Test
    void likeMetacharactersInPrefixMatchLiterally() throws SQLException {
        Set<Long> changed = repository.updateInboxReadByBizKeyPrefix(TENANT, List.of(USER), SCENE, "todo:x_y%:",
            READ_AT);

        assertThat(changed).containsExactly(USER);
        assertThat(readTimes()).containsEntry(11L, READ_AT);
        assertThat(readTimes().get(12L)).isNull();
        assertThat(readTimes().get(1L)).isNull();

        assertThat(repository.updateInboxReadByBizKeyPrefix(TENANT, List.of(USER), SCENE, "todo:%", READ_AT))
            .isEmpty();
    }

    @Test
    void platformWorkspaceDoesNotReachTenantRows() throws SQLException {
        WorkspaceTestSupport.enter(null);

        assertThat(repository.updateInboxReadByBizKeyPrefix(null, List.of(USER), SCENE, PREFIX, READ_AT)).isEmpty();
        assertThat(readTimes().get(1L)).isNull();
    }

    /**
     * 读取全部投递的已读时间
     *
     * @return {@link Map} 投递 ID 到已读时间，未读为空
     * @throws SQLException 查询失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private Map<Long, Instant> readTimes() throws SQLException {
        Map<Long, Instant> result = new HashMap<>();
        try (Statement sql = session.getConnection().createStatement();
             ResultSet rows = sql.executeQuery("SELECT id, read_at FROM sys_message_delivery")) {
            while (rows.next()) {
                Timestamp readAt = rows.getTimestamp("read_at");
                result.put(rows.getLong("id"), readAt == null ? null : readAt.toInstant());
            }
        }
        return result;
    }
}
