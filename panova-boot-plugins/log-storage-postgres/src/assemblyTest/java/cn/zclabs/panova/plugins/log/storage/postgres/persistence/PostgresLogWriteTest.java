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

package cn.zclabs.panova.plugins.log.storage.postgres.persistence;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.LogSource;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UuidTypeHandler;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantLineScopeHandler;
import cn.zclabs.panova.plugins.log.storage.api.dto.*;
import cn.zclabs.panova.plugins.log.storage.api.enums.*;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.assembler.*;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.*;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.*;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 使用实际 MyBatis Mapper 和 H2 验证写入、空值与事务边界，PostgreSQL 专有类型另做实库验证
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
class PostgresLogWriteTest {

    /**
     * 日志存储写入的四类日志，数据变更由触发器写入
     */
    private static final List<LogType> WRITTEN_TYPES =
        List.of(LogType.OPERATION, LogType.API, LogType.EXCEPTION, LogType.LOGIN);

    /**
     * 查询测试库中的实际行
     */
    private JdbcTemplate jdbc;

    /**
     * 使用 Spring 事务的实际 Mapper 会话
     */
    private SqlSessionTemplate session;

    /**
     * 与 Mapper 共用数据源的事务管理器
     */
    private DataSourceTransactionManager transactionManager;

    /**
     * 连接四张日志表的实际存储，只验证写入，不注册数据变更表
     */
    private PostgresLogStorage storage;

    @BeforeEach
    void setUp() throws Exception {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
            "jdbc:h2:mem:log-write-%s;MODE=PostgreSQL;DB_CLOSE_DELAY=-1".formatted(UUID.randomUUID()), "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1.0.0_1__init_schema.sql"));
        for (String table : List.of("log_operation", "log_api", "log_exception", "log_login")) {
            var matcher = Pattern.compile("(?s)CREATE TABLE %s\\s*\\(.*?\\) PARTITION BY RANGE \\(recorded_at\\);"
                .formatted(table)).matcher(migration);
            assertThat(matcher.find()).as("生产迁移包含日志表 %s", table).isTrue();
            String ddl = matcher.group().replace(" PARTITION BY RANGE (recorded_at)", "")
                .replace("TIMESTAMPTZ(6)", "TIMESTAMP(6) WITH TIME ZONE")
                .replace("JSONB", "VARCHAR").replace("INET", "VARCHAR").replace("::jsonb", "");
            jdbc.execute(ddl);
        }
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(
            new TenantLineScopeHandler(new TenantIgnoreTableRegistry(List.of()))));
        configuration.addInterceptor(interceptor);
        configuration.getTypeHandlerRegistry().register(UUID.class, new UuidTypeHandler());
        configuration.addMapper(LogOperationMapper.class);
        configuration.addMapper(LogApiMapper.class);
        configuration.addMapper(LogExceptionMapper.class);
        configuration.addMapper(LogLoginMapper.class);
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setConfiguration(configuration);
        factoryBean.setMapperLocations(new ClassPathResource("plugin-mapper/log/LogApiMapper.xml"));
        SqlSessionFactory factory = factoryBean.getObject();
        session = new SqlSessionTemplate(factory);
        transactionManager = new DataSourceTransactionManager(dataSource);
        storage = new PostgresLogStorage(session.getMapper(LogOperationMapper.class), null,
            session.getMapper(LogApiMapper.class), session.getMapper(LogExceptionMapper.class),
            session.getMapper(LogLoginMapper.class), transactionManager);
    }

    @Test
    void dashboardCountsSystemFailuresAndKeepsAllExceptionLogs() {
        LocalDate day = LocalDate.of(2026, 12, 23);
        Instant recordedAt = day.atStartOfDay(ZoneOffset.UTC).toInstant();
        for (LogExceptionType type : LogExceptionType.values()) {
            ExceptionLogEventDTO event = (ExceptionLogEventDTO) event(LogType.EXCEPTION);
            LogHeaderDTO header = event.header().toBuilder().recordedAt(recordedAt).occurredAt(recordedAt).build();
            storage.writeAll(List.of(event.toBuilder().header(header).exceptionType(type).build()));
        }

        assertThat(storage.countPlatformActivityByDay(day, day, ZoneOffset.UTC).orElseThrow())
            .containsExactly(LogDashboardDayDTO.builder().date(day).exceptionCount(3L).build());
        assertThat(count(LogType.EXCEPTION)).isEqualTo(LogExceptionType.values().length);
    }

    @ParameterizedTest
    @EnumSource(value = LogType.class, names = {"OPERATION", "API", "EXCEPTION", "LOGIN"})
    void singleAndBatchWritesRoundTripAllMappedFields(LogType type) {
        LogEventDTO single = event(type);
        LogEventDTO batchFirst = event(type);
        LogEventDTO batchSecond = event(type);
        UserContextHolder.runInWorkspace(999L, () -> {
            storage.writeAll(List.of(single));
            storage.writeAll(List.of(batchFirst, batchSecond));
        });
        for (LogEventDTO event : List.of(single, batchFirst, batchSecond)) {
            BaseMapper<?> mapper = mapper(type);
            assertThat(mapper.selectById(event.header().id())).usingRecursiveComparison().isEqualTo(dataObject(event));
        }
        assertThat(count(type)).isEqualTo(3);
    }

    @Test
    void mixedBatchWritesEachEventToItsOwnTable() {
        List<LogEventDTO> events = WRITTEN_TYPES.stream().map(this::event).toList();

        storage.writeAll(events);

        for (LogEventDTO event : events) {
            assertThat(mapper(event.type()).selectById(event.header().id())).usingRecursiveComparison()
                .isEqualTo(dataObject(event));
        }
    }

    @Test
    void failureInOneTableRollsBackTheWholeMixedBatch() {
        List<LogEventDTO> events = new ArrayList<>(WRITTEN_TYPES.stream().map(this::event).toList());
        events.add(invalidOperation());

        assertThatThrownBy(() -> storage.writeAll(events)).isInstanceOf(RuntimeException.class);

        WRITTEN_TYPES.forEach(type -> assertThat(count(type)).as("%s", type).isZero());
    }

    @Test
    void failedLaterChunkRollsBackEarlierFlushedChunk() {
        List<LogEventDTO> events = new ArrayList<>();
        for (int index = 0; index < Constants.DEFAULT_BATCH_SIZE; index++) {
            events.add(event(LogType.OPERATION));
        }
        events.add(invalidOperation());
        assertThatThrownBy(() -> storage.writeAll(events)).isInstanceOf(RuntimeException.class);
        assertThat(count(LogType.OPERATION)).isZero();
    }

    @Test
    void batchFailureLeavesSingleRetriesUsable() {
        LogEventDTO first = event(LogType.OPERATION);
        LogEventDTO invalid = invalidOperation();
        LogEventDTO last = event(LogType.OPERATION);
        assertThatThrownBy(() -> storage.writeAll(List.of(first, invalid, last))).isInstanceOf(RuntimeException.class);
        assertThat(count(LogType.OPERATION)).isZero();
        storage.writeAll(List.of(first));
        assertThatThrownBy(() -> storage.writeAll(List.of(invalid))).isInstanceOf(RuntimeException.class);
        storage.writeAll(List.of(last));
        assertThat(count(LogType.OPERATION)).isEqualTo(2);
    }

    @Test
    void batchCommitsIndependentlyOfTheCallerTransaction() {
        LogEventDTO event = event(LogType.OPERATION);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            storage.writeAll(List.of(event));
            status.setRollbackOnly();
        });
        assertThat(mapper(LogType.OPERATION).selectById(event.header().id())).isNotNull();
    }

    @Test
    void nullColumnsDoNotSilentlyUseDatabaseDefaults() {
        jdbc.execute("ALTER TABLE log_operation ALTER COLUMN reason SET DEFAULT 'unexpected-default'");
        OperationLogEventDTO event = new OperationLogEventDTO(header(), null, null, OperationType.CREATE, "创建", null, null,
            null, null);
        storage.writeAll(List.of(event));
        LogOperationDO actual = session.getMapper(LogOperationMapper.class).selectById(event.header().id());
        assertThat(actual.getReason()).isNull();
        assertThat(actual.getContext()).isEqualTo("{}");
    }

    @Test
    void emptyOrUnconvertibleBatchDoesNotOpenATransaction() {
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        PostgresLogStorage idle = new PostgresLogStorage(null, null, null, null, null, manager);

        idle.writeAll(List.of());
        assertThatThrownBy(() -> idle.writeAll(Arrays.asList(event(LogType.OPERATION), null)))
            .isInstanceOf(NullPointerException.class);

        verifyNoInteractions(manager);
    }

    /**
     * 返回真实 Mapper，避免以 Mock 替代 SQL 与参数绑定验证
     *
     * @param type 日志类型
     * @return {@link BaseMapper} 对应 Mapper
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private BaseMapper<?> mapper(LogType type) {
        return switch (type) {
            case OPERATION -> session.getMapper(LogOperationMapper.class);
            case API -> session.getMapper(LogApiMapper.class);
            case EXCEPTION -> session.getMapper(LogExceptionMapper.class);
            case LOGIN -> session.getMapper(LogLoginMapper.class);
            case DATA_CHANGE -> throw new IllegalArgumentException("触发器写入");
        };
    }

    /**
     * 用同一事件生成期望持久化对象，字段语义由转换器测试独立核验
     *
     * @param event 日志事件
     * @return {@link LogRecordDO} 期望对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private LogRecordDO dataObject(LogEventDTO event) {
        return switch (event) {
            case OperationLogEventDTO value -> PostgresLogOperationAssembler.INSTANCE.toOperationDO(value);
            case ApiLogEventDTO value -> PostgresLogApiAssembler.INSTANCE.toApiDO(value);
            case ExceptionLogEventDTO value -> PostgresLogExceptionAssembler.INSTANCE.toExceptionDO(value);
            case LoginLogEventDTO value -> PostgresLogLoginAssembler.INSTANCE.toLoginDO(value);
        };
    }

    /**
     * 查询实际已提交行数
     *
     * @param type 日志类型
     * @return {@code int} 行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private int count(LogType type) {
        return jdbc.queryForObject("SELECT count(*) FROM %s".formatted(PostgresLogTableNames.tableName(type)),
            Integer.class);
    }

    /**
     * 构造包含 JSON、UUID、IP、时间和租户快照的事件
     *
     * @param type 日志类型
     * @return {@link LogEventDTO} 日志事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private LogEventDTO event(LogType type) {
        LogHeaderDTO header = header();
        return switch (type) {
            case OPERATION -> new OperationLogEventDTO(header, "1", "SO-1", OperationType.FILE_UPLOAD, "上传附件", "reason",
                Map.of("files", List.of(Map.of("id", "9", "name", "合同.pdf"))), null, Map.of("key", "value"));
            case API -> new ApiLogEventDTO(header, null, List.of(), LogApiDirection.INBOUND,
                header.occurredAt().minusSeconds(1), "GET", "/api", "/api", null, 200, "OK", LogResult.SUCCESS, 1000,
                Map.of("accept", List.of("application/json")), Map.of("page", List.of("1")), "request",
                Map.of("content-type", List.of("application/json")), "response", Map.of("truncated", false),
                Map.of());
            case EXCEPTION -> new ExceptionLogEventDTO(header, "sys", LogExceptionType.BUG, "E-1", "TestException", "Root",
                "message", "stack", "a".repeat(64), Map.of("key", "value"));
            case LOGIN -> new LoginLogEventDTO(header, 11L, 12L, "account", LogLoginAction.LOGIN, LogResult.SUCCESS, null,
                "agent", "WEB", 13L, Map.of("key", "value"));
            case DATA_CHANGE -> throw new IllegalArgumentException("触发器写入");
        };
    }

    /**
     * 用非空约束失败模拟批量中的坏记录
     *
     * @return {@link OperationLogEventDTO} 缺少操作内容的日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private OperationLogEventDTO invalidOperation() {
        return new OperationLogEventDTO(header(), null, null, OperationType.CREATE, null, null, null, null, Map.of());
    }

    /**
     * 使用数据库可无损保存的微秒精度
     *
     * @return {@link LogHeaderDTO} 采集快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private LogHeaderDTO header() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        return new LogHeaderDTO(UuidUtils.generateV7(), now.minusSeconds(1), now, "trace", 101L, 102L, "operator",
            LogSource.WEB, "192.0.2.9", "region");
    }
}
