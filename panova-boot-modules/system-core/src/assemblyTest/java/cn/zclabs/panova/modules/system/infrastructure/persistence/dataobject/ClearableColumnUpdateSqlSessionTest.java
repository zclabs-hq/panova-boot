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

package cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysDictItemMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysDictMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageChannelMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageSceneMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTenantMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 编辑表单清空可选字段后按主键更新，这些字段写入 NULL，其余字段仍按非空才更新
 * 默认策略会跳过空值，库里留着旧值，界面却提示保存成功
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class ClearableColumnUpdateSqlSessionTest {

    /**
     * BaseDO 的公共列，按主键更新时审计列不论是否为空都会写入
     */
    private static final String BASE_COLUMNS = """
        tenant_id BIGINT,
        created_at TIMESTAMP,
        created_by BIGINT,
        created_by_name VARCHAR(64),
        updated_at TIMESTAMP,
        updated_by BIGINT,
        updated_by_name VARCHAR(64),
        version INT NOT NULL DEFAULT 0,
        deleted SMALLINT NOT NULL DEFAULT 0
        """;

    /**
     * 执行按主键更新的 SQL 会话
     */
    private SqlSession sqlSession;

    /**
     * 建表和核对数据库写入结果的 H2 数据源
     */
    private JdbcDataSource dataSource;

    /**
     * 建表并写入带旧值的记录，按线上方式注册乐观锁和各表映射
     *
     * @throws Exception 建表或写入失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @BeforeEach
    void setUp() throws Exception {
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:clearable_column_" + UuidUtils.compactUuid()
            + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE sys_tenant (id BIGINT PRIMARY KEY, name VARCHAR(64), full_name VARCHAR(128),
                    code VARCHAR(64), description VARCHAR(256), status SMALLINT, owner_user_id BIGINT,
                    plan_id BIGINT, quota_overrides VARCHAR(1024), expired_date DATE, file_storage_code VARCHAR(64),
                """ + BASE_COLUMNS + ")");
            statement.execute("""
                CREATE TABLE sys_dict (id BIGINT PRIMARY KEY, name VARCHAR(64), code VARCHAR(64),
                    description VARCHAR(256), builtin SMALLINT, sort INT, status SMALLINT,
                """ + BASE_COLUMNS + ")");
            statement.execute("""
                CREATE TABLE sys_dict_item (id BIGINT PRIMARY KEY, dict_id BIGINT, dict_code VARCHAR(64),
                    label VARCHAR(64), value VARCHAR(64), description VARCHAR(256), extra VARCHAR(1024),
                    builtin SMALLINT, sort INT, status SMALLINT,
                """ + BASE_COLUMNS + ")");
            statement.execute("""
                CREATE TABLE sys_message_channel (id BIGINT PRIMARY KEY, code VARCHAR(64), name VARCHAR(64),
                    channel_type VARCHAR(32), provider VARCHAR(64), config VARCHAR(1024), secret_config VARCHAR(1024),
                    is_default SMALLINT, rate_limit INT, status SMALLINT, remark VARCHAR(256),
                """ + BASE_COLUMNS + ")");
            statement.execute("""
                CREATE TABLE sys_message_scene (id BIGINT PRIMARY KEY, scene_code VARCHAR(64), name VARCHAR(64),
                    status SMALLINT, channels VARCHAR(1024), receiver_rules VARCHAR(1024), retry_policy VARCHAR(1024),
                    template_codes VARCHAR(1024), default_template_code VARCHAR(64), remark VARCHAR(256),
                """ + BASE_COLUMNS + ")");
            statement.execute("""
                INSERT INTO sys_tenant (id, name, code, description, status, owner_user_id, plan_id, expired_date,
                    file_storage_code)
                VALUES (1, '旧名称', 'T-1', '旧描述', 1, 9, 99, DATE '2027-01-01', 'oss')
                """);
            statement.execute("""
                INSERT INTO sys_dict (id, name, code, description, builtin, sort, status)
                VALUES (1, '旧字典', 'gender', '旧描述', 0, 1, 1)
                """);
            statement.execute("""
                INSERT INTO sys_dict_item (id, dict_id, dict_code, label, value, description, extra, builtin, sort, status)
                VALUES (1, 1, 'gender', '旧标签', '1', '旧描述', '{"color":"red"}', 0, 1, 1)
                """);
            statement.execute("""
                INSERT INTO sys_message_channel (id, code, name, channel_type, provider, config, is_default,
                    rate_limit, status)
                VALUES (1, 'smtp-main', '旧账号', 'EMAIL', 'smtp', '{"host":"mail"}', 0, 60, 1)
                """);
            statement.execute("""
                INSERT INTO sys_message_scene (id, scene_code, name, status, channels, template_codes,
                    default_template_code, remark)
                VALUES (1, 'sales.order.approved', '旧场景', 1, '[]', '["sales.order.brief"]', 'sales.order.brief', '旧备注')
                """);
        }

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        configuration.addInterceptor(interceptor);
        configuration.setEnvironment(new Environment("test", new JdbcTransactionFactory(), dataSource));
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, SysTenantDO.class);
        TableInfoHelper.initTableInfo(assistant, SysDictDO.class);
        TableInfoHelper.initTableInfo(assistant, SysDictItemDO.class);
        TableInfoHelper.initTableInfo(assistant, SysMessageChannelDO.class);
        TableInfoHelper.initTableInfo(assistant, SysMessageSceneDO.class);
        configuration.addMapper(SysTenantMapper.class);
        configuration.addMapper(SysDictMapper.class);
        configuration.addMapper(SysDictItemMapper.class);
        configuration.addMapper(SysMessageChannelMapper.class);
        configuration.addMapper(SysMessageSceneMapper.class);
        SqlSessionFactory sqlSessionFactory = new MybatisSqlSessionFactoryBuilder().build(configuration);
        sqlSession = sqlSessionFactory.openSession(true);
    }

    /**
     * 关闭 SQL 会话
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @AfterEach
    void tearDown() {
        if (sqlSession != null) {
            sqlSession.close();
        }
    }

    /**
     * 租户清空描述和到期日期后改为长期有效，套餐、编码、状态和所有者保持原值
     *
     * @throws Exception 读取结果失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Test
    void tenantClearsDescriptionAndExpiryPreservingPlan() throws Exception {
        SysTenantDO tenant = new SysTenantDO();
        tenant.setId(1L);
        tenant.setVersion(0);
        tenant.setName("新名称");
        tenant.setFileStorageCode("oss");

        assertEquals(1, sqlSession.getMapper(SysTenantMapper.class).updateById(tenant));

        Map<String, Object> row = row("sys_tenant");
        assertEquals("新名称", row.get("NAME"));
        assertNull(row.get("DESCRIPTION"));
        assertEquals(99L, ((Number) row.get("PLAN_ID")).longValue());
        assertNull(row.get("EXPIRED_DATE"));
        assertEquals("oss", row.get("FILE_STORAGE_CODE"));
        assertEquals("T-1", row.get("CODE"));
        assertEquals(9L, ((Number) row.get("OWNER_USER_ID")).longValue());
        assertEquals(1, ((Number) row.get("STATUS")).intValue());
        assertEquals(1, ((Number) row.get("VERSION")).intValue());
    }

    /**
     * 字典和字典项清空描述、扩展属性后写入 NULL，编码和所属字典保持原值
     *
     * @throws Exception 读取结果失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Test
    void dictAndItemClearDescriptionAndExtra() throws Exception {
        SysDictDO dict = new SysDictDO();
        dict.setId(1L);
        dict.setVersion(0);
        dict.setName("新字典");
        SysDictItemDO item = new SysDictItemDO();
        item.setId(1L);
        item.setVersion(0);
        item.setLabel("新标签");
        item.setValue("1");

        assertEquals(1, sqlSession.getMapper(SysDictMapper.class).updateById(dict));
        assertEquals(1, sqlSession.getMapper(SysDictItemMapper.class).updateById(item));

        Map<String, Object> dictRow = row("sys_dict");
        assertEquals("新字典", dictRow.get("NAME"));
        assertNull(dictRow.get("DESCRIPTION"));
        assertEquals("gender", dictRow.get("CODE"));
        Map<String, Object> itemRow = row("sys_dict_item");
        assertEquals("新标签", itemRow.get("LABEL"));
        assertNull(itemRow.get("DESCRIPTION"));
        assertNull(itemRow.get("EXTRA"));
        assertEquals("gender", itemRow.get("DICT_CODE"));
        assertEquals(1L, ((Number) itemRow.get("DICT_ID")).longValue());
    }

    /**
     * 渠道账号清空发送上限后不再限流；编码、驱动和配置不在修改范围内，保持原值
     *
     * @throws Exception 读取结果失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Test
    void messageChannelClearsRateLimit() throws Exception {
        SysMessageChannelDO channel = new SysMessageChannelDO();
        channel.setId(1L);
        channel.setVersion(0);
        channel.setName("新账号");

        assertEquals(1, sqlSession.getMapper(SysMessageChannelMapper.class).updateById(channel));

        Map<String, Object> row = row("sys_message_channel");
        assertEquals("新账号", row.get("NAME"));
        assertNull(row.get("RATE_LIMIT"));
        assertEquals("smtp-main", row.get("CODE"));
        assertEquals("smtp", row.get("PROVIDER"));
        assertEquals("{\"host\":\"mail\"}", row.get("CONFIG"));
    }

    /**
     * 消息场景清空备注和模板关联后写入 NULL，场景编码和渠道配置保持原值
     *
     * @throws Exception 读取结果失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Test
    void messageSceneClearsRemark() throws Exception {
        SysMessageSceneDO scene = new SysMessageSceneDO();
        scene.setId(1L);
        scene.setVersion(0);
        scene.setName("新场景");
        scene.setStatus(1);

        assertEquals(1, sqlSession.getMapper(SysMessageSceneMapper.class).updateById(scene));

        Map<String, Object> row = row("sys_message_scene");
        assertEquals("新场景", row.get("NAME"));
        assertNull(row.get("REMARK"));
        assertNull(row.get("TEMPLATE_CODES"));
        assertNull(row.get("DEFAULT_TEMPLATE_CODE"));
        assertEquals("sales.order.approved", row.get("SCENE_CODE"));
        assertEquals("[]", row.get("CHANNELS"));
    }

    /**
     * 读取 ID 为 1 的整行，列名为 H2 返回的大写形式
     *
     * @param table 表名
     * @return {@link Map} 列名到列值
     * @throws Exception 查询失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    private Map<String, Object> row(String table) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT * FROM " + table + " WHERE id = 1")) {
            assertTrue(rs.next());
            ResultSetMetaData meta = rs.getMetaData();
            Map<String, Object> values = new HashMap<>();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                values.put(meta.getColumnLabel(i), rs.getObject(i));
            }
            return values;
        }
    }
}
