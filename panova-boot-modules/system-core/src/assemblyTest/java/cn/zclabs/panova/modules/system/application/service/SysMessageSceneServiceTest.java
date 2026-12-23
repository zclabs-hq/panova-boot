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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ReceiverRange;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.MessageReceiverContextDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.api.org.SysDirectLeaderApi;
import cn.zclabs.panova.modules.system.api.org.dto.DirectLeaderResultDTO;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageSceneAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageReceiverRuleDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageSceneUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageSceneVO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleVO;
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageChannel;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageScene;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.model.MessageExternalReceiver;
import cn.zclabs.panova.modules.system.domain.model.MessageReceiverIssue;
import cn.zclabs.panova.modules.system.domain.model.MessageReceiverResult;
import cn.zclabs.panova.modules.system.domain.model.MessageTemplateIssue;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageChannelRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageSceneRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageTemplateRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageSceneChannel;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateContent;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageAddressCipher;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageSceneRegistry;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageTemplateGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.StaticMessageSource;

import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证接收人规则、场景保存及模板关联的校验和继承
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@ExtendWith(MockitoExtension.class)
class SysMessageSceneServiceTest {

    /** 租户工作区 */
    private static final Long TENANT = 7L;
    /** 单据所属部门 */
    private static final Long DEPT = 100L;
    /** 单据部门的下级部门 */
    private static final Long CHILD_DEPT = 101L;
    /** 单据部门的上级部门 */
    private static final Long PARENT_DEPT = 200L;
    /** 顶级部门 */
    private static final Long TOP_DEPT = 300L;
    /** 制单人 */
    private static final Long CREATOR = 1L;
    /** 普通成员 */
    private static final Long BOB = 2L;
    /** 操作人 */
    private static final Long OPERATOR = 3L;
    /** 同部门成员 */
    private static final Long DAVE = 4L;
    /** 下级部门成员 */
    private static final Long ERIN = 5L;
    /** 已离开工作区的用户 */
    private static final Long GONE = 9L;
    /** 上级部门负责人 */
    private static final Long PARENT_LEADER = 20L;
    /** 顶级部门负责人 */
    private static final Long TOP_LEADER = 30L;
    /** 测试用业务场景 */
    private static final MessageSceneDefinition ORDER = MessageSceneDefinition.builder("test.order.approved")
        .nameKey("test.order").category(MessageCategory.BUSINESS)
        .relatedUser("creator", "test.creator")
        .contact("customerContact", "test.customer")
        .providesAnchorOrgAndDept()
        .defaultChannels(MessageChannel.IN_APP)
        .defaultRule(ReceiverRuleDTO.related("creator"))
        .build();

    /** 以邮件为默认投递渠道的安全场景，邮件渠道未指定账号时使用默认邮件账号 */
    private static final MessageSceneDefinition SECURITY = MessageSceneDefinition.builder("test.security.login")
        .nameKey("test.security").category(MessageCategory.SECURITY)
        .defaultChannels(MessageChannel.EMAIL)
        .build();

    @Mock
    private SysMessageSceneRepository sysMessageSceneRepository;
    @Mock
    private SysMessageChannelRepository sysMessageChannelRepository;
    @Mock
    private SysUserRepository sysUserRepository;
    @Mock
    private SysRoleRepository sysRoleRepository;
    @Mock
    private SysPositionRepository sysPositionRepository;
    @Mock
    private SysUserPositionRepository sysUserPositionRepository;
    @Mock
    private SysDeptRepository sysDeptRepository;
    @Mock
    private SysUserDeptRepository sysUserDeptRepository;
    @Mock
    private SysOrgRepository sysOrgRepository;
    @Mock
    private SysUserOrgRepository sysUserOrgRepository;
    @Mock
    private SysDirectLeaderApi sysDirectLeaderApi;
    @Mock
    private SecretCipher secretCipher;
    @Mock
    private SysMessageTemplateRepository sysMessageTemplateRepository;

    /** 当前工作区的有效成员 */
    private final Set<Long> activeMembers = new HashSet<>(List.of(CREATOR, BOB, OPERATOR, DAVE, ERIN,
        PARENT_LEADER, TOP_LEADER));
    /** 部门负责人 */
    private final Map<Long, List<Long>> principals = new HashMap<>();
    /** 部门的上级部门，0 表示顶级 */
    private final Map<Long, Long> parents = Map.of(DEPT, PARENT_DEPT, CHILD_DEPT, DEPT, PARENT_DEPT, TOP_DEPT,
        TOP_DEPT, 0L);
    /** 用户的部门归属 */
    private final Map<Long, SysUserDeptVO> primaryRows = new HashMap<>();

    /** i18n 资源，只登记断言用到的键 */
    private final StaticMessageSource messageSource = new StaticMessageSource();

    /** 被测用例 */
    private SysMessageSceneService service;

    @BeforeEach
    void setUp() {
        messageSource.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messageSource);
        WorkspaceTestSupport.enter(TENANT);
        MessageSceneRegistry registry = new MessageSceneRegistry(List.of(() -> List.of(ORDER, SECURITY)), List.of());
        SysReceiverRuleService receiverRuleService = new SysReceiverRuleService(sysDeptRepository, sysOrgRepository,
            sysPositionRepository, sysRoleRepository, sysUserDeptRepository, sysUserOrgRepository,
            sysUserPositionRepository,
            sysUserRepository, sysDirectLeaderApi);
        SysMessageSceneAssemblerImpl assembler = new SysMessageSceneAssemblerImpl();
        SysMessageSceneTemplateService templateService = new SysMessageSceneTemplateService(
            registry, sysMessageSceneRepository, sysMessageTemplateRepository, new MessageTemplateGuard(messageSource));
        SysMessageSceneReceiverService receiverService = new SysMessageSceneReceiverService(
            registry, sysUserRepository, receiverRuleService, new MessageAddressCipher(secretCipher), assembler);
        service = new SysMessageSceneService(registry, mock(OperationLogRecorder.class, RETURNS_MOCKS),
            sysMessageChannelRepository, sysMessageSceneRepository, assembler, templateService, receiverService);

        lenient().when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection()))
            .thenAnswer(invocation -> {
                Collection<Long> ids = invocation.getArgument(1);
                return ids.stream().filter(activeMembers::contains).toList();
            });
        lenient().when(sysUserDeptRepository.findPrincipalUserIdsByDeptIds(eq(TENANT), anyCollection()))
            .thenAnswer(invocation -> {
                Collection<Long> deptIds = invocation.getArgument(1);
                return deptIds.stream().filter(principals::containsKey)
                    .collect(Collectors.toMap(id -> id, principals::get));
            });
        lenient().when(sysUserDeptRepository.findPrimaryRowsByUserIds(eq(TENANT), anyCollection()))
            .thenAnswer(invocation -> {
                Collection<Long> ids = invocation.getArgument(1);
                return ids.stream().filter(primaryRows::containsKey).map(primaryRows::get).toList();
            });
        lenient().when(sysDeptRepository.findParentIdMapByIds(anyCollection())).thenAnswer(invocation -> {
            Map<Long, Long> result = new HashMap<>();
            Collection<Long> ids = invocation.getArgument(0);
            for (Long id : ids) {
                Long parentId = parents.get(id);
                if (parentId != null && parentId > 0) {
                    result.put(id, parentId);
                }
            }
            return result;
        });
        lenient().when(sysDeptRepository.findEnabledSubtreeIds(anyCollection(), anyBoolean(), anyBoolean()))
            .thenAnswer(invocation -> {
                Set<Long> result = new HashSet<>(invocation.<Collection<Long>>getArgument(0));
                if (invocation.<Boolean>getArgument(2) && result.contains(DEPT)) {
                    result.add(CHILD_DEPT);
                }
                return result;
            });
        lenient().when(sysUserDeptRepository.findUserIdsByDeptIds(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> deptIds = invocation.getArgument(0);
            Set<Long> users = new HashSet<>();
            if (deptIds.contains(DEPT)) {
                users.addAll(List.of(CREATOR, DAVE));
            }
            if (deptIds.contains(CHILD_DEPT)) {
                users.add(ERIN);
            }
            return List.copyOf(users);
        });
        primaryRows.put(CREATOR, deptRow(CREATOR, false));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void referenceChecksKeepRuleNumbersWhenUserIdsAreCombined() {
        List<MessageReceiverRule> rules = List.of(
            rule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.USER, List.of(CREATOR), null),
            rule(ReceiverRuleMode.EXCLUDE, ReceiverRuleType.USER, List.of(99999L), null),
            rule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.USER, List.of(BOB, CREATOR), null));

        BizException ex = assertThrows(BizException.class, () -> service.checkRuleReferences(rules));

        assertEquals("message.rule.reference-invalid", ex.getMessageKey());
        assertEquals(2, ex.getMessageArgs()[0]);
        verify(sysUserRepository).findActiveWorkspaceMemberIds(TENANT, List.of(CREATOR, 99999L, BOB));
    }

    @Test
    void includeRulesAreUnitedAndExcludeRulesSubtracted() {
        List<MessageReceiverRule> rules = List.of(
            rule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.RELATED, null, "creator"),
            rule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.USER, List.of(BOB, OPERATOR, GONE), null),
            rule(ReceiverRuleMode.EXCLUDE, ReceiverRuleType.RELATED, null, ReceiverRuleDTO.OPERATOR));

        MessageReceiverResult result = list(rules, context(null), Map.of(), List.of(), List.of());

        assertEquals(List.of(CREATOR, BOB), result.userIds());
    }

    @Test
    void extraUsersAreMergedAfterExclusionButStillFilteredByMembership() {
        List<MessageReceiverRule> rules = List.of(
            rule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.RELATED, null, "creator"),
            rule(ReceiverRuleMode.EXCLUDE, ReceiverRuleType.RELATED, null, ReceiverRuleDTO.OPERATOR));

        MessageReceiverResult result = list(rules, context(null), Map.of(), List.of(OPERATOR, GONE, CREATOR),
            List.of());

        assertEquals(List.of(CREATOR, OPERATOR), result.userIds());
    }

    @Test
    void rangeLimitsPositionUsersToTheDocumentDepartment() {
        when(sysPositionRepository.findEnabledIdsByWorkspace(TENANT, List.of(10L))).thenReturn(List.of(10L));
        when(sysUserPositionRepository.findUserIdsByPositionIds(List.of(10L))).thenReturn(List.of(BOB, DAVE, ERIN));
        when(sysDeptRepository.findEnabledIdsByWorkspace(TENANT, List.of(DEPT))).thenReturn(List.of(DEPT));
        MessageReceiverRule sameDept = ranged(List.of(10L), ReceiverRange.SAME_DEPT,
            ReceiverRange.BASE_DOCUMENT);

        MessageReceiverResult result = list(List.of(sameDept), context(DEPT), Map.of(), List.of(), List.of());

        assertEquals(List.of(DAVE), result.userIds());
    }

    @Test
    void rangeCanFollowAPersonAndIncludeChildDepartments() {
        when(sysPositionRepository.findEnabledIdsByWorkspace(TENANT, List.of(10L))).thenReturn(List.of(10L));
        when(sysUserPositionRepository.findUserIdsByPositionIds(List.of(10L))).thenReturn(List.of(BOB, DAVE, ERIN));
        MessageReceiverRule rule = ranged(List.of(10L),
            ReceiverRange.SAME_DEPT_AND_CHILD, "creator");

        MessageReceiverResult result = list(List.of(rule), context(null), Map.of(), List.of(), List.of());

        assertEquals(List.of(DAVE, ERIN), result.userIds());
    }

    @Test
    void rangeWithoutDocumentAnchorSkipsTheRule() {
        when(sysPositionRepository.findEnabledIdsByWorkspace(TENANT, List.of(10L))).thenReturn(List.of(10L));
        when(sysUserPositionRepository.findUserIdsByPositionIds(List.of(10L))).thenReturn(List.of(DAVE));
        MessageReceiverRule rule = ranged(List.of(10L), ReceiverRange.SAME_DEPT,
            ReceiverRange.BASE_DOCUMENT);

        MessageReceiverResult result = list(List.of(rule), context(null), Map.of(), List.of(), List.of());

        assertTrue(result.userIds().isEmpty());
        assertIssue(result, 1, "message.receiver.range.missing");
    }

    @Test
    void deptLeaderSkipsDepartmentsWithoutLeadersAndClimbsByLevel() {
        principals.put(PARENT_DEPT, List.of(PARENT_LEADER));
        principals.put(TOP_DEPT, List.of(TOP_LEADER));

        assertEquals(List.of(PARENT_LEADER), list(List.of(leader(ReceiverRuleType.DEPT_LEADER, 1)), context(null),
            Map.of(), List.of(), List.of()).userIds());
        assertEquals(List.of(TOP_LEADER), list(List.of(leader(ReceiverRuleType.DEPT_LEADER, 2)), context(null),
            Map.of(), List.of(), List.of()).userIds());
        assertTrue(list(List.of(leader(ReceiverRuleType.DEPT_LEADER, 3)), context(null), Map.of(), List.of(),
            List.of()).userIds().isEmpty());
    }

    @Test
    void deptLeaderStartsFromTheParentWhenTheBaseIsTheLeader() {
        principals.put(DEPT, List.of(CREATOR));
        principals.put(PARENT_DEPT, List.of(PARENT_LEADER));
        primaryRows.put(CREATOR, deptRow(CREATOR, true));

        MessageReceiverResult result = list(List.of(leader(ReceiverRuleType.DEPT_LEADER, 1)), context(null), Map.of(),
            List.of(), List.of());

        assertEquals(List.of(PARENT_LEADER), result.userIds());
    }

    @Test
    void deptLeaderIgnoresLeadersWhoLeftTheWorkspace() {
        principals.put(PARENT_DEPT, List.of(GONE));
        principals.put(TOP_DEPT, List.of(TOP_LEADER));

        MessageReceiverResult result = list(List.of(leader(ReceiverRuleType.DEPT_LEADER, 1)), context(null), Map.of(),
            List.of(), List.of());

        assertEquals(List.of(TOP_LEADER), result.userIds());
    }

    @Test
    void deptLeaderWalksEveryBasePersonSeparatelyButQueriesEachLevelOnce() {
        principals.put(DEPT, List.of(DAVE));
        principals.put(PARENT_DEPT, List.of(PARENT_LEADER));
        principals.put(TOP_DEPT, List.of(TOP_LEADER));
        primaryRows.put(DAVE, deptRow(DAVE, true));
        MessageReceiverContextDTO context = new MessageReceiverContextDTO(ORDER.code(), TENANT,
            Map.of("creator", List.of(CREATOR, DAVE)), OPERATOR, null, null);

        MessageReceiverResult result = list(List.of(leader(ReceiverRuleType.DEPT_LEADER, 2)), context, Map.of(),
            List.of(), List.of());

        // 以创建人为基准，本部门负责人 DAVE 是第一级，上级部门负责人是第二级；DAVE 本人从上级部门算第一级
        assertEquals(List.of(PARENT_LEADER, TOP_LEADER), result.userIds());
        verify(sysUserDeptRepository, times(2)).findPrincipalUserIdsByDeptIds(eq(TENANT), anyCollection());
    }

    @Test
    void directLeaderUsesTheSharedLookupWithTheDocumentDepartment() {
        when(sysDirectLeaderApi.getDirectLeaders(CREATOR, DEPT, 2)).thenReturn(DirectLeaderResultDTO.found(List.of(TOP_LEADER)));

        MessageReceiverResult result = list(List.of(leader(ReceiverRuleType.DIRECT_LEADER, 2)), context(DEPT),
            Map.of(), List.of(), List.of());

        assertEquals(List.of(TOP_LEADER), result.userIds());
        verify(sysDirectLeaderApi).getDirectLeaders(CREATOR, DEPT, 2);
    }

    @Test
    void ruleWithDeletedRoleIsSkippedWithoutAffectingOtherRules() {
        Map<Long, SysRoleVO> enabled = new HashMap<>();
        enabled.put(50L, SysRoleVO.builder().id(50L).build());
        when(sysRoleRepository.findEnabledVOMapByIds(List.of(50L, 51L))).thenReturn(enabled);
        List<MessageReceiverRule> rules = List.of(
            rule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.ROLE, List.of(50L, 51L), null),
            rule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.RELATED, null, "creator"));

        MessageReceiverResult result = list(rules, context(null), Map.of(), List.of(), List.of());

        assertEquals(List.of(CREATOR), result.userIds());
        assertIssue(result, 1, "message.receiver.reference-invalid");
        verify(sysRoleRepository, never()).findAllocatedUserIdsByRoleIds(anyCollection());
    }

    @Test
    void invalidContactAddressIsSkippedAndValidOnesAreNormalized() {
        MessageReceiverRule contact = new MessageReceiverRule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.CONTACT,
            null, "customerContact", null, null, null, null, null,
            List.of(MessageChannel.EMAIL, MessageChannel.SMS), null);
        Map<String, MessageSendCommandDTO.Contact> contacts = Map.of("customerContact",
            MessageSendCommandDTO.Contact.of("王五", "not-an-email", "138-0013 8000"));

        MessageReceiverResult result = list(List.of(contact), context(null), contacts, List.of(), List.of());

        assertEquals(1, result.externals().size());
        assertEquals("13800138000", result.externals().getFirst().address().value());
        assertIssue(result, 1, "message.receiver.address.invalid");
    }

    @Test
    void externalAddressesAreDeduplicatedByChannelAndAddress() {
        when(secretCipher.decrypt("cipher-1")).thenReturn("Finance@Example.com");
        MessageReceiverRule external = new MessageReceiverRule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.EXTERNAL,
            null, null, null, null, null, null, MessageChannel.EMAIL, null,
            List.of(new MessageReceiverRule.ExternalAddress("a1", "cipher-1", "f****@example.com")));
        List<MessageSendCommandDTO.ExtraReceiver> extras = List.of(
            new MessageSendCommandDTO.ExtraReceiver(MessageChannel.EMAIL, " finance@example.com ", "财务"),
            new MessageSendCommandDTO.ExtraReceiver(MessageChannel.SMS, "finance@example.com", "财务"));

        MessageReceiverResult result = list(List.of(external), context(null), Map.of(), List.of(), extras);

        List<MessageExternalReceiver> externals = result.externals();
        assertEquals(1, externals.size());
        assertEquals("finance@example.com", externals.getFirst().address().value());
        assertIssue(result, null, "message.receiver.address.invalid");
    }

    @Test
    void excludedExternalAddressIsRemoved() {
        when(secretCipher.decrypt("cipher-1")).thenReturn("finance@example.com");
        MessageReceiverRule.ExternalAddress address = new MessageReceiverRule.ExternalAddress("a1", "cipher-1", "m");
        MessageReceiverRule include = new MessageReceiverRule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.EXTERNAL,
            null, null, null, null, null, null, MessageChannel.EMAIL, null, List.of(address));
        MessageReceiverRule exclude = new MessageReceiverRule(ReceiverRuleMode.EXCLUDE, ReceiverRuleType.EXTERNAL,
            null, null, null, null, null, null, MessageChannel.EMAIL, null, List.of(address));

        MessageReceiverResult result = list(List.of(include, exclude), context(null), Map.of(), List.of(), List.of());

        assertTrue(result.externals().isEmpty());
    }

    @Test
    void securitySceneCannotBeDisabled() {
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(SECURITY.code(), "登录提醒", 0,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null)), List.of(), null, null, null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.scene.security.disable", ex.getMessageKey());
    }

    @Test
    void securitySceneCannotDropAllChannels() {
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(SECURITY.code(), "登录提醒", 1, List.of(), List.of(), null, null, null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.scene.security.channels-empty", ex.getMessageKey());
    }

    @Test
    void securitySceneMustKeepAnExternalDefaultChannel() {
        // 平台允许使用邮件，租户只保留站内信时缺少安全场景要求的外部投递渠道
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, SECURITY.code()))
            .thenReturn(scene(null, SECURITY.code(), List.of(new MessageSceneChannel(MessageChannel.IN_APP, null),
                new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), null, null));
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(SECURITY.code(), "登录提醒", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null)), List.of(), null, null, null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.scene.security.undeliverable", ex.getMessageKey());
        verify(sysMessageSceneRepository, never()).save(any());
    }

    @Test
    void securitySceneSavesWithAnEnabledExternalChannel() {
        // 平台允许邮件投递，租户使用已启用的邮件账号即可满足外部投递要求
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, SECURITY.code()))
            .thenReturn(scene(null, SECURITY.code(), List.of(new MessageSceneChannel(MessageChannel.IN_APP, null),
                new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), null, null));
        when(sysMessageChannelRepository.findAll()).thenReturn(List.of(account("smtp-main", MessageChannel.EMAIL)));
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(SECURITY.code(), "登录提醒", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null),
                new SysMessageSceneUpdateDTO.Channel(MessageChannel.EMAIL, "smtp-main")), List.of(), null, null, null, null, null);

        service.updateScene(dto);

        verify(sysMessageSceneRepository).save(any());
    }

    @Test
    void restoringSecuritySceneFollowsTheSavedPlatformChannels() {
        WorkspaceTestSupport.enter(null);
        // 平台当前只配置了站内信，恢复时按代码默认的邮件渠道和默认账号校验
        SysMessageScene savedPlatform = scene(null, SECURITY.code(),
            List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)), null, null);
        when(sysMessageSceneRepository.findById(null, 1L)).thenReturn(savedPlatform);
        when(sysMessageSceneRepository.findBySceneCode(null, SECURITY.code())).thenReturn(savedPlatform);
        when(sysMessageChannelRepository.findAll()).thenReturn(List.of(account("smtp-main", MessageChannel.EMAIL, true)));
        when(sysMessageSceneRepository.removeByIdAndVersion(null, 1L, 0)).thenReturn(true);

        service.restoreScene(1L, 0);

        verify(sysMessageSceneRepository).removeByIdAndVersion(null, 1L, 0);
    }

    @Test
    void restoringSecuritySceneIsRejectedWhenDefaultsCannotDeliver() {
        WorkspaceTestSupport.enter(null);
        // 平台恢复会启用代码默认的邮件渠道，缺少默认邮件账号时应拒绝恢复
        SysMessageScene savedPlatform = scene(null, SECURITY.code(),
            List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)), null, null);
        when(sysMessageSceneRepository.findById(null, 1L)).thenReturn(savedPlatform);
        when(sysMessageSceneRepository.findBySceneCode(null, SECURITY.code())).thenReturn(savedPlatform);
        when(sysMessageChannelRepository.findAll()).thenReturn(List.of());

        BizException ex = assertThrows(BizException.class, () -> service.restoreScene(1L, 0));

        assertEquals("message.scene.channel.default-missing", ex.getMessageKey());
        verify(sysMessageSceneRepository, never()).removeByIdAndVersion(any(), any(), any());
    }

    @Test
    void restoringTenantSecuritySceneRequiresThePlatformRowToBeDeliverable() {
        // 租户恢复继承时按平台配置校验，平台只配置站内信时应拒绝恢复
        SysMessageScene tenantScene = scene(TENANT, SECURITY.code(),
            List.of(new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), null, null);
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, SECURITY.code()))
            .thenReturn(scene(null, SECURITY.code(), List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)), null, null));
        when(sysMessageSceneRepository.findById(TENANT, 1L)).thenReturn(tenantScene);
        when(sysMessageSceneRepository.findBySceneCode(TENANT, SECURITY.code())).thenReturn(tenantScene);

        BizException ex = assertThrows(BizException.class, () -> service.restoreScene(1L, 0));

        assertEquals("message.scene.security.undeliverable", ex.getMessageKey());
        verify(sysMessageSceneRepository, never()).removeByIdAndVersion(any(), any(), any());
    }

    @Test
    void disablingTheOnlyUsableAccountOfASecuritySceneIsRejected() {
        WorkspaceTestSupport.enter(null);
        SysMessageChannel smtp = account("smtp-main", MessageChannel.EMAIL);
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, SECURITY.code()))
            .thenReturn(scene(null, SECURITY.code(), List.of(
                new MessageSceneChannel(MessageChannel.IN_APP, null),
                new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), null, null));
        when(sysMessageChannelRepository.findAll()).thenReturn(List.of(smtp));

        BizException ex = assertThrows(BizException.class, () -> service.assertSecurityDeliverableWithout(smtp));

        assertEquals("message.channel.security.undeliverable", ex.getMessageKey());
    }

    @Test
    void disablingAnAccountUnrelatedToSecurityScenesPasses() {
        WorkspaceTestSupport.enter(null);
        SysMessageChannel smtp = account("smtp-backup", MessageChannel.EMAIL);
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, SECURITY.code()))
            .thenReturn(scene(null, SECURITY.code(), List.of(
                new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), null, null));
        when(sysMessageChannelRepository.findAll()).thenReturn(List.of(smtp, account("smtp-main", MessageChannel.EMAIL)));

        assertDoesNotThrow(() -> service.assertSecurityDeliverableWithout(smtp));
    }

    @Test
    void disablingTheDefaultAccountIsRefusedWhenSecuritySceneInheritsIt() {
        WorkspaceTestSupport.enter(null);
        // 平台未保存场景配置，代码默认的邮件渠道使用此账号
        SysMessageChannel smtp = account("smtp-main", MessageChannel.EMAIL, true);
        when(sysMessageChannelRepository.findAll()).thenReturn(List.of(smtp));

        BizException ex = assertThrows(BizException.class, () -> service.assertSecurityDeliverableWithout(smtp));

        assertEquals("message.channel.security.undeliverable", ex.getMessageKey());
    }

    @Test
    void disablingAnIndirectlyReferencedAccountPassesWhileAnotherUsableChannelRemains() {
        WorkspaceTestSupport.enter(null);
        // 测试数据中有两个默认邮件账号，未绑定账号的邮件渠道仍可使用剩下的一个
        SysMessageChannel smtp = account("smtp-main", MessageChannel.EMAIL, true);
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, SECURITY.code()))
            .thenReturn(scene(null, SECURITY.code(), List.of(
                new MessageSceneChannel(MessageChannel.EMAIL, null)), null, null));
        when(sysMessageChannelRepository.findAll())
            .thenReturn(List.of(smtp, account("smtp-backup", MessageChannel.EMAIL, true)));

        assertDoesNotThrow(() -> service.assertSecurityDeliverableWithout(smtp));
    }

    @Test
    void savingAnIllegalExternalAddressIsRejected() {
        SysMessageReceiverRuleDTO external = new SysMessageReceiverRuleDTO(ReceiverRuleMode.INCLUDE,
            ReceiverRuleType.EXTERNAL, null, null, null, null, null, null, MessageChannel.EMAIL, null,
            List.of(new SysMessageReceiverRuleDTO.ExternalAddress(null, "finance-at-example.com")));
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(ORDER.code(), "订单通过", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null)), List.of(external), null, null, null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.rule.address.invalid", ex.getMessageKey());
        verify(secretCipher, never()).encrypt(anyString());
    }

    @Test
    void savingRuleWithUndeclaredBaseIsRejected() {
        SysMessageReceiverRuleDTO related = new SysMessageReceiverRuleDTO(ReceiverRuleMode.INCLUDE,
            ReceiverRuleType.DEPT_LEADER, null, "approver", null, null, null, 1, null, null, null);
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(ORDER.code(), "订单通过", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null)), List.of(related), null, null, null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.rule.base.invalid", ex.getMessageKey());
    }

    @Test
    void tenantCannotChooseAChannelThePlatformHasNotOpened() {
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(ORDER.code(), "订单通过", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.EMAIL, null)), List.of(), null, null, null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.scene.channel.not-open", ex.getMessageKey());
    }

    @Test
    void tenantCannotEnableAChannelALinkedTemplateLacks() {
        SysMessageScene platform = scene(null, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null),
            new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), null, null);
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, ORDER.code())).thenReturn(platform);
        when(sysMessageChannelRepository.findAll()).thenReturn(List.of(account("smtp-main", MessageChannel.EMAIL)));
        when(sysMessageTemplateRepository.findVisibleByCodes(TENANT, List.of("t11")))
            .thenReturn(List.of(inAppOnlyTemplate(11L, TENANT)));
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(ORDER.code(), "订单通过", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null),
                new SysMessageSceneUpdateDTO.Channel(MessageChannel.EMAIL, "smtp-main")), List.of(), List.of("t11"), "t11",
            null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.template.scene-conflict", ex.getMessageKey());
        assertEquals("模板11", ex.getMessageArgs()[1]);
        assertEquals("message.template.channel.missing", ((BizException) ex.getCause()).getMessageKey());
        verify(sysMessageSceneRepository, never()).save(any());
    }

    @Test
    void presetTemplateMustCoverTheChannelsWhileItIsTheDefault() {
        SysMessageScene platform = scene(null, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null),
            new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), null, null);
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, ORDER.code())).thenReturn(platform);
        when(sysMessageChannelRepository.findAll()).thenReturn(List.of(account("smtp-main", MessageChannel.EMAIL)));
        when(sysMessageTemplateRepository.findByCode(null, ORDER.code())).thenReturn(inAppOnlyTemplate(null, null));
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(ORDER.code(), "订单通过", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null),
                new SysMessageSceneUpdateDTO.Channel(MessageChannel.EMAIL, "smtp-main")), List.of(), null, null, null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.template.scene-conflict", ex.getMessageKey());
        assertEquals("预置模板", ex.getMessageArgs()[1]);
    }

    @Test
    void smsAccountMustMatchTheLinkedTemplate() {
        WorkspaceTestSupport.enter(null);
        SysMessageTemplate template = inAppOnlyTemplate(11L, null);
        template.getContents().put(MessageChannel.SMS, Map.of("zh-CN", new MessageTemplateContent(null, null,
            null, "订单已审核", "SMS_1", "某某科技", null)));
        template.setSmsChannelCode("aliyun-sms");
        when(sysMessageChannelRepository.findAll()).thenReturn(List.of(account("tencent-sms", MessageChannel.SMS)));
        when(sysMessageTemplateRepository.findVisibleByCodes(null, List.of("t11"))).thenReturn(List.of(template));
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(ORDER.code(), "订单通过", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.SMS, "tencent-sms")), List.of(), List.of("t11"), "t11",
            null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.template.scene-conflict", ex.getMessageKey());
        assertEquals("message.template.sms.account-mismatch", ((BizException) ex.getCause()).getMessageKey());
    }

    @Test
    void tenantCannotLinkATemplateOutsideItsWorkspaceAndThePlatform() {
        // 仓储只返回本工作区和平台的模板，其他租户的编码查不到
        when(sysMessageTemplateRepository.findVisibleByCodes(TENANT, List.of("t12"))).thenReturn(List.of());
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(ORDER.code(), "订单通过", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null)), List.of(), List.of("t12"), null,
            null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.scene.template.invalid", ex.getMessageKey());
    }

    @Test
    void defaultTemplateMustBeOneOfTheLinkedTemplates() {
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(ORDER.code(), "订单通过", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null)), List.of(), List.of("t11"), "t12",
            null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.scene.template.default-invalid", ex.getMessageKey());
    }

    @Test
    void reopeningAPlatformChannelChecksTheTemplatesOfTenantConfigs() {
        WorkspaceTestSupport.enter(null);
        SysMessageTemplate platformTemplate = inAppOnlyTemplate(11L, null);
        platformTemplate.getContents().put(MessageChannel.EMAIL,
            Map.of("zh-CN", MessageTemplateContent.of("订单已审核", "<p>订单已审核</p>")));
        // 租户之前保存过邮件，平台关闭后不生效；平台重新开放时租户自己的模板缺少邮件内容
        SysMessageScene tenantScene = scene(TENANT, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null),
            new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), List.of("t21"), "t21");
        when(sysMessageChannelRepository.findAll()).thenReturn(List.of(account("smtp-main", MessageChannel.EMAIL)));
        when(sysMessageTemplateRepository.findVisibleByCodes(null, List.of("t11"))).thenReturn(List.of(platformTemplate));
        when(sysMessageTemplateRepository.findVisibleByCodes(TENANT, List.of("t21")))
            .thenReturn(List.of(inAppOnlyTemplate(21L, TENANT)));
        when(sysMessageSceneRepository.findTenantScenesBySceneCode(ORDER.code())).thenReturn(List.of(tenantScene));
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(ORDER.code(), "订单通过", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null),
                new SysMessageSceneUpdateDTO.Channel(MessageChannel.EMAIL, "smtp-main")), List.of(), List.of("t11"), "t11",
            null, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.updateScene(dto));

        assertEquals("message.template.tenant-conflict", ex.getMessageKey());
        assertEquals(TENANT, ex.getMessageArgs()[0]);
        verify(sysMessageSceneRepository, never()).save(any());
    }

    @Test
    void tenantFollowsThePlatformAssociationUntilItSetsItsOwn() {
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, ORDER.code()))
            .thenReturn(scene(null, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)), List.of("t11"), "t11"));

        SysMessageSceneVO inherited = service.getScene(ORDER.code());
        assertTrue(inherited.templateInherited());
        assertEquals(ORDER.code(), inherited.presetTemplateCode());
        assertEquals(List.of("t11"), inherited.templateCodes());
        assertEquals("t11", inherited.defaultTemplateCode());

        when(sysMessageSceneRepository.findBySceneCode(TENANT, ORDER.code()))
            .thenReturn(scene(TENANT, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)), List.of(), null));
        SysMessageSceneVO own = service.getScene(ORDER.code());
        assertFalse(own.templateInherited());
        assertEquals(List.of(), own.templateCodes());
        assertNull(own.defaultTemplateCode());
    }

    @Test
    void restoringThePresetDefaultKeepsTheLinkedTemplates() {
        SysMessageScene saved = scene(TENANT, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)),
            List.of("t11"), "t11");
        saved.setVersion(3);
        when(sysMessageSceneRepository.findBySceneCode(TENANT, ORDER.code())).thenReturn(saved);
        when(sysMessageTemplateRepository.findVisibleByCodes(TENANT, List.of("t11")))
            .thenReturn(List.of(inAppOnlyTemplate(11L, TENANT)));
        when(sysMessageSceneRepository.update(any())).thenReturn(true);
        // 默认模板传预置模板的编码，与不传相同
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(ORDER.code(), "订单通过", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null)), List.of(), List.of("t11", ORDER.code()),
            ORDER.code(), null, 1L, 3);

        service.updateScene(dto);

        ArgumentCaptor<SysMessageScene> updated = ArgumentCaptor.forClass(SysMessageScene.class);
        verify(sysMessageSceneRepository).update(updated.capture());
        assertEquals(List.of("t11"), updated.getValue().getTemplateCodes());
        assertNull(updated.getValue().getDefaultTemplateCode());
    }

    @Test
    void tenantRestoringInheritanceFollowsThePlatformAssociationAgain() {
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, ORDER.code()))
            .thenReturn(scene(null, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)), List.of("t11"), "t11"));
        SysMessageScene saved = scene(TENANT, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)),
            List.of("t21"), "t21");
        saved.setVersion(3);
        when(sysMessageSceneRepository.findBySceneCode(TENANT, ORDER.code())).thenReturn(saved);
        // 恢复继承后按平台的关联检查，平台模板同样要满足租户开启的渠道
        when(sysMessageTemplateRepository.findVisibleByCodes(TENANT, List.of("t11")))
            .thenReturn(List.of(inAppOnlyTemplate(11L, null)));
        when(sysMessageSceneRepository.update(any())).thenReturn(true);
        SysMessageSceneUpdateDTO dto = new SysMessageSceneUpdateDTO(ORDER.code(), "订单通过", 1,
            List.of(new SysMessageSceneUpdateDTO.Channel(MessageChannel.IN_APP, null)), List.of(), null, null, null, 1L, 3);

        service.updateScene(dto);

        ArgumentCaptor<SysMessageScene> updated = ArgumentCaptor.forClass(SysMessageScene.class);
        verify(sysMessageSceneRepository).update(updated.capture());
        assertNull(updated.getValue().getTemplateCodes());
        assertNull(updated.getValue().getDefaultTemplateCode());
    }

    @Test
    void newTemplateIsAppendedToTheInheritedAssociationWithTheSameDefault() {
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, ORDER.code()))
            .thenReturn(scene(null, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)), List.of("t11"), "t11"));

        service.linkTemplate(ORDER, inAppOnlyTemplate(21L, TENANT));

        ArgumentCaptor<SysMessageScene> saved = ArgumentCaptor.forClass(SysMessageScene.class);
        verify(sysMessageSceneRepository).save(saved.capture());
        assertEquals(TENANT, saved.getValue().getTenantId());
        assertEquals(List.of("t11", "t21"), saved.getValue().getTemplateCodes());
        assertEquals("t11", saved.getValue().getDefaultTemplateCode());
        assertEquals(List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)), saved.getValue().getChannels());
    }

    @Test
    void newTemplateMissingAnEnabledChannelIsNotLinked() {
        lenient().when(sysMessageSceneRepository.findBySceneCode(null, ORDER.code()))
            .thenReturn(scene(null, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null),
                new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), null, null));

        BizException ex = assertThrows(BizException.class,
            () -> service.linkTemplate(ORDER, inAppOnlyTemplate(21L, TENANT)));

        assertEquals("message.template.scene-conflict", ex.getMessageKey());
        verify(sysMessageSceneRepository, never()).save(any());
    }

    @Test
    void editingAPlatformTemplateChecksTenantsThatInheritItsAssociation() {
        WorkspaceTestSupport.enter(null);
        SysMessageTemplate template = inAppOnlyTemplate(11L, null);
        template.getContents().put(MessageChannel.SMS, Map.of("zh-CN", new MessageTemplateContent(null, null,
            null, "订单已审核", "SMS_1", "某某科技", null)));
        template.setSmsChannelCode("aliyun-sms");
        SysMessageScene platform = scene(null, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null),
            new MessageSceneChannel(MessageChannel.SMS, "aliyun-sms")), List.of("t11"), "t11");
        SysMessageScene tenantScene = scene(TENANT, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null),
            new MessageSceneChannel(MessageChannel.SMS, "tencent-sms")), null, null);
        when(sysMessageSceneRepository.findByTemplateCode(null, "t11")).thenReturn(List.of(platform));
        when(sysMessageSceneRepository.findTenantScenesBySceneCode(ORDER.code())).thenReturn(List.of(tenantScene));

        BizException ex = assertThrows(BizException.class, () -> service.checkTemplateUsages(template));

        assertEquals("message.template.tenant-conflict", ex.getMessageKey());
        assertEquals("message.template.sms.account-mismatch", ((BizException) ex.getCause()).getMessageKey());
    }

    @Test
    void editingAPresetChecksTheScenesReferencingIt() {
        WorkspaceTestSupport.enter(null);
        SysMessageTemplate preset = inAppOnlyTemplate(null, null);
        preset.getContents().put(MessageChannel.IN_APP, Map.of("zh-CN",
            MessageTemplateContent.of("订单 {{orderNo}}", "订单已审核")));

        BizException ex = assertThrows(BizException.class, () -> service.checkTemplateUsages(preset));

        assertEquals("message.template.scene-conflict", ex.getMessageKey());
        assertEquals("message.template.field.error", ((BizException) ex.getCause()).getMessageKey());
    }

    @Test
    void presetThatIsNotTheDefaultNeedNotCoverTheChannels() {
        WorkspaceTestSupport.enter(null);
        SysMessageScene platform = scene(null, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null),
            new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), List.of("t11"), "t11");
        when(sysMessageSceneRepository.findBySceneCode(null, ORDER.code())).thenReturn(platform);

        assertDoesNotThrow(() -> service.checkTemplateUsages(inAppOnlyTemplate(null, null)));
    }

    @Test
    void savedAssociationsThatNoLongerFitAreListedWithoutThrowing() {
        WorkspaceTestSupport.enter(null);
        SysMessageTemplate preset = inAppOnlyTemplate(null, null);
        preset.getContents().put(MessageChannel.EMAIL, new HashMap<>(Map.of("zh-CN",
            MessageTemplateContent.of("订单已审核", "<p>订单已审核</p>"))));
        SysMessageScene platform = scene(null, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null),
            new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), null, null);
        SysMessageScene tenantScene = scene(TENANT, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null),
            new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main")), List.of("t11", "t99"), "t11");
        when(sysMessageSceneRepository.findAll()).thenReturn(List.of(platform, tenantScene));
        when(sysMessageTemplateRepository.findAll()).thenReturn(List.of(preset, inAppOnlyTemplate(11L, TENANT)));

        List<MessageTemplateIssue> issues = service.listAllTemplateIssues();

        assertEquals(List.of("t11", "t99"), issues.stream().map(MessageTemplateIssue::templateCode).toList());
        assertTrue(issues.stream().allMatch(issue -> TENANT.equals(issue.tenantId())
            && ORDER.code().equals(issue.sceneCode())));
        assertEquals("message.template.channel.missing", issues.get(0).reason());
        assertEquals("message.scene.template.invalid", issues.get(1).reason());
        verify(sysMessageSceneRepository, times(1)).findAll();
        verify(sysMessageTemplateRepository, times(1)).findAll();
        verify(sysMessageSceneRepository, never()).findBySceneCode(any(), anyString());
        verify(sysMessageSceneRepository, never()).findTenantScenesBySceneCode(anyString());
        verify(sysMessageTemplateRepository, never()).findVisibleByCodes(any(), anyCollection());
        verify(sysMessageTemplateRepository, never()).findByCode(any(), anyString());
    }

    @Test
    void presetThatStillFitsProducesNoIssue() {
        WorkspaceTestSupport.enter(null);
        SysMessageScene platform = scene(null, List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)), null, null);
        when(sysMessageSceneRepository.findAll()).thenReturn(List.of(platform));
        when(sysMessageTemplateRepository.findAll()).thenReturn(List.of(inAppOnlyTemplate(null, null)));

        assertTrue(service.listAllTemplateIssues().isEmpty());
        verify(sysMessageSceneRepository, times(1)).findAll();
        verify(sysMessageTemplateRepository, times(1)).findAll();
    }

    @Test
    void tenantTemplateTakesPrecedenceOverSameCodePlatformTemplateInBatchIssueCheck() {
        WorkspaceTestSupport.enter(null);
        SysMessageTemplate platformTemplate = inAppOnlyTemplate(11L, null);
        platformTemplate.getContents().put(MessageChannel.EMAIL, new HashMap<>(Map.of("zh-CN",
            MessageTemplateContent.of("订单已审核", "<p>订单已审核</p>"))));
        SysMessageTemplate tenantTemplate = inAppOnlyTemplate(11L, TENANT);
        List<MessageSceneChannel> bothChannels = List.of(
            new MessageSceneChannel(MessageChannel.IN_APP, null),
            new MessageSceneChannel(MessageChannel.EMAIL, "smtp-main"));
        SysMessageScene platform = scene(null, bothChannels, List.of("t11"), "t11");
        SysMessageScene tenantScene = scene(TENANT, bothChannels, List.of("t11"), "t11");
        when(sysMessageSceneRepository.findAll()).thenReturn(List.of(platform, tenantScene));
        when(sysMessageTemplateRepository.findAll()).thenReturn(List.of(platformTemplate, tenantTemplate));

        List<MessageTemplateIssue> issues = service.listAllTemplateIssues();

        assertEquals(1, issues.size());
        assertEquals(TENANT, issues.getFirst().tenantId());
        assertEquals("t11", issues.getFirst().templateCode());
        assertEquals("message.template.channel.missing", issues.getFirst().reason());
    }

    private static SysMessageScene scene(Long tenantId, List<MessageSceneChannel> channels, List<String> templateCodes,
                                         String defaultTemplateCode) {
        return scene(tenantId, ORDER.code(), channels, templateCodes, defaultTemplateCode);
    }

    private static SysMessageScene scene(Long tenantId, String sceneCode, List<MessageSceneChannel> channels,
                                         List<String> templateCodes, String defaultTemplateCode) {
        SysMessageScene scene = new SysMessageScene();
        scene.setId(1L);
        scene.setVersion(0);
        scene.setTenantId(tenantId);
        scene.setSceneCode(sceneCode);
        scene.setName("订单通过");
        scene.setStatus(1);
        scene.setChannels(channels);
        scene.setTemplateCodes(templateCodes);
        scene.setDefaultTemplateCode(defaultTemplateCode);
        return scene;
    }

    private static SysMessageTemplate inAppOnlyTemplate(Long id, Long tenantId) {
        SysMessageTemplate template = new SysMessageTemplate();
        template.setId(id);
        template.setTenantId(tenantId);
        template.setCode(id == null ? ORDER.code() : "t" + id);
        template.setName(id == null ? "预置模板" : "模板" + id);
        template.setLocales(List.of("zh-CN"));
        template.setDefaultLocale("zh-CN");
        Map<MessageChannel, Map<String, MessageTemplateContent>> contents = new EnumMap<>(MessageChannel.class);
        contents.put(MessageChannel.IN_APP, new HashMap<>(Map.of("zh-CN",
            MessageTemplateContent.of("订单已审核", "订单已审核"))));
        template.setContents(contents);
        return template;
    }

    private static SysMessageChannel account(String code, MessageChannel type) {
        return account(code, type, false);
    }

    private static SysMessageChannel account(String code, MessageChannel type, boolean defaultAccount) {
        SysMessageChannel account = new SysMessageChannel();
        account.setCode(code);
        account.setChannelType(type.name());
        account.setStatus(1);
        account.setIsDefault(defaultAccount ? 1 : 0);
        return account;
    }

    private MessageReceiverResult list(List<MessageReceiverRule> rules, MessageReceiverContextDTO context,
                                       Map<String, MessageSendCommandDTO.Contact> contacts, List<Long> extraUsers,
                                       List<MessageSendCommandDTO.ExtraReceiver> extraReceivers) {
        return service.listReceivers(ORDER, rules, context, contacts, extraUsers, extraReceivers);
    }

    private static MessageReceiverContextDTO context(Long anchorDeptId) {
        return new MessageReceiverContextDTO(ORDER.code(), TENANT, Map.of("creator", List.of(CREATOR)), OPERATOR, null,
            anchorDeptId);
    }

    private static MessageReceiverRule rule(ReceiverRuleMode mode, ReceiverRuleType type, List<Long> ids,
                                            String base) {
        return new MessageReceiverRule(mode, type, ids, base, null, null, null, null, null, null, null).normalized();
    }

    private static MessageReceiverRule ranged(List<Long> ids, ReceiverRange range,
                                              String rangeBase) {
        return new MessageReceiverRule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.POSITION, ids, null, range, rangeBase, null, null, null,
            null, null).normalized();
    }

    private static MessageReceiverRule leader(ReceiverRuleType type, int level) {
        return new MessageReceiverRule(ReceiverRuleMode.INCLUDE, type, null, "creator", null, null, null, level, null,
            null, null).normalized();
    }

    private static SysUserDeptVO deptRow(Long userId, boolean principal) {
        SysUserDeptVO row = new SysUserDeptVO();
        row.setUserId(userId);
        row.setDeptId(DEPT);
        row.setPrimaryFlag(1);
        row.setPrincipalFlag(principal ? 1 : 0);
        return row;
    }

    private static void assertIssue(MessageReceiverResult result, Integer position, String key) {
        List<MessageReceiverIssue> issues = result.issues();
        assertTrue(issues.stream().anyMatch(issue -> java.util.Objects.equals(issue.position(), position)
            && issue.messageKey().equals(key)), "expected issue %s at %s, got %s".formatted(key, position, issues));
    }
}
