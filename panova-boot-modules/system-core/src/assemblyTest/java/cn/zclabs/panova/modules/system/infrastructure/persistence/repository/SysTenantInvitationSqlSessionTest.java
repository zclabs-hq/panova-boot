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

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantLineScopeHandler;
import cn.zclabs.panova.infrastructure.sensitive.UnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.web.jackson.JacksonConfiguration;
import cn.zclabs.panova.modules.system.api.enums.TenantInvitationStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantInvitationAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantInvitationQueryDTO;
import cn.zclabs.panova.modules.system.application.service.SysMessageService;
import cn.zclabs.panova.modules.system.application.service.SysTenantInvitationService;
import cn.zclabs.panova.modules.system.application.service.SysTenantService;
import cn.zclabs.panova.modules.system.application.service.SysTenantUserService;
import cn.zclabs.panova.modules.system.application.service.SysUserRoleService;
import cn.zclabs.panova.modules.system.controller.SysTenantInvitationController;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantInvitationVO;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTenantInvitationMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.LocalCacheScope;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.web.bind.annotation.GetMapping;
import tools.jackson.databind.json.JsonMapper;

import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;

import static cn.zclabs.panova.modules.system.api.enums.TenantInvitationStatus.ACCEPTED;
import static cn.zclabs.panova.modules.system.api.enums.TenantInvitationStatus.EXPIRED;
import static cn.zclabs.panova.modules.system.api.enums.TenantInvitationStatus.PENDING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;

/**
 * 在隔离的 H2 会话中执行生产 SQL，校验租户邀请的计数、可见范围和显示状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
class SysTenantInvitationSqlSessionTest {

    /** 当前登录用户 ID */
    private static final long INVITEE_ID = 7L;

    /** 当前租户工作区 ID */
    private static final long TENANT_ID = 10L;

    /** 邀请 104 的截止时间 */
    private static final Instant DEADLINE = Instant.parse("2020-01-01T00:00:00Z");

    /** 持有内存数据库的会话 */
    private SqlSession session;

    /** 加载生产 XML 的邀请 Mapper */
    private SysTenantInvitationMapper mapper;

    /** 邀请仓储 */
    private SysTenantInvitationRepositoryImpl repository;

    @BeforeEach
    void setUp() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:tenant_invitation_%s;MODE=PostgreSQL".formatted(UuidUtils.compactUuid()));
        var configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setLocalCacheScope(LocalCacheScope.STATEMENT);
        configuration.setEnvironment(new Environment("tenant-invitation", new JdbcTransactionFactory(), source));
        String mapperPath = "mapper/system/SysTenantInvitationMapper.xml";
        try (var xml = getClass().getClassLoader().getResourceAsStream(mapperPath)) {
            new XMLMapperBuilder(xml, configuration, mapperPath, configuration.getSqlFragments()).parse();
        }
        var assistant = new MapperBuilderAssistant(configuration, mapperPath);
        TableInfoHelper.initTableInfo(assistant, SysTenantDO.class);
        TableInfoHelper.initTableInfo(assistant, SysUserDO.class);
        var ignoredTables = new TenantIgnoreTableRegistry(List.of());
        ignoredTables.afterSingletonsInstantiated();
        var interceptors = new MybatisPlusInterceptor();
        interceptors.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineScopeHandler(ignoredTables)));
        interceptors.addInnerInterceptor(new PaginationInnerInterceptor(DbType.POSTGRE_SQL));
        configuration.addInterceptor(interceptors);

        session = new MybatisSqlSessionFactoryBuilder().build(configuration).openSession(true);
        try (var sql = session.getConnection().createStatement()) {
            createFixture(sql);
        }
        mapper = session.getMapper(SysTenantInvitationMapper.class);
        repository = new SysTenantInvitationRepositoryImpl(mapper, new SysTenantInvitationAssemblerImpl());
        bindInvitee(INVITEE_ID);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        if (session != null) {
            session.close();
        }
    }

    @Test
    void pendingCountUsesCurrentUserAndReturnsUnpagedDecimalString() throws Exception {
        var endpoint = SysTenantInvitationController.class.getMethod("myPendingCount");
        assertThat(endpoint.isAnnotationPresent(SaCheckLogin.class)).isTrue();
        assertThat(endpoint.getAnnotation(GetMapping.class).value()).containsExactly("/me/pending-count");

        var service = new SysTenantInvitationService(repository, mock(SysTenantUserRepository.class),
            mock(SysTenantService.class), mock(SysTenantUserService.class),
            mock(SysUserRoleService.class), mock(SysMessageService.class), mock(OperationLogRecorder.class));
        var controller = new SysTenantInvitationController(service);
        var query = byStatus(PENDING);
        query.setPageSize(1);
        var page = controller.myPage(query).data();
        assertThat(page.total()).isEqualTo(3L);
        assertThat(page.data()).extracting(SysTenantInvitationVO::getId).containsExactly(102L);

        var response = controller.myPendingCount();
        assertThat(response.data()).isEqualTo(3L);
        var builder = JsonMapper.builder();
        new JacksonConfiguration().jsonMapperBuilderCustomizer(
            new DefaultListableBeanFactory().getBeanProvider(UnmaskAuthorizer.class)).customize(builder);
        assertThat(builder.build().valueToTree(response).get("data").stringValue()).isEqualTo("3");

        bindInvitee(8L);
        assertThat(controller.myPendingCount().data()).isEqualTo(1L);
        bindInvitee(12L);
        assertThat(controller.myPendingCount().data()).isZero();
    }

    @Test
    void personalPageFiltersAndOrdersByDisplayedStatusAcrossTenants() {
        var page = repository.findMyInvitationPage(new SysTenantInvitationQueryDTO(), INVITEE_ID);
        assertThat(page.total()).isEqualTo(6L);
        assertThat(page.data()).extracting(SysTenantInvitationVO::getId, SysTenantInvitationVO::getStatus)
            .containsExactly(tuple(102L, PENDING.getCode()), tuple(101L, PENDING.getCode()),
                tuple(103L, PENDING.getCode()), tuple(106L, ACCEPTED.getCode()),
                tuple(104L, EXPIRED.getCode()), tuple(105L, EXPIRED.getCode()));

        var expiredPage = repository.findMyInvitationPage(byStatus(EXPIRED), INVITEE_ID);
        assertThat(expiredPage.total()).isEqualTo(2L);
        assertThat(expiredPage.data()).extracting(SysTenantInvitationVO::getId).containsExactly(104L, 105L);
        var expired = expiredPage.data().getFirst();
        assertThat(expired.getTenantName()).isEqualTo("租户五");
        assertThat(expired.getInviterName()).isEqualTo("邀请人");
        assertThat(expired.getExpireAt()).isEqualTo(DEADLINE);
        assertThat(expired.getHandledAt()).isNull();
    }

    @Test
    void tenantPageFiltersByDisplayedStatusAndKeepsNewestFirst() {
        var page = repository.findTenantInvitationPage(new SysTenantInvitationQueryDTO(), TENANT_ID);
        assertThat(page.total()).isEqualTo(5L);
        assertThat(page.data()).extracting(SysTenantInvitationVO::getId, SysTenantInvitationVO::getStatus)
            .containsExactly(tuple(110L, EXPIRED.getCode()), tuple(106L, ACCEPTED.getCode()),
                tuple(105L, EXPIRED.getCode()), tuple(109L, PENDING.getCode()), tuple(101L, PENDING.getCode()));

        var pending = repository.findTenantInvitationPage(byStatus(PENDING), TENANT_ID);
        assertThat(pending.total()).isEqualTo(2L);
        assertThat(pending.data()).extracting(SysTenantInvitationVO::getId).containsExactly(109L, 101L);

        var query = byStatus(EXPIRED);
        var expired = repository.findTenantInvitationPage(query, TENANT_ID);
        assertThat(expired.total()).isEqualTo(2L);
        assertThat(expired.data()).extracting(SysTenantInvitationVO::getId, SysTenantInvitationVO::getInviteeUserId,
                SysTenantInvitationVO::getInviteeAccount)
            .containsExactly(tuple(110L, null, "in***12"), tuple(105L, null, "+86 138****8000"));

        // 明文登录账号关键字不得命中，避免通过模糊筛选反推真实账号
        query.setInviteeAccount("invitee_");
        assertThat(repository.findTenantInvitationPage(query, TENANT_ID).total()).isZero();

        query.setInviteeAccount("138****");
        var filtered = repository.findTenantInvitationPage(query, TENANT_ID);
        assertThat(filtered.total()).isEqualTo(1L);
        assertThat(filtered.data()).extracting(SysTenantInvitationVO::getId, SysTenantInvitationVO::getInviteeAccount)
            .containsExactly(tuple(105L, "+86 138****8000"));
    }

    @Test
    void deadlineIsExclusiveForPendingCountAndInclusiveForExpiredDisplay() {
        assertThat(mapper.selectPendingCountByInviteeUserId(INVITEE_ID, PENDING.getCode(), DEADLINE)).isEqualTo(3L);
        var expired = mapper.selectMyInvitationPage(new Page<>(1, 10), byStatus(EXPIRED), INVITEE_ID,
            PENDING.getCode(), EXPIRED.getCode(), DEADLINE);
        assertThat(expired.getRecords()).extracting(SysTenantInvitationVO::getId).containsExactly(104L, 105L);
        assertThat(mapper.selectPendingCountByInviteeUserId(INVITEE_ID, PENDING.getCode(), DEADLINE.minusSeconds(1)))
            .isEqualTo(4L);
    }

    private static void bindInvitee(long userId) {
        UserContextHolder.set(UserContext.ofSystem().toBuilder()
            .userId(userId)
            .session(UserContext.Session.workspace(TENANT_ID))
            .build());
    }

    private static SysTenantInvitationQueryDTO byStatus(TenantInvitationStatus status) {
        var query = new SysTenantInvitationQueryDTO();
        query.setStatus(status.getCode());
        return query;
    }

    private static void createFixture(Statement sql) throws SQLException {
        sql.execute("CREATE TABLE sys_tenant (id BIGINT PRIMARY KEY, name VARCHAR(64), deleted SMALLINT NOT NULL)");
        sql.execute("""
            CREATE TABLE sys_user (id BIGINT PRIMARY KEY, account VARCHAR(64), real_name VARCHAR(64),
                deleted SMALLINT NOT NULL)
            """);
        sql.execute("""
            CREATE TABLE sys_tenant_invitation (id BIGINT PRIMARY KEY, tenant_id BIGINT NOT NULL,
                invitee_user_id BIGINT NOT NULL, invitee_identifier VARCHAR(128), inviter_user_id BIGINT NOT NULL,
                status SMALLINT NOT NULL, expire_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
                created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL, handled_at TIMESTAMP(6) WITH TIME ZONE,
                deleted SMALLINT NOT NULL)
            """);
        sql.execute("""
            INSERT INTO sys_tenant VALUES
                (10, '租户一', 0), (20, '租户二', 0), (30, '已删租户', 1), (40, '租户四', 0), (50, '租户五', 0)
            """);
        sql.execute("""
            INSERT INTO sys_user VALUES
                (7, 'invitee_7', '当前用户', 0), (8, 'inviteeX8', '另一用户', 0), (9, 'inviter', '邀请人', 0),
                (11, 'deleted', '已删除邀请人', 1), (12, 'inviteeX12', '另一受邀用户', 0)
            """);
        sql.execute("""
            INSERT INTO sys_tenant_invitation
                (id, tenant_id, invitee_user_id, invitee_identifier, inviter_user_id, status, expire_at, created_at, handled_at, deleted)
            VALUES
                (101, 10, 7, 'in***_7', 9, %1$d, %4$s, '2019-12-29T00:00:00Z', NULL, 0),
                (102, 20, 7, 'in***_7', 9, %1$d, %4$s, '2019-12-29T00:00:00Z', NULL, 0),
                (103, 40, 7, 'in***_7', 11, %1$d, %4$s, '2019-12-28T00:00:00Z', NULL, 0),
                (104, 50, 7, 'in***_7', 9, %1$d, '%5$s', '2019-12-31T00:00:00Z', NULL, 0),
                (105, 10, 7, '+86 138****8000', 9, %3$d, '2019-12-31T00:00:00Z', '2019-12-30T00:00:00Z', '%5$s', 0),
                (106, 10, 7, 'i***@example.com', 9, %2$d, '2019-12-31T00:00:00Z', '2019-12-30T00:00:00Z', '%5$s', 0),
                (107, 30, 7, 'in***_7', 9, %1$d, %4$s, '2019-12-29T00:00:00Z', NULL, 0),
                (108, 10, 7, 'in***_7', 9, %1$d, %4$s, '2019-12-29T00:00:00Z', NULL, 1),
                (109, 10, 8, 'in***X8', 9, %1$d, %4$s, '2019-12-29T00:00:00Z', NULL, 0),
                (110, 10, 12, NULL, 9, %1$d, '2019-12-31T00:00:00Z', '2019-12-30T00:00:00Z', NULL, 0)
            """.formatted(PENDING.getCode(), ACCEPTED.getCode(), EXPIRED.getCode(),
            "DATEADD('DAY', 7, CURRENT_TIMESTAMP)", DEADLINE));
    }
}
