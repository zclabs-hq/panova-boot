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
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.AuditFieldFillHandler;
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementDisplayMode;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementReadRequirement;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementStatus;
import cn.zclabs.panova.modules.system.api.enums.MessagePriority;
import cn.zclabs.panova.modules.system.application.assembler.SysAnnouncementAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysAnnouncementAssemblerImpl;
import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysAnnouncementDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysAnnouncementMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 公告仓储生成的查询与更新语句：候选列表不读正文、投放条件只按数字租户 ID 匹配、整行写回时清空的字段写入 NULL
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@ExtendWith(MockitoExtension.class)
class SysAnnouncementRepositoryImplTest {

    /** 当前租户 */
    private static final Long TENANT = 7L;

    @Mock
    private SysAnnouncementMapper mapper;
    @Mock
    private SysAnnouncementAssembler assembler;
    @InjectMocks
    private SysAnnouncementRepositoryImpl repository;

    /**
     * 初始化公告表元数据，Lambda 条件按它解析列名
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BeforeAll
    static void initializeTableMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.getTypeHandlerRegistry().register(JsonbStringTypeHandler.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), SysAnnouncementDO.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void liveCandidatesSkipContentAndMatchTargetTenantOnce() {
        repository.findLiveInWorkspace(TENANT, Instant.now());

        ArgumentCaptor<Wrapper<SysAnnouncementDO>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(mapper).selectList(captor.capture());
        LambdaQueryWrapper<SysAnnouncementDO> wrapper = (LambdaQueryWrapper<SysAnnouncementDO>) captor.getValue();
        List<String> columns = Arrays.asList(wrapper.getSqlSelect().split(","));
        assertFalse(columns.contains("content"));
        assertTrue(columns.contains("receiver_scope"));
        String where = wrapper.getCustomSqlSegment();
        assertTrue(where.contains("target_tenant_ids @> jsonb_build_array("));
        assertFalse(where.contains("::text"));
    }

    @Test
    void updateWritesWholeRowById() {
        SysAnnouncement announcement = new SysAnnouncement();
        SysAnnouncementDO dataObject = new SysAnnouncementDO();
        when(assembler.toDO(announcement)).thenReturn(dataObject);
        when(mapper.updateById(dataObject)).thenReturn(1);

        assertTrue(repository.update(announcement));
    }

    @Test
    void mappingPublishErrorAppliesTheSameLengthLimitAsTheSetter() {
        String error = "x".repeat(SysMessage.ERROR_MAX + 1);
        SysAnnouncementDO row = new SysAnnouncementDO();
        row.setPublishError(error);
        SysAnnouncement announcement = new SysAnnouncement();
        announcement.setPublishError(error);

        SysAnnouncement mapped = new SysAnnouncementAssemblerImpl().toEntity(row);

        assertEquals(SysMessage.ERROR_MAX, mapped.getPublishError().length());
        assertEquals(announcement.getPublishError(), mapped.getPublishError());
    }

    @Test
    void clearedOptionalFieldsAreWrittenAsNull() {
        List<String> clearable = List.of("summary", "sectionCode", "publishDeptId", "publishDeptName",
            "targetTenantMode", "targetTenantIds", "targetMemberType", "receiptDeadline", "topUntil", "scheduledAt",
            "publishError", "expireAt", "withdrawReason");
        List<TableFieldInfo> fields = TableInfoHelper.getTableInfo(SysAnnouncementDO.class).getFieldList();

        // 未标注的字段在 SET 中带空值判断，标注后无论是否为空都写入
        List<TableFieldInfo> marked = fields.stream().filter(field -> clearable.contains(field.getProperty())).toList();
        assertEquals(clearable.size(), marked.size());
        marked.forEach(field -> assertFalse(field.getSqlSet(false, "et.").contains("<if"), field.getProperty()));
        assertTrue(fields.stream().filter(field -> "title".equals(field.getProperty()))
            .allMatch(field -> field.getSqlSet(false, "et.").contains("<if")));
    }

    @Test
    void saveFillsInitialVersionZeroAndAllowsImmediatePublish() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:announcement_version_" + UuidUtils.compactUuid()
            + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE sys_announcement (
                    id BIGINT PRIMARY KEY,
                    announcement_no VARCHAR(64),
                    title VARCHAR(200) NOT NULL,
                    summary VARCHAR(500),
                    section_code VARCHAR(64),
                    urgency VARCHAR(16) NOT NULL,
                    publish_dept_id BIGINT,
                    publish_dept_name VARCHAR(100),
                    content TEXT NOT NULL,
                    attachment_file_ids VARCHAR(2048),
                    receiver_scope VARCHAR(2048),
                    lock_receiver_flag SMALLINT NOT NULL DEFAULT 0,
                    target_tenant_mode VARCHAR(16),
                    target_tenant_ids VARCHAR(2048),
                    target_member_type VARCHAR(16),
                    read_requirement VARCHAR(16) NOT NULL,
                    receipt_deadline TIMESTAMP WITH TIME ZONE,
                    display_modes VARCHAR(512),
                    top_flag SMALLINT NOT NULL DEFAULT 0,
                    top_until TIMESTAMP WITH TIME ZONE,
                    notify_channels VARCHAR(512),
                    scheduled_at TIMESTAMP WITH TIME ZONE,
                    publish_error VARCHAR(1000),
                    expire_at TIMESTAMP WITH TIME ZONE,
                    status VARCHAR(16) NOT NULL,
                    published_at TIMESTAMP WITH TIME ZONE,
                    withdrawn_at TIMESTAMP WITH TIME ZONE,
                    withdraw_reason VARCHAR(500),
                    message_id BIGINT,
                    tenant_id BIGINT,
                    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
                    created_by BIGINT,
                    created_by_name VARCHAR(64),
                    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
                    updated_by BIGINT,
                    updated_by_name VARCHAR(64),
                    version INT NOT NULL DEFAULT 0,
                    deleted SMALLINT NOT NULL DEFAULT 0
                )
                """);
        }

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.getTypeHandlerRegistry().register(JsonbStringTypeHandler.class);
        GlobalConfigUtils.setGlobalConfig(configuration,
            new GlobalConfig().setDbConfig(new GlobalConfig.DbConfig()).setMetaObjectHandler(new AuditFieldFillHandler()));
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        configuration.addInterceptor(interceptor);
        configuration.setEnvironment(new Environment("test", new JdbcTransactionFactory(), dataSource));
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), SysAnnouncementDO.class);
        configuration.addMapper(SysAnnouncementMapper.class);
        SqlSessionFactory sqlSessionFactory = new MybatisSqlSessionFactoryBuilder().build(configuration);

        WorkspaceTestSupport.bindUser(UserContext.ofSystem());
        WorkspaceTestSupport.enter(TENANT);
        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            SysAnnouncementRepositoryImpl realRepository = new SysAnnouncementRepositoryImpl(
                session.getMapper(SysAnnouncementMapper.class), new SysAnnouncementAssemblerImpl());
            SysAnnouncement announcement = new SysAnnouncement();
            announcement.setTenantId(TENANT);
            announcement.setTitle("回灌公告");
            announcement.setUrgency(MessagePriority.NORMAL);
            announcement.setContent("<p>正文</p>");
            announcement.setAttachmentFileIds(List.of());
            announcement.setReceiverScope(List.of(
                MessageReceiverRule.ofIds(ReceiverRuleMode.INCLUDE, ReceiverRuleType.ALL, null, null)));
            announcement.setReadRequirement(AnnouncementReadRequirement.NONE);
            announcement.setDisplayModes(List.of(AnnouncementDisplayMode.BOARD));
            announcement.setNotifyChannels(List.of());
            announcement.setStatus(AnnouncementStatus.DRAFT);

            realRepository.save(announcement);

            assertTrue(announcement.getId() != null);
            assertEquals(0, announcement.getVersion());

            announcement.setAnnouncementNo("ANN-001");
            announcement.setPublishedAt(Instant.now());
            announcement.setMessageId(99L);
            announcement.setStatus(AnnouncementStatus.PUBLISHED);
            assertTrue(realRepository.updatePublished(announcement, AnnouncementStatus.DRAFT, announcement.getVersion()));

            try (Connection connection = dataSource.getConnection();
                 Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT status, version FROM sys_announcement WHERE id = "
                     + announcement.getId())) {
                assertTrue(rs.next());
                assertEquals("PUBLISHED", rs.getString("status"));
                assertEquals(1, rs.getInt("version"));
            }
        } finally {
            UserContextHolder.clear();
        }
    }
}
