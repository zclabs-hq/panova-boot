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

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.*;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.MessageReceiverContextDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageAssembler;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageDeliveryQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageManualSendDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateTestDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageDeliveryReceiverVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageDeliveryStatsVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageDeliveryVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingViewVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.*;
import cn.zclabs.panova.modules.system.domain.enums.MessageInboxKind;
import cn.zclabs.panova.modules.system.domain.enums.MessageReceiverType;
import cn.zclabs.panova.modules.system.domain.event.MessageInboxChangedEvent;
import cn.zclabs.panova.modules.system.domain.event.MessageQueuedEvent;
import cn.zclabs.panova.modules.system.domain.model.*;
import cn.zclabs.panova.modules.system.domain.policy.MessageContentPolicy;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import cn.zclabs.panova.modules.system.domain.setting.UserPreferenceSetting;
import cn.zclabs.panova.modules.system.domain.valueobject.*;
import cn.zclabs.panova.modules.system.infrastructure.message.*;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageChannelDeliveryMode;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageContentFormat;
import com.google.common.collect.Iterables;
import com.google.common.primitives.Ints;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 管理业务、手动发送和公告消息，后台在所属工作区准备投递
 * 接收人展开、渲染和投递写入统一处理，渠道错误局部失败，共同错误使整条消息失败
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysMessageService {

    /**
     * 手动发送时填写外部邮箱或手机号需要的按钮权限
     */
    public static final String SEND_EXTERNAL_PERMISSION = "sys:message-record:send-external";

    /**
     * 业务键的最大长度，与表字段一致
     */
    static final int BIZ_KEY_MAX = 192;

    /**
     * 准备中超过这个时长仍未完成，视为执行者已退出，由下一次领取接手；准备只执行本库读写和本地渲染
     */
    private static final Duration PREPARE_STALE = Duration.ofMinutes(5);

    /**
     * 接收人名称的最大长度，与表字段一致
     */
    private static final int RECEIVER_NAME_MAX = 100;

    /**
     * 渠道的处理顺序
     */
    private static final List<MessageChannel> CHANNEL_ORDER = List.of(
        MessageChannel.IN_APP, MessageChannel.EMAIL, MessageChannel.SMS,
        MessageChannel.WECOM, MessageChannel.FEISHU, MessageChannel.DINGTALK);

    /**
     * 内部用户接收邮件、短信时要求已验证的身份类型；外部地址不要求验证
     */
    private static final List<IdentityType> ADDRESS_IDENTITY_TYPES = List.of(IdentityType.EMAIL, IdentityType.PHONE);

    /**
     * 群机器人投递记录的去重键和地址前缀
     */
    private static final String BOT_KEY_PREFIX = "bot:";

    /**
     * 邮件跳转链接在前端的中转路由，登录后按路由名称打开对应页面
     */
    private static final String MESSAGE_LINK_PATH = "/message-link";

    /**
     * 中转路由读取目标路由名称的查询参数，业务参数与它同名时忽略
     */
    private static final String ROUTE_PARAM = "route";

    private final MessageChannelRegistry messageChannelRegistry;
    private final MessageSceneRegistry messageSceneRegistry;

    private final OperationLogRecorder operationLog;

    private final SysIdentityRepository sysIdentityRepository;
    private final SysMessageChannelRepository sysMessageChannelRepository;
    private final SysMessageDeliveryRepository sysMessageDeliveryRepository;
    private final SysMessageRepository sysMessageRepository;
    private final SysMessageSceneRepository sysMessageSceneRepository;
    private final SysTenantRepository sysTenantRepository;
    private final SysUserRepository sysUserRepository;

    private final SysMessageAssembler sysMessageAssembler;

    private final SysFileService sysFileService;
    private final SysMessageSceneService sysMessageSceneService;
    private final SysMessageTemplateService sysMessageTemplateService;
    private final SysSettingRuntimeService sysSettingRuntimeService;
    private final SysSettingValueService sysSettingValueService;
    private final SysUserPreferenceService sysUserPreferenceService;

    private final ApplicationEventPublisher eventPublisher;
    private final MessageAddressCipher messageAddressCipher;
    private final MessageHtmlSanitizer messageHtmlSanitizer;
    private final MessageTemplateRenderer messageTemplateRenderer;
    private final MessageVariableFormatter messageVariableFormatter;

    private final MessageTemplateGuard messageTemplateGuard;

    /**
     * 业务发送：在业务自己的事务中写入一条消息，业务回滚时一起回滚；同一工作区、同一场景下业务键重复时返回原消息，
     * 不再写入；变量按场景声明校验，接收人到点准备时才展开
     *
     * @param command 发送参数
     * @return {@link Long} 消息 ID
     * @throws BizException 场景不存在、业务键或变量不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @BizTransactional
    public Long send(MessageSendCommandDTO command) {
        // 1. 校验场景、业务键、变量和人员参数
        MessageSceneDefinition definition = messageSceneRegistry.requireScene(command.sceneCode());
        if (definition == SysNoticeMessageSceneProvider.MANUAL) {
            throw BizException.i18n("message.send.scene-manual");
        }
        String bizKey = StringUtils.trimToNull(command.bizKey());
        if (bizKey == null || bizKey.length() > BIZ_KEY_MAX) {
            throw BizException.i18n("message.send.biz-key.invalid", BIZ_KEY_MAX);
        }
        validateVariables(definition, command.variables());
        validatePeople(definition, command);

        // 2. 业务键已经发过时直接返回原消息
        Long tenantId = UserContextHolder.tenantId();
        Long existingId = findSentId(tenantId, definition.code(), bizKey);
        if (existingId != null) {
            return existingId;
        }

        // 3. 保存业务数据和附件清单，接收人到点准备时再展开
        SysMessage message = newMessage(definition, MessageSourceType.BUSINESS, bizKey, command.sendAt());
        message.setTemplateCode(command.templateCode());
        message.setSourceId(command.sourceId());
        message.setVariables(command.variables());
        message.setRelated(command.related());
        message.setContacts(storeContacts(command.contacts()));
        message.setExtraReceivers(new MessageExtraReceivers(command.userIds(), storeAddresses(command.receivers())));
        message.setRequestedChannels(command.channels().isEmpty() ? null
            : CHANNEL_ORDER.stream().filter(command.channels()::contains).toList());
        message.setAnchorOrgId(command.anchorOrgId());
        message.setAnchorDeptId(command.anchorDeptId());
        message.setAction(definition.action() == null ? null
            : new MessageAction(definition.action().route(), command.actionParams()));
        listAttachmentFiles(tenantId, command.attachmentIds());
        message.setAttachmentFileIds(command.attachmentIds());
        if (command.operatorId() != null) {
            message.setOperatorId(command.operatorId());
        }
        return saveMessage(message);
    }

    /**
     * 手动发送：本次范围、渠道和正文只保存在这条消息上，不修改公共场景；渠道限定在手动发送场景当前开启的范围内
     * 预约发送时到点再按保存的范围展开人员
     *
     * @param sendDTO 发送内容
     * @return {@link Long} 消息 ID
     * @throws BizException 场景停用、渠道不可用、范围或正文不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @BizTransactional
    public Long sendManual(SysMessageManualSendDTO sendDTO) {
        // 1. 场景启用，选择的渠道都在场景当前开放的范围内
        MessageSceneDefinition definition = SysNoticeMessageSceneProvider.MANUAL;
        MessageSceneRuntime scene = sysMessageSceneService.getRuntimeScene(definition.code());
        if (!scene.enabled()) {
            throw BizException.i18n("message.manual.scene-disabled");
        }
        List<MessageChannel> channels = CHANNEL_ORDER.stream().filter(sendDTO.channels()::contains).toList();
        if (channels.isEmpty()) {
            throw BizException.i18n("message.manual.channels.empty");
        }
        MessageManualContent.Sms sms = channels.contains(MessageChannel.SMS) ? manualSms(sendDTO.sms()) : null;
        SysMessageSceneService.checkUsableChannels(scene, channels);

        // 2. 外部地址会把内容发到系统之外，和普通发送分开授权
        boolean hasExternal = sendDTO.receiverRules().stream()
            .anyMatch(rule -> rule != null && rule.type() == ReceiverRuleType.EXTERNAL);
        if (hasExternal && !StpUtil.hasPermission(SEND_EXTERNAL_PERMISSION)) {
            throw BizException.i18n(ResultCode.FORBIDDEN, "message.manual.external-forbidden");
        }

        // 3. 标题和正文清洗后检查长度，正文不能只有空白
        String title = StringUtils.trim(sendDTO.title());
        if (MessageContentPolicy.length(title) > MessageContentPolicy.IN_APP_TITLE_MAX) {
            throw BizException.i18n("message.manual.title.too-long", MessageContentPolicy.IN_APP_TITLE_MAX);
        }
        String content = messageHtmlSanitizer.sanitize(sendDTO.content());
        String summary = MessageHtmlSanitizer.toPlainText(content);
        if (summary.isEmpty()) {
            throw BizException.i18n("message.manual.content.empty");
        }
        if (MessageContentPolicy.length(content) > MessageContentPolicy.EMAIL_BODY_MAX) {
            throw BizException.i18n("message.manual.content.too-long", MessageContentPolicy.EMAIL_BODY_MAX);
        }

        // 4. 范围、渠道和正文只保存在这条消息上
        SysMessage message = newMessage(definition, MessageSourceType.MANUAL, "manual:%s".formatted(UuidUtils.uuid()),
            sendDTO.sendAt());
        message.setTitle(title);
        message.setReceiverRulesOverride(sysMessageSceneService.listManualRules(sendDTO.receiverRules()));
        message.setRequestedChannels(channels);
        message.setManualContent(new MessageManualContent(title, content,
            MessageContentPolicy.truncate(summary, MessageContentPolicy.IN_APP_BODY_MAX), sms));
        Long messageId = saveMessage(message);
        operationLog.execute(messageId, null)
            .record("system.operation.message.send");
        return messageId;
    }

    /**
     * 按场景渲染并保存真实测试发送的消息和投递
     * 缺失变量使用示例值，外部地址须授权，不展开规则接收人或携带附件
     *
     * @param templateId 模板 ID，须是场景的可用模板
     * @param testDTO    场景、渠道、接收人和变量取值
     * @return {@link List} 已保存并领取的投递
     * @throws BizException 场景不可测试、模板不可用、渠道不可用、没有接收人或变量不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @BizTransactional
    public List<SysMessageDelivery> createTestDeliveries(Long templateId, SysMessageTemplateTestDTO testDTO) {
        // 1. 校验场景、模板和渠道
        MessageSceneDefinition definition = messageSceneRegistry.requireScene(testDTO.sceneCode());
        if (definition == SysNoticeMessageSceneProvider.MANUAL) {
            throw BizException.i18n("message.send.scene-manual");
        }
        String templateCode = sysMessageTemplateService.getTestTemplateCode(definition, templateId);
        MessageSceneRuntime scene = sysMessageSceneService.getRuntimeScene(definition.code());
        if (!scene.enabled()) {
            throw BizException.i18n("message.test.scene-disabled");
        }
        List<MessageChannel> channels = CHANNEL_ORDER.stream()
            .filter(channel -> channel.requiresAccount() && testDTO.channels().contains(channel)).toList();
        if (channels.isEmpty()) {
            throw BizException.i18n("message.test.channels.external-only");
        }
        SysMessageSceneService.checkUsableChannels(scene, channels);

        // 2. 校验接收人，纯群机器人渠道测试允许不传个人或外部地址；外部地址须授权
        List<Long> userIds = testDTO.userIds() == null ? List.of() : testDTO.userIds().stream().distinct().toList();
        List<MessageSendCommandDTO.ExtraReceiver> receivers = testDTO.addresses() == null ? List.of()
            : testDTO.addresses().stream()
            .map(address -> new MessageSendCommandDTO.ExtraReceiver(address.channel(), StringUtils.trim(address.address()), null))
            .toList();
        if (userIds.isEmpty() && receivers.isEmpty()) {
            Map<String, SysMessageChannel> accounts = deliveryAccounts(scene, channels);
            Map<MessageChannel, String> codes = channelAccounts(scene, accounts);
            if (!channels.stream().allMatch(channel -> isBotAccount(accounts.get(codes.get(channel))))) {
                throw BizException.i18n("message.test.receivers.empty");
            }
        }
        if (!receivers.isEmpty() && !StpUtil.hasPermission(SEND_EXTERNAL_PERMISSION)) {
            throw BizException.i18n(ResultCode.FORBIDDEN, "message.manual.external-forbidden");
        }

        // 3. 变量用填写值覆盖示例值，表格变量只用示例值
        Map<String, Object> variables = SysMessageTemplateService.sampleVariables(definition);
        if (testDTO.variables() != null) {
            Set<String> tables = definition.tableVariables();
            testDTO.variables().forEach((name, value) -> {
                if (tables.contains(name) || StringUtils.isBlank(value)) {
                    return;
                }

                variables.put(name, value.trim());
            });
        }
        validateVariables(definition, variables);

        // 4. 按正式发送的流程展开接收人，测试来源独立标记
        SysMessage message = newMessage(definition, MessageSourceType.TEST, "test:%s".formatted(UuidUtils.uuid()), null);
        message.setTemplateCode(templateCode);
        message.setVariables(variables);
        message.setReceiverRulesOverride(List.of());
        message.setExtraReceivers(new MessageExtraReceivers(userIds, storeAddresses(receivers)));
        message.setRequestedChannels(channels);
        if (definition.action() != null) {
            message.setAction(new MessageAction(definition.action().route(), Map.of()));
        }

        // 5. 先提交测试记录，再由投递服务调用渠道，避免实际发送后没有记录
        sysMessageRepository.save(message);
        List<SysMessageDelivery> deliveries = prepareDeliveries(message, Instant.now());
        Instant claimedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        deliveries.forEach(delivery -> {
            if (delivery.getStatus() == MessageDeliveryStatus.PENDING) {
                delivery.setStatus(MessageDeliveryStatus.SENDING);
            }
            delivery.setUpdatedAt(claimedAt);
        });
        sysMessageDeliveryRepository.saveAll(deliveries);
        deliveries.forEach(message::recordDelivery);
        summarize(message, deliveries);
        VersionChecks.assertUpdated(sysMessageRepository.update(message));
        return deliveries;
    }

    /**
     * 公告发布或提醒时写入一条消息：接收人已由公告服务按公告范围和阅读情况算好，不再按场景规则展开；
     * 渠道限定在场景当前开放的范围内；同一业务键重复调用返回原消息，不重复发送
     *
     * @param definition   发布提醒或未读提醒场景
     * @param sourceType   来源：发布提醒为公告，未读提醒为业务事件
     * @param announcement 公告
     * @param bizKey       业务键
     * @param channels     本次选择的渠道
     * @param userIds      接收人
     * @return {@link Long} 消息 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public Long sendAnnouncement(MessageSceneDefinition definition, MessageSourceType sourceType,
                                 SysAnnouncement announcement, String bizKey, List<MessageChannel> channels,
                                 Collection<Long> userIds) {
        // 1. 同一业务键已经发过时直接返回原消息
        Long existingId = findSentId(UserContextHolder.tenantId(), definition.code(), bizKey);
        if (existingId != null) {
            return existingId;
        }

        // 2. 公告标题、编号、发布部门和摘要作为模板变量，渠道只保留场景当前开放的
        // 没有摘要时传空字符串，显示什么由模板的区段决定；不传 null，区段外直接引用摘要的已保存模板仍能渲染
        List<MessageChannel> available = sysMessageSceneService.getRuntimeScene(definition.code()).usableChannels();
        SysMessage message = newMessage(definition, sourceType, bizKey, null);
        message.setTitle(announcement.getTitle());
        if (sourceType == MessageSourceType.ANNOUNCEMENT) {
            message.setSentAt(announcement.getPublishedAt());
        }
        message.setSourceId(announcement.getId());
        message.setPriority(announcement.getUrgency());
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("title", announcement.getTitle());
        variables.put("announcementNo", StringUtils.defaultString(announcement.getAnnouncementNo()));
        variables.put("publishDeptName", StringUtils.defaultString(announcement.getPublishDeptName()));
        if (definition.variables().stream().anyMatch(variable -> "summary".equals(variable.name()))) {
            variables.put("summary", StringUtils.defaultString(announcement.getSummary()));
        }
        message.setVariables(variables);
        message.setExtraReceivers(new MessageExtraReceivers(List.copyOf(userIds), List.of()));
        message.setRequestedChannels(CHANNEL_ORDER.stream()
            .filter(channel -> channels.contains(channel) && available.contains(channel)).toList());
        message.setAction(new MessageAction(SysNoticeMessageSceneProvider.ANNOUNCEMENT_ROUTE,
            Map.of("announcementId", String.valueOf(announcement.getId()))));
        return saveMessage(message);
    }

    /**
     * 取消尚未开始准备的消息；已经开始准备或已经结束的消息不能取消
     *
     * @param id 消息 ID
     * @throws BizException 消息不存在或已开始处理时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @BizTransactional
    public void cancelMessage(Long id) {
        Long tenantId = UserContextHolder.tenantId();
        if (sysMessageRepository.updateCanceled(tenantId, id)) {
            operationLog.execute(id, null)
                .record("system.operation.message.cancel");
            return;
        }
        if (sysMessageRepository.findById(tenantId, id) == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "message.record.not-found");
        }
        throw BizException.i18n("message.record.cancel-denied");
    }

    /**
     * 修改手动预约的发送时间；只改时间，范围、渠道和正文保持创建时的内容
     *
     * @param id              消息 ID
     * @param sendAt          新的发送时间，须晚于当前时间
     * @param expectedVersion 预期乐观锁版本号
     * @throws BizException 时间已过、消息不存在、不是手动预约、已开始处理或版本冲突时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @BizTransactional
    public void rescheduleMessage(Long id, Instant sendAt, Integer expectedVersion) {
        // 1. 校验乐观锁版本并禁止改到过去时间
        int version = VersionChecks.requireVersion(expectedVersion);
        if (!sendAt.isAfter(Instant.now())) {
            throw BizException.i18n("message.record.send-at.past");
        }

        // 2. 只有尚未开始准备且版本匹配的手动预约可以改
        Long tenantId = UserContextHolder.tenantId();
        if (sysMessageRepository.updateScheduledSendAt(tenantId, id, sendAt, version)) {
            operationLog.execute(id, null)
                .record("system.operation.message.reschedule");
            return;
        }

        // 3. 区分不存在、版本冲突与状态不允许
        SysMessage existing = sysMessageRepository.findById(tenantId, id);
        if (existing == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "message.record.not-found");
        }
        VersionChecks.assertMatches(existing.getVersion(), version);
        throw BizException.i18n("message.record.reschedule-denied");
    }

    /**
     * 分页查询当前工作区的发送记录，场景名称取当前工作区的显示名称
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 发送记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public RPage<SysMessageVO> pageMessages(SysMessageQueryDTO queryDTO) {
        Long tenantId = checkedRecordTenant(queryDTO);
        RPage<SysMessageVO> page = sysMessageRepository.findPage(tenantId, queryDTO);
        if (page.data().isEmpty()) {
            return page;
        }
        // 跨租户查看时仍按当前工作区显示场景名，已卸载的场景回退到原编码
        Set<String> codes = page.data().stream().map(SysMessageVO::getSceneCode)
            .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, String> saved = sysMessageSceneRepository.findNames(UserContextHolder.tenantId(), codes);
        Map<String, String> names = new HashMap<>();
        for (String code : codes) {
            messageSceneRegistry.findScene(code).ifPresent(scene -> names.put(code,
                Objects.requireNonNullElseGet(saved.get(code), () -> I18nUtils.getMessage(scene.nameKey()))));
        }
        Set<Long> tenantIds = page.data().stream().map(SysMessageVO::getTenantId)
            .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> tenantNames = tenantIds.isEmpty() ? Map.of() : sysTenantRepository.findByIds(tenantIds).stream()
            .collect(Collectors.toMap(SysTenant::getId, SysTenant::getName));
        page.data().forEach(message -> {
            Long messageTenantId = message.getTenantId();
            message.setSceneName(names.getOrDefault(message.getSceneCode(), message.getSceneCode()));
            message.setTenantName(messageTenantId == null ? null : tenantNames.get(messageTenantId));
            message.setWritable(Objects.equals(messageTenantId, UserContextHolder.tenantId()));
        });
        return page;
    }

    /**
     * 分页返回接收人及各渠道投递，地址脱敏
     * 关键字匹配内部用户资料，完整邮箱和手机号按发送时的规范化标识匹配
     *
     * @param id       消息 ID
     * @param queryDTO 分页、关键字、渠道和状态
     * @return {@link RPage} 接收人及其投递
     * @throws BizException 消息不存在时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public RPage<SysMessageDeliveryReceiverVO> pageDeliveryReceivers(Long id, SysMessageDeliveryQueryDTO queryDTO) {
        // 1. 确认消息属于当前工作区，将关键字转换为内部用户和外部地址的匹配条件
        Long tenantId = getReadableRecord(id).getTenantId();
        String keyword = StringUtils.trimToNull(queryDTO.getKeyword());
        List<Long> userIds = keyword == null ? List.of() : sysUserRepository.findIdsByKeyword(keyword);
        List<String> receiverKeys = keyword == null ? List.of() : Stream.of(MessageChannel.EMAIL, MessageChannel.SMS)
            .map(channel -> MessageAddress.of(channel, keyword))
            .filter(Objects::nonNull)
            .map(SysMessageService::externalKey)
            .toList();

        // 2. 先按接收人分页，再批量读取当前页各渠道的投递和内部用户资料
        RPage<String> page = sysMessageDeliveryRepository.findReceiverKeyPage(tenantId, id, queryDTO, keyword, userIds,
            receiverKeys);
        Map<String, List<SysMessageDeliveryVO>> deliveries = sysMessageDeliveryRepository.findVOMapByReceiverKeys(
            tenantId, id, page.data());
        Set<Long> receiverUserIds = deliveries.values().stream()
            .map(rows -> rows.getFirst().userId())
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        Map<Long, SysUserVO> users = receiverUserIds.isEmpty() ? Map.of()
            : sysUserRepository.findVOMapByIds(receiverUserIds);

        // 3. 每个接收人合并为一项，外部接收人保留发送时记录的名称
        return page.map(key -> {
            List<SysMessageDeliveryVO> rows = deliveries.getOrDefault(key, List.of());
            SysMessageDeliveryVO first = Iterables.getFirst(rows, null);
            Long userId = first == null ? null : first.userId();
            SysUserVO user = userId == null ? null : users.get(userId);
            return SysMessageDeliveryReceiverVO.builder().receiverKey(key).userId(userId)
                .receiverName(first == null ? null : first.receiverName())
                .account(user == null ? null : user.getAccount())
                .deliveries(rows)
                .build();
        });
    }

    /**
     * 一条消息的投递统计：接收人数，以及按渠道和状态的投递数
     *
     * @param id 消息 ID
     * @return {@link SysMessageDeliveryStatsVO} 统计
     * @throws BizException 消息不存在时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public SysMessageDeliveryStatsVO getDeliveryStats(Long id) {
        Long tenantId = getReadableRecord(id).getTenantId();
        return sysMessageDeliveryRepository.findStats(tenantId, id);
    }

    /**
     * 锁住业务键后查找已发出的消息；并发提交同一业务键时，后到的请求等前一个事务结束再查
     *
     * @param tenantId  工作区，平台为空
     * @param sceneCode 场景编码
     * @param bizKey    业务键
     * @return {@link Long} 已有消息的 ID，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private Long findSentId(Long tenantId, String sceneCode, String bizKey) {
        sysMessageRepository.lockBizKey(tenantId, sceneCode, bizKey);
        SysMessage existing = sysMessageRepository.findByBizKey(tenantId, sceneCode, bizKey);
        return existing == null ? null : existing.getId();
    }

    /**
     * 领取各工作区到点的待准备消息，以及准备中断的消息；在平台身份下执行
     *
     * @param limit 本次最多领取的条数
     * @return {@link List} 领取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @BizTransactional
    public List<MessageClaim> claimDueMessages(int limit) {
        return sysMessageRepository.updateClaimDue(limit, PREPARE_STALE);
    }

    /**
     * 在消息所属工作区内，以同一事务展开接收人、渲染内容并写入投递汇总
     * 渠道问题局部失败，共同问题使消息失败；已被其他执行者准备完成时跳过
     *
     * @param claim 领取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @BizTransactional
    public void prepareMessage(MessageClaim claim) {
        SysMessage message = sysMessageRepository.findClaimed(claim.id());
        if (message == null) {
            return;
        }

        // 1. 生成投递并汇总，共同问题使整条消息失败
        List<SysMessageDelivery> deliveries;
        try {
            deliveries = prepareDeliveries(message, Instant.now());
            sysMessageDeliveryRepository.saveAll(deliveries);
            deliveries.forEach(message::recordDelivery);
            summarize(message, deliveries);
        } catch (BizException ex) {
            deliveries = List.of();
            message.setStatus(MessageStatus.FAILED);
            message.setLastError(I18nUtils.getMessage(ex));
        }
        VersionChecks.assertUpdated(sysMessageRepository.update(message));

        // 2. 提交后通知收件人刷新站内信，并唤醒发送
        Set<Long> inboxUsers = deliveries.stream()
            .filter(delivery -> delivery.getChannel() == MessageChannel.IN_APP
                && delivery.getStatus() == MessageDeliveryStatus.SUCCEEDED)
            .map(SysMessageDelivery::getUserId)
            .collect(Collectors.toSet());
        if (!inboxUsers.isEmpty()) {
            eventPublisher.publishEvent(MessageInboxChangedEvent.builder()
                .tenantId(message.getTenantId())
                .userIds(inboxUsers)
                .kind(MessageInboxKind.MESSAGE)
                .bizKey(message.getBizKey())
                .build());
        }
        if (deliveries.stream().anyMatch(delivery -> delivery.getStatus() == MessageDeliveryStatus.PENDING)) {
            eventPublisher.publishEvent(new MessageQueuedEvent());
        }
    }

    /**
     * 按当前的渠道账号、通用模板和消息设置重新渲染一条失败的投递，接收人、手动正文和短信参数沿用原消息；
     * 内部用户重新读取已验证的地址和偏好，地址已不是已验证状态时这条投递改为跳过
     *
     * @param message 所属消息
     * @param failed  失败的投递
     * @return {@link SysMessageDelivery} 重新渲染的投递，ID 沿用原投递，尚未保存
     * @throws BizException 场景已停用、接收人已不存在或仍然渲染失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public SysMessageDelivery rerenderDelivery(SysMessage message, SysMessageDelivery failed) {
        MessageDeliveryPreparation prepare = newPrepare(message, prepareConfig(message), List.of(failed.getChannel()), Instant.now());
        boolean originalBot = isBotReceiverKey(failed.getReceiverKey());
        MessageChannelDeliveryMode currentMode = prepare.deliveryModes().get(failed.getChannel());
        if (currentMode != null && (currentMode == MessageChannelDeliveryMode.BOT) != originalBot) {
            throw BizException.i18n("message.delivery.retry.mode-mismatch");
        }
        SysMessageDelivery delivery = originalBot
            ? prepareBotDelivery(prepare, failed.getChannel())
            : prepareDelivery(prepare, failed.getChannel(), recipientOf(prepare, failed), new HashSet<>());
        if (delivery.getStatus() == MessageDeliveryStatus.FAILED) {
            throw BizException.i18n("message.delivery.retry.failed", delivery.getLastError());
        }
        delivery.setId(failed.getId());
        return delivery;
    }

    /**
     * 创建消息的共同字段；计划发送时间为空或已过去时立即发送
     *
     * @param definition 场景定义
     * @param sourceType 来源
     * @param bizKey     业务键
     * @param sendAt     计划发送时间，可为空
     * @return {@link SysMessage} 未保存的消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static SysMessage newMessage(MessageSceneDefinition definition, MessageSourceType sourceType,
                                         String bizKey, Instant sendAt) {
        Instant now = Instant.now();
        Instant planned = sendAt == null || sendAt.isBefore(now) ? now : sendAt;
        UserContext user = UserContextHolder.peek();
        return SysMessage.builder()
            .tenantId(UserContextHolder.tenantId())
            .sourceType(sourceType)
            .sceneCode(definition.code())
            .category(definition.category())
            .priority(definition.priority())
            .bizKey(bizKey)
            .operatorId(user == null ? null : user.userId())
            .sendAt(planned)
            .status(planned.isAfter(now) ? MessageStatus.SCHEDULED : MessageStatus.PENDING)
            .receiverCount(0)
            .successCount(0)
            .failedCount(0)
            .build();
    }

    /**
     * 保存消息，并在事务提交后唤醒后台准备
     *
     * @param message 消息
     * @return {@link Long} 消息 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private Long saveMessage(SysMessage message) {
        sysMessageRepository.save(message);
        eventPublisher.publishEvent(new MessageQueuedEvent());
        return message.getId();
    }

    /**
     * 按场景声明校验业务变量：只能传声明过的变量，取值能按类型格式化；null 表示没有值，供模板区段判断
     *
     * @param definition 场景定义
     * @param variables  业务变量
     * @throws BizException 变量未声明或取值不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private void validateVariables(MessageSceneDefinition definition, Map<String, Object> variables) {
        Map<String, MessageSceneDefinition.Variable> declared = definition.variables().stream()
            .collect(Collectors.toMap(MessageSceneDefinition.Variable::name, Function.identity()));
        variables.forEach((name, value) -> {
            MessageSceneDefinition.Variable variable = declared.get(name);
            if (variable == null) {
                throw BizException.i18n("message.send.variable.undeclared", name);
            }
            if (value == null) {
                return;
            }
            if (variable.type() == MessageVariableType.TABLE) {
                messageVariableFormatter.toTable(variable, value);
            } else {
                messageVariableFormatter.format(variable, value, Locale.SIMPLIFIED_CHINESE, TimeZones.DEFAULT_ZONE);
            }
        });
    }

    /**
     * 校验邮件附件的数量、总大小、工作区归属和可读性，任一不满足则整封邮件拒绝发送
     *
     * @param tenantId 消息所在工作区，平台为空
     * @param fileIds  附件文件 ID
     * @return {@link List} 附件文件，顺序与清单一致
     * @throws BizException 文件不可用或超过上限时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public List<SysFile> listAttachmentFiles(Long tenantId, List<Long> fileIds) {
        return fileIds.isEmpty() ? List.of()
            : listAttachmentFiles(tenantId, fileIds, sysSettingValueService.getMessageSetting(tenantId));
    }

    /**
     * 使用本次发送的消息设置校验附件
     *
     * @param tenantId 工作区
     * @param fileIds  非空附件清单
     * @param setting  当前工作区的消息设置
     * @return {@link List} 按清单顺序排列的附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private List<SysFile> listAttachmentFiles(Long tenantId, List<Long> fileIds, MessageSetting setting) {
        // 1. 数量不超过上限
        if (fileIds.size() > setting.attachmentMaxCount()) {
            throw BizException.i18n("message.attachment.too-many", setting.attachmentMaxCount());
        }

        // 2. 一次查出全部文件，按清单顺序找出第一个不可用的
        Map<Long, SysFile> found = sysFileService.getInternalFileMap(fileIds, tenantId);
        fileIds.stream().filter(fileId -> !found.containsKey(fileId)).findFirst().ifPresent(fileId -> {
            throw BizException.i18n("message.attachment.unavailable", fileId);
        });
        List<SysFile> files = fileIds.stream().map(found::get).toList();

        // 3. 总大小不超过上限
        long total = files.stream().mapToLong(SysFile::getSizeBytes).sum();
        if (total > setting.attachmentMaxTotalBytes()) {
            throw BizException.i18n("message.attachment.too-large", setting.attachmentMaxTotalMb());
        }
        return files;
    }

    /**
     * 校验手动发送的短信配置：账号须是启用的短信账号，模板编号和签名必填，参数名不能为空
     *
     * @param smsDTO 短信配置
     * @return {@link MessageManualContent.Sms} 保存的短信配置
     * @throws BizException 缺少配置或账号不可用时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private MessageManualContent.Sms manualSms(SysMessageManualSendDTO.Sms smsDTO) {
        if (smsDTO == null) {
            throw BizException.i18n("message.manual.sms.required");
        }

        String code = StringUtils.trim(smsDTO.channelCode());
        SysMessageChannel account = sysMessageChannelRepository.findByCode(code);
        if (account == null || !account.belongsTo(MessageChannel.SMS) || !account.enabled()) {
            throw BizException.i18n("message.manual.sms.account-invalid", Objects.toString(code, Chars.PLACEHOLDER));
        }

        Map<String, String> params = new LinkedHashMap<>();
        smsDTO.params().forEach((name, value) -> {
            if (StringUtils.isBlank(name)) {
                throw BizException.i18n("message.manual.sms.param-invalid");
            }
            params.put(name.trim(), Objects.toString(value, Chars.EMPTY));
        });

        return new MessageManualContent.Sms(code, StringUtils.trim(smsDTO.templateCode()), StringUtils.trim(smsDTO.signName()),
            params);
    }

    /**
     * 业务传入的人员基准和外部联系人，编码必须是场景声明过的；额外补充的外部地址在保存时再校验格式
     *
     * @param definition 场景定义
     * @param command    发送参数
     * @throws BizException 编码未声明时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static void validatePeople(MessageSceneDefinition definition, MessageSendCommandDTO command) {
        Set<String> relatedCodes = definition.relatedUsers().stream().map(MessageSceneDefinition.RelatedUser::code)
            .collect(Collectors.toSet());
        command.related().keySet().stream().filter(code -> !relatedCodes.contains(code)).findFirst().ifPresent(code -> {
            throw BizException.i18n("message.send.related.undeclared", code);
        });
        Set<String> contacts = definition.contacts().stream().map(MessageSceneDefinition.Contact::code)
            .collect(Collectors.toSet());
        command.contacts().keySet().stream().filter(code -> !contacts.contains(code)).findFirst().ifPresent(code -> {
            throw BizException.i18n("message.send.contact.undeclared", code);
        });
    }

    /**
     * 外部联系人的地址加密保存；格式不正确的地址也照原样加密，准备时由接收人计算记录原因
     *
     * @param contacts 联系人，键为联系人编码
     * @return {@link Map} 保存的联系人
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private Map<String, MessageStoredContact> storeContacts(Map<String, MessageSendCommandDTO.Contact> contacts) {
        Map<String, MessageStoredContact> stored = new LinkedHashMap<>();
        contacts.forEach((code, contact) -> stored.put(code, MessageStoredContact.builder()
            .name(contact.name())
            .emailCipher(messageAddressCipher.encrypt(contact.email()))
            .emailMask(mask(MessageChannel.EMAIL, contact.email()))
            .phoneCipher(messageAddressCipher.encrypt(contact.phone()))
            .phoneMask(mask(MessageChannel.SMS, contact.phone()))
            .locale(contact.locale())
            .build()));
        return stored;
    }

    /**
     * 业务补入的外部地址规范化后加密保存
     *
     * @param receivers 外部地址
     * @return {@link List} 保存的地址
     * @throws BizException 地址格式不正确时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private List<MessageExtraReceivers.Address> storeAddresses(List<MessageSendCommandDTO.ExtraReceiver> receivers) {
        return receivers.stream().map(receiver -> {
            MessageAddress address = MessageAddress.of(receiver.channel(), receiver.address());
            if (address == null) {
                throw BizException.i18n("message.send.address.invalid",
                    MessageDisplayNames.channel(receiver.channel()));
            }
            return new MessageExtraReceivers.Address(address.channel(), messageAddressCipher.encrypt(address.value()),
                address.mask(), StringUtils.trimToNull(receiver.name()));
        }).toList();
    }

    /**
     * 地址脱敏值；格式不正确时为空
     *
     * @param channel 渠道
     * @param raw     原始地址
     * @return {@link String} 脱敏值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static String mask(MessageChannel channel, String raw) {
        MessageAddress address = MessageAddress.of(channel, raw);
        return address == null ? null : address.mask();
    }

    /**
     * 展开接收人，逐个渠道、逐个接收人准备投递
     *
     * @param message 消息
     * @param now     准备时间
     * @return {@link List} 投递
     * @throws BizException 场景无效、没有可用渠道或没有接收人时，整条消息失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private List<SysMessageDelivery> prepareDeliveries(SysMessage message, Instant now) {
        // 1. 确定本次准备的渠道
        List<MessageChannel> requested = null;
        if (message.getSourceType() == MessageSourceType.ANNOUNCEMENT) {
            // 公告的站内渠道只提示前端刷新公告，阅读状态记在公告个人记录上，不另建站内信
            requested = message.getRequestedChannels() == null ? List.of() : message.getRequestedChannels().stream()
                .filter(channel -> channel != MessageChannel.IN_APP).toList();
            if (requested.isEmpty()) {
                return List.of();
            }
        }
        MessageSceneConfig config = prepareConfig(message);
        MessageDeliveryPreparation prepare = newPrepare(message, config, requested, now);

        // 2. 展开接收人；全部渠道均为群机器人时无需具体接收人，其余情况没有接收人时整条消息失败
        if (prepare.channels().stream().allMatch(prepare::isBotChannel)) {
            return prepare.channels().stream().map(channel -> prepareBotDelivery(prepare, channel)).toList();
        }

        MessageReceiverResult receivers = listReceivers(config, message);
        if (receivers.empty()) {
            if (receivers.issues().isEmpty()) {
                throw BizException.i18n("message.prepare.no-receiver");
            }
            String issues = receivers.issues().stream()
                .map(issue -> I18nUtils.getMessage(issue.messageKey(), issue.args().toArray()))
                .collect(Collectors.joining(I18nUtils.getMessage("message.prepare.no-receiver-separator")));
            throw BizException.i18n("message.prepare.no-receiver-detail", issues);
        }
        List<MessageDeliveryPreparation.Recipient> recipients = listRecipients(prepare, receivers, message);

        // 3. 逐个渠道生成投递；群机器人渠道只发一条汇总投递，外部地址只走对应渠道且同地址去重
        List<SysMessageDelivery> deliveries = new ArrayList<>();
        for (MessageChannel channel : prepare.channels()) {
            if (prepare.isBotChannel(channel)) {
                deliveries.add(prepareBotDelivery(prepare, channel));
                continue;
            }
            Set<String> addressKeys = new HashSet<>();
            for (MessageDeliveryPreparation.Recipient recipient : recipients) {
                boolean external = recipient.type() == MessageReceiverType.EXTERNAL;
                if (external && (recipient.address().channel() != channel || !addressKeys.add(recipient.address().key()))) {
                    continue;
                }
                deliveries.add(prepareDelivery(prepare, channel, recipient, addressKeys));
            }
        }
        return deliveries;
    }

    /**
     * 读取一次准备共用的数据：场景、渠道账号、模板、邮件页眉页脚、附件和跳转链接
     *
     * @param message  消息
     * @param config   当前工作区的场景配置
     * @param channels 只准备这些渠道，为空时按消息要求的渠道或场景开启的渠道
     * @param now      准备时间
     * @return {@link MessageDeliveryPreparation} 准备上下文
     * @throws BizException 场景无效或没有可用渠道时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private MessageDeliveryPreparation newPrepare(SysMessage message, MessageSceneConfig config,
                                                  List<MessageChannel> channels, Instant now) {
        // 1. 检查场景当前是否启用
        MessageSceneDefinition definition = config.definition();
        MessageSceneRuntime scene = sysMessageSceneService.runtimeFor(config);
        if (!scene.enabled()) {
            throw BizException.i18n("message.prepare.scene-disabled");
        }

        // 2. 渠道优先用调用方指定的，其次是消息要求的，都没有时取场景开启的全部渠道
        List<MessageChannel> targets = Objects.requireNonNullElseGet(channels,
            () -> Objects.requireNonNullElseGet(message.getRequestedChannels(),
                () -> CHANNEL_ORDER.stream().filter(scene.usableChannels()::contains).toList()));
        if (targets.isEmpty()) {
            throw BizException.i18n("message.prepare.no-channel");
        }
        Map<String, SysMessageChannel> deliveryAccounts = deliveryAccounts(scene, targets);
        Map<MessageChannel, String> accounts = channelAccounts(scene, deliveryAccounts);
        Map<MessageChannel, String> accountNames = new EnumMap<>(MessageChannel.class);
        Map<MessageChannel, MessageChannelDeliveryMode> deliveryModes = new EnumMap<>(MessageChannel.class);
        accounts.forEach((channel, code) -> {
            SysMessageChannel account = StringUtils.isBlank(code) ? null : deliveryAccounts.get(code);
            if (account != null) {
                accountNames.put(channel, account.getName());
                deliveryModes.put(channel, messageChannelRegistry.deliveryMode(account));
            }
        });
        // 3. 邮件共用的公司名称、Logo 和附件；附件不可用只让邮件投递失败，不影响其他渠道
        MessageSetting setting = sysSettingValueService.getMessageSetting(message.getTenantId());
        String companyName = StringUtils.getIfBlank(setting.emailCompanyName(), () -> companyName(message.getTenantId()));
        SysFile logo = targets.contains(MessageChannel.EMAIL)
            ? sysFileService.getMessageLogo(setting, message.getTenantId())
            : null;
        BizException attachmentError = null;
        if (targets.contains(MessageChannel.EMAIL) && !message.getAttachmentFileIds().isEmpty()) {
            try {
                listAttachmentFiles(message.getTenantId(), message.getAttachmentFileIds(), setting);
            } catch (BizException ex) {
                attachmentError = ex;
            }
        }
        return MessageDeliveryPreparation.builder()
            .message(message)
            .definition(definition)
            .template(message.manual() ? null
                : sysMessageTemplateService.sendTemplateFor(config, message.getTemplateCode()))
            .channels(targets)
            .accounts(accounts)
            .accountNames(accountNames)
            .deliveryModes(deliveryModes)
            .companyName(companyName)
            .systemName(systemName())
            .brand(new MessageEmailBrand(companyName, logo != null, StringUtils.trimToNull(setting.emailFooter())))
            .logo(logo)
            .attachmentError(attachmentError)
            .actionUrl(actionUrl(message, setting))
            .now(now)
            .build();
    }

    /**
     * 邮件中的跳转链接：系统访问地址加前端中转路由，登录后打开场景声明的页面；没有访问地址或场景没有跳转时为空
     *
     * @param message 消息
     * @param setting 消息设置
     * @return {@link String} 跳转链接
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static String actionUrl(SysMessage message, MessageSetting setting) {
        MessageAction action = message.getAction();
        String baseUrl = setting.baseUrl();
        if (action == null || StringUtils.isBlank(action.route()) || StringUtils.isBlank(baseUrl)) {
            return null;
        }

        StringBuilder url = new StringBuilder(baseUrl).append(MESSAGE_LINK_PATH)
            .append(Chars.QUESTION_MARK).append(ROUTE_PARAM).append(Chars.EQUALS)
            .append(URLEncoder.encode(action.route(), StandardCharsets.UTF_8));

        // 忽略空值和同名路由参数，避免覆盖中转页的目标路由
        action.params().forEach((name, value) -> {
            if (value == null || ROUTE_PARAM.equals(name)) {
                return;
            }

            url.append(Chars.AMPERSAND).append(URLEncoder.encode(name, StandardCharsets.UTF_8)).append(Chars.EQUALS)
                .append(URLEncoder.encode(String.valueOf(value), StandardCharsets.UTF_8));
        });

        return url.toString();
    }

    /**
     * 一次读取目标渠道的账号配置，驱动根据配置判断是群机器人还是个人应用
     *
     * @param scene   场景当前的渠道配置
     * @param targets 本次投递的渠道
     * @return {@link Map} 账号编码与配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private Map<String, SysMessageChannel> deliveryAccounts(MessageSceneRuntime scene, List<MessageChannel> targets) {
        Set<String> codes = new HashSet<>();
        Set<String> defaultTypes = new HashSet<>();
        for (MessageSceneChannelState state : scene.channels()) {
            if (!state.available() || !targets.contains(state.channel()) || !state.channel().requiresAccount()) {
                continue;
            }
            if (state.channelCode() == null) {
                defaultTypes.add(state.channel().name());
            } else {
                codes.add(state.channelCode());
            }
        }
        return sysMessageChannelRepository.findDeliveryAccounts(codes, defaultTypes).stream()
            .collect(Collectors.toMap(SysMessageChannel::getCode, Function.identity()));
    }

    /**
     * 按已加载的账号映射计算场景各渠道的账号编码
     *
     * @param scene            场景配置
     * @param deliveryAccounts 已加载的账号映射
     * @return {@link Map} 渠道到账号编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static Map<MessageChannel, String> channelAccounts(MessageSceneRuntime scene,
                                                               Map<String, SysMessageChannel> deliveryAccounts) {
        Map<String, String> defaults = deliveryAccounts.values().stream()
            .filter(account -> account.defaultAccount() && account.enabled())
            .collect(Collectors.toMap(SysMessageChannel::getChannelType, SysMessageChannel::getCode, (first, _) -> first));
        return scene.channels().stream()
            .filter(MessageSceneChannelState::available)
            .collect(Collectors.toMap(MessageSceneChannelState::channel, channel -> {
                String code = channel.channelCode();
                if (code == null && channel.channel().requiresAccount()) {
                    code = defaults.get(channel.channel().name());
                }
                return Objects.toString(code, Chars.EMPTY);
            }, (first, _) -> first, () -> new EnumMap<>(MessageChannel.class)));
    }

    /**
     * 一次准备共用配置，重试时按目标工作区重新读取
     *
     * @param message 待发送的消息
     * @return {@link MessageSceneConfig} 场景和配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private MessageSceneConfig prepareConfig(SysMessage message) {
        MessageSceneDefinition definition = messageSceneRegistry.findScene(message.getSceneCode())
            .orElseThrow(() -> BizException.i18n("message.prepare.scene-missing", message.getSceneCode()));
        MessageSceneConfig config = sysMessageSceneService.getConfig(definition);
        if (!Objects.equals(config.tenantId(), message.getTenantId())) {
            throw BizException.i18n("common.row.not-accessible");
        }
        return config;
    }

    /**
     * 按保存的范围或当前生效的场景规则展开接收人；手动发送和测试发送使用消息上保存的范围
     *
     * @param config  场景配置
     * @param message 消息
     * @return {@link MessageReceiverResult} 接收人
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private MessageReceiverResult listReceivers(MessageSceneConfig config, SysMessage message) {
        MessageSceneDefinition definition = config.definition();
        if (message.getSourceType() == MessageSourceType.ANNOUNCEMENT) {
            // 1. 公告直接使用发布时确定的人员，接收人可能来自各投放租户
            return MessageReceiverResult.builder()
                .userIds(message.getExtraReceivers().userIds())
                .externals(List.of())
                .issues(List.of())
                .build();
        }

        // 2. 其他消息优先使用本次保存的规则，否则读取场景当前的生效规则
        List<MessageReceiverRule> rules = Objects.requireNonNullElseGet(message.getReceiverRulesOverride(),
            () -> sysMessageSceneService.listEffectiveRules(definition, config.saved()));

        // 3. 解密联系人和额外地址，与人员基准一起交给接收人规则计算
        MessageReceiverContextDTO context = sysMessageAssembler.toReceiverContext(message);
        Map<String, MessageSendCommandDTO.Contact> contacts = new LinkedHashMap<>();
        message.getContacts().forEach((code, contact) -> contacts.put(code, MessageSendCommandDTO.Contact.builder()
            .name(contact.name())
            .email(messageAddressCipher.decrypt(contact.emailCipher()))
            .phone(messageAddressCipher.decrypt(contact.phoneCipher()))
            .locale(contact.locale())
            .build()));
        List<MessageSendCommandDTO.ExtraReceiver> extras = message.getExtraReceivers().addresses().stream()
            .map(address -> new MessageSendCommandDTO.ExtraReceiver(address.channel(),
                messageAddressCipher.decrypt(address.cipher()), address.name()))
            .toList();
        return sysMessageSceneService.listReceivers(definition, rules, context, contacts,
            message.getExtraReceivers().userIds(), extras);
    }

    /**
     * 把接收人整理成准备投递所需的信息：内部用户取个人偏好中的语言和时区，以及已验证的邮箱和手机号；
     * 外部地址使用联系人语言和默认时区
     *
     * @param prepare   准备上下文
     * @param receivers 接收人
     * @param message   消息
     * @return {@link List} 接收人，内部用户在前
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private List<MessageDeliveryPreparation.Recipient> listRecipients(MessageDeliveryPreparation prepare,
                                                                      MessageReceiverResult receivers, SysMessage message) {
        // 1. 内部用户按展开顺序一次读出，已删除的跳过；已验证的邮箱和手机号也一次读出
        Map<Long, SysUser> users = sysUserRepository.findByIds(receivers.userIds()).stream()
            .collect(Collectors.toMap(SysUser::getId, Function.identity()));
        Map<Long, Map<MessageChannel, String>> verified = listVerifiedAddresses(prepare, users.keySet());
        UserPreferenceSetting baseline = sysUserPreferenceService.getCurrentBaseline();
        Stream<MessageDeliveryPreparation.Recipient> internal = receivers.userIds().stream()
            .map(users::get)
            .filter(Objects::nonNull)
            .map(user -> userRecipient(prepare, user, baseline, verified.getOrDefault(user.getId(), Map.of())));

        // 2. 外部地址使用联系人指定的语言
        Map<String, String> contactLocales = contactLocales(message);
        Stream<MessageDeliveryPreparation.Recipient> external = receivers.externals().stream().map(receiver -> {
            MessageAddress address = receiver.address();
            return MessageDeliveryPreparation.Recipient.builder()
                .type(MessageReceiverType.EXTERNAL)
                .name(receiver.name())
                .locale(localeOf(prepare, contactLocales.get(address.key())))
                .zone(TimeZones.DEFAULT_ZONE)
                .key(externalKey(address))
                .address(address)
                .build();
        });
        return Stream.concat(internal, external).toList();
    }

    /**
     * 读取内部用户已验证的邮箱、手机号以及启用且已绑定的即时通讯平台标识；本次不准备外部渠道时不查询
     *
     * @param prepare 准备上下文
     * @param userIds 用户 ID
     * @return {@link Map} 用户 ID 到各渠道已验证的地址或平台标识，没有记录的用户不在其中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private Map<Long, Map<MessageChannel, String>> listVerifiedAddresses(MessageDeliveryPreparation prepare,
                                                                         Collection<Long> userIds) {
        // 1. 仅站内信等无需渠道账号的投递直接返回空映射
        if (prepare.channels().stream().noneMatch(MessageChannel::requiresAccount)) {
            return Map.of();
        }
        Map<Long, Map<MessageChannel, String>> result = new HashMap<>();

        // 2. 邮件和短信渠道批量读取已验证的联系方式
        boolean needsContact = prepare.channels().stream().anyMatch(MessageChannel::supportsExternalAddress);
        if (needsContact) {
            collectIdentityAddresses(sysIdentityRepository.findVerifiedByUserIds(userIds, ADDRESS_IDENTITY_TYPES), result);
        }

        // 3. 应用直达模式的即时通讯渠道批量读取已启用且完成绑定的平台标识
        List<IdentityType> imTypes = prepare.channels().stream()
            .filter(channel -> channel.isInstantMessaging() && !prepare.isBotChannel(channel))
            .map(SysMessageService::imIdentityType)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        if (!imTypes.isEmpty()) {
            collectIdentityAddresses(sysIdentityRepository.findEnabledVerifiedByUserIds(userIds, imTypes), result);
        }
        return result;
    }

    /**
     * 将已验证的登录身份或平台绑定标识按用户与消息渠道归集到结果映射中
     *
     * @param identities 待归集的身份列表
     * @param result     用户 ID 到各渠道已验证地址或标识的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static void collectIdentityAddresses(List<SysIdentity> identities,
                                                 Map<Long, Map<MessageChannel, String>> result) {
        identities.forEach(identity -> {
            MessageChannel channel = identityChannel(identity.getIdentityType());
            if (channel != null && StringUtils.isNotBlank(identity.getIdentifier())) {
                result.computeIfAbsent(identity.getUserId(), _ -> new EnumMap<>(MessageChannel.class))
                    .put(channel, identity.getIdentifier());
            }
        });
    }

    /**
     * 内部用户接收人：语言和时区取个人偏好；邮箱和手机号已验证时使用身份中的地址，
     * 未验证时保留联系方式，只用于区分跳过原因是“没有地址”还是“未验证”；即时通讯标识取已启用的绑定身份
     *
     * @param prepare  准备上下文
     * @param user     用户
     * @param baseline 工作区偏好默认值
     * @param verified 该用户各渠道已验证的地址与平台标识
     * @return {@link MessageDeliveryPreparation.Recipient} 接收人
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private MessageDeliveryPreparation.Recipient userRecipient(MessageDeliveryPreparation prepare, SysUser user,
                                                               UserPreferenceSetting baseline, Map<MessageChannel, String> verified) {
        UserPreferenceSetting preference = sysUserPreferenceService.getEffectiveSetting(user, baseline);
        ZoneId zone = TimeZones.zoneOrDefault(preference.timeZone());
        String name = MessageDisplayNames.user(user.getRealName(), user.getNickname(), user.getAccount());
        Map<MessageChannel, String> imIdentifiers = new EnumMap<>(MessageChannel.class);
        verified.forEach((channel, identifier) -> {
            if (channel.isInstantMessaging() && StringUtils.isNotBlank(identifier)) {
                imIdentifiers.put(channel, identifier);
            }
        });
        return MessageDeliveryPreparation.Recipient.builder()
            .type(MessageReceiverType.USER)
            .userId(user.getId())
            .name(name)
            .locale(localeOf(prepare, preference.locale()))
            .zone(zone)
            .key(SysMessageDelivery.userKey(user.getId()))
            .email(verified.getOrDefault(MessageChannel.EMAIL, user.getEmail()))
            .phone(verified.getOrDefault(MessageChannel.SMS, user.getPhone()))
            .verifiedChannels(Set.copyOf(verified.keySet()))
            .imIdentifiers(imIdentifiers)
            .build();
    }

    /**
     * 按原投递还原接收人，用于重试：内部用户重新读取当前已验证的地址和偏好，外部地址沿用原来的地址和语言
     *
     * @param prepare  准备上下文
     * @param delivery 原投递
     * @return {@link MessageDeliveryPreparation.Recipient} 接收人
     * @throws BizException 用户已不存在或地址无法读取时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private MessageDeliveryPreparation.Recipient recipientOf(MessageDeliveryPreparation prepare, SysMessageDelivery delivery) {
        // 内部用户重试时重新读取当前资料、偏好和已验证地址
        if (delivery.getReceiverType() == MessageReceiverType.USER) {
            SysUser user = sysUserRepository.findByIds(List.of(delivery.getUserId())).stream().findFirst()
                .orElseThrow(() -> BizException.i18n("message.delivery.retry.receiver-missing"));
            return userRecipient(prepare, user, sysUserPreferenceService.getCurrentBaseline(),
                listVerifiedAddresses(prepare, List.of(user.getId())).getOrDefault(user.getId(), Map.of()));
        }

        // 外部接收人沿用原投递的地址和语言
        MessageAddress address = MessageAddress.of(delivery.getChannel(),
            messageAddressCipher.decrypt(delivery.getAddressCipher()));
        if (address == null) {
            throw BizException.i18n("message.delivery.address-unavailable");
        }
        return MessageDeliveryPreparation.Recipient.builder()
            .type(MessageReceiverType.EXTERNAL)
            .name(delivery.getReceiverName())
            .locale(delivery.getLocale())
            .zone(TimeZones.DEFAULT_ZONE)
            .key(delivery.getReceiverKey())
            .address(address)
            .build();
    }

    /**
     * 外部联系人指定的语言，键为规范化后的地址
     *
     * @param message 消息
     * @return {@link Map} 地址键到语言
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private Map<String, String> contactLocales(SysMessage message) {
        Map<String, String> locales = new HashMap<>();
        message.getContacts().values().stream().filter(contact -> contact.locale() != null)
            .forEach(contact ->
                Stream.of(MessageAddress.of(MessageChannel.EMAIL, messageAddressCipher.decrypt(contact.emailCipher())),
                        MessageAddress.of(MessageChannel.SMS, messageAddressCipher.decrypt(contact.phoneCipher())))
                    .filter(Objects::nonNull)
                    .forEach(address -> locales.putIfAbsent(address.key(), contact.locale())));
        return locales;
    }

    /**
     * 接收人使用的语言：手动发送只有一份正文，记录接收人自己的语言；模板消息使用模板已选语言，不在其中时用默认语言
     *
     * @param prepare 准备上下文
     * @param locale  接收人的语言，可为空
     * @return {@link String} 语言代码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static String localeOf(MessageDeliveryPreparation prepare, String locale) {
        if (prepare.template() == null) {
            return locale != null && MessageTemplateGuard.SUPPORTED_LOCALES.contains(locale) ? locale
                : MessageTemplateGuard.SUPPORTED_LOCALES.getFirst();
        }
        return prepare.template().localeFor(locale);
    }

    /**
     * 准备一个接收人在一个渠道上的投递；渠道未开启、缺少地址、内部用户的地址未验证或地址与前面的接收人重复时跳过；
     * 渲染出错只记为本投递准备失败
     *
     * @param prepare     准备上下文
     * @param channel     渠道
     * @param recipient   接收人
     * @param addressKeys 本渠道已经使用的地址，同一地址只发一份
     * @return {@link SysMessageDelivery} 投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private SysMessageDelivery prepareDelivery(MessageDeliveryPreparation prepare, MessageChannel channel,
                                               MessageDeliveryPreparation.Recipient recipient, Set<String> addressKeys) {
        // 1. 记下接收人；外部地址在展开时已校验，直接加密保存
        SysMessageDelivery delivery = SysMessageDelivery.of(prepare.message(), channel);
        delivery.setReceiverType(recipient.type());
        delivery.setUserId(recipient.userId());
        delivery.setReceiverName(StringUtils.abbreviate(recipient.name(), RECEIVER_NAME_MAX));
        delivery.setReceiverKey(recipient.key());
        delivery.setLocale(recipient.locale());
        String channelName = MessageDisplayNames.channel(channel);
        if (recipient.type() == MessageReceiverType.EXTERNAL) {
            delivery.setAddressCipher(messageAddressCipher.encrypt(recipient.address().value()));
            delivery.setAddressMask(recipient.address().mask());
        }

        // 2. 渠道已关闭时跳过
        if (!prepare.accounts().containsKey(channel)) {
            delivery.skip(I18nUtils.getMessage("message.skip.channel-closed", channelName));
            return delivery;
        }

        // 3. 内部用户发送规则，即时通讯应用消息按已绑定身份发送，邮件和短信按已验证地址发送
        //    未验证或未绑定时不占用去重名额，也不中断其他渠道投递
        if (channel.requiresAccount() && recipient.type() == MessageReceiverType.USER) {
            if (channel.isInstantMessaging()) {
                String identifier = recipient.imIdentifiers().get(channel);
                if (StringUtils.isBlank(identifier)) {
                    delivery.skip(I18nUtils.getMessage("message.skip.im-unbound", channelName));
                    return delivery;
                }
                String dedupeKey = "%s:%s".formatted(channel.name(), identifier);
                if (!addressKeys.add(dedupeKey)) {
                    delivery.skip(I18nUtils.getMessage("message.skip.address-duplicate", channelName));
                    return delivery;
                }
                delivery.setAddressCipher(messageAddressCipher.encrypt(identifier));
                delivery.setAddressMask(maskImIdentifier(identifier));
            } else {
                String raw = channel == MessageChannel.EMAIL ? recipient.email() : recipient.phone();
                MessageAddress address = MessageAddress.of(channel, raw);
                if (StringUtils.isBlank(raw)) {
                    delivery.skip(I18nUtils.getMessage("message.skip.address-missing", channelName));
                    return delivery;
                }
                if (!recipient.verifiedChannels().contains(channel)) {
                    delivery.skip(I18nUtils.getMessage("message.skip.address-unverified", channelName));
                    return delivery;
                }
                if (address == null) {
                    delivery.skip(I18nUtils.getMessage("message.skip.address-invalid", channelName));
                    return delivery;
                }
                if (!addressKeys.add(address.key())) {
                    delivery.skip(I18nUtils.getMessage("message.skip.address-duplicate", channelName));
                    return delivery;
                }
                delivery.setAddressCipher(messageAddressCipher.encrypt(address.value()));
                delivery.setAddressMask(address.mask());
            }
        }

        // 4. 渲染内容，出错只让这条投递失败
        try {
            render(prepare, channel, recipient, delivery);
        } catch (BizException ex) {
            delivery.fail(I18nUtils.getMessage(ex));
        }
        return delivery;
    }

    /**
     * 渲染并固定投递内容；站内信直接写入收件箱；邮件、短信与即时通讯渠道固定账号和请求快照后进入发送队列
     *
     * @param prepare   准备上下文
     * @param channel   渠道
     * @param recipient 接收人
     * @param delivery  投递
     * @throws BizException 缺少账号、模板内容或渲染失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private void render(MessageDeliveryPreparation prepare, MessageChannel channel,
                        MessageDeliveryPreparation.Recipient recipient, SysMessageDelivery delivery) {
        // 1. 固定本次使用的渠道账号，手动短信使用与审核模板配套的账号
        String locale = recipient.locale();
        SysMessage message = prepare.message();
        if (channel.requiresAccount()) {
            String account = message.manual() && channel == MessageChannel.SMS
                ? message.getManualContent().sms().channelCode() : prepare.accounts().get(channel);
            if (StringUtils.isEmpty(account)) {
                throw BizException.i18n("message.prepare.account-missing", MessageDisplayNames.channel(channel));
            }
            delivery.setChannelCode(account);
        }

        // 2. 手动消息使用已保存的正文；业务消息按接收人语言读取模板并准备变量
        if (message.manual()) {
            renderManual(prepare, channel, delivery);
            return;
        }
        MessageTemplateContent content = prepare.template().content(channel, locale);
        if (content == null) {
            throw BizException.i18n("message.template.content.missing", MessageDisplayNames.channel(channel), locale);
        }
        MessageRenderContext context = new MessageRenderContext(prepare.definition(), renderValues(prepare, recipient),
            LocaleUtils.parse(locale), recipient.zone());

        // 3. 按渠道生成内容，站内信标记已送达，邮件、短信与即时通讯渠道保存发送参数后排队
        switch (channel) {
            case IN_APP -> {
                delivery.setTitle(MessageContentPolicy.truncate(MessageContentPolicy.singleLine(
                        messageTemplateGuard.inField(channel, locale, "title",
                            () -> messageTemplateRenderer.renderText(content.title(), context))),
                    MessageContentPolicy.IN_APP_TITLE_MAX));
                String body = messageHtmlSanitizer.sanitize(messageTemplateGuard.inField(channel, locale, "body",
                    () -> messageTemplateRenderer.renderHtml(content.body(), context)));
                delivery.setContent(body);
                delivery.setSummary(MessageContentPolicy.truncate(MessageHtmlSanitizer.toPlainText(body),
                    MessageContentPolicy.IN_APP_BODY_MAX));
                delivery.deliverInApp(prepare.now());
            }
            case EMAIL -> {
                if (prepare.attachmentError() != null) {
                    throw prepare.attachmentError();
                }
                delivery.setTitle(emailSubject(content, context, locale));
                delivery.setContent(emailHtml(prepare, content, context, locale));
                delivery.setPayloadSnapshot(emailPayload(prepare, message.getAttachmentFileIds()));
                delivery.queue(prepare.now());
            }
            case SMS -> renderSms(prepare, content, context, delivery);
            case WECOM, FEISHU, DINGTALK -> renderIm(prepare, channel, content, context, delivery);
        }
    }

    /**
     * 准备一条群机器人汇总投递：按渠道账号只生成一条记录，不按接收人数重复发送
     *
     * @param prepare 准备上下文
     * @param channel 即时通讯渠道
     * @return {@link SysMessageDelivery} 群机器人投递记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private SysMessageDelivery prepareBotDelivery(MessageDeliveryPreparation prepare, MessageChannel channel) {
        // 1. 构建群机器人脱敏展示名、固定接收键与投递记录基础字段
        String channelName = MessageDisplayNames.channel(channel);
        String accountCode = prepare.accounts().get(channel);
        String accountName = StringUtils.defaultIfBlank(prepare.accountNames().get(channel), channelName);
        String targetLabel = I18nUtils.getMessage("message.delivery.bot-target", accountName);
        String targetKey = "%s%s:%s".formatted(BOT_KEY_PREFIX, channel.name(),
            StringUtils.defaultIfBlank(accountCode, Chars.PLACEHOLDER));
        String locale = localeOf(prepare, null);

        SysMessageDelivery delivery = SysMessageDelivery.of(prepare.message(), channel);
        delivery.setReceiverType(MessageReceiverType.EXTERNAL);
        delivery.setUserId(null);
        delivery.setReceiverName(StringUtils.abbreviate(targetLabel, RECEIVER_NAME_MAX));
        delivery.setReceiverKey(targetKey);
        delivery.setLocale(locale);
        delivery.setAddressCipher(messageAddressCipher.encrypt(targetKey));
        delivery.setAddressMask(StringUtils.abbreviate(targetLabel, 128));

        // 2. 场景或当前账号未配置该渠道时标记跳过，避免进入发送阶段
        if (!prepare.accounts().containsKey(channel)) {
            delivery.skip(I18nUtils.getMessage("message.skip.channel-closed", channelName));
            return delivery;
        }

        // 3. 构造统一群目标上下文并按场景模板渲染推送正文
        MessageDeliveryPreparation.Recipient groupRecipient = MessageDeliveryPreparation.Recipient.builder()
            .type(MessageReceiverType.EXTERNAL)
            .name(targetLabel)
            .locale(locale)
            .zone(TimeZones.DEFAULT_ZONE)
            .key(targetKey)
            .build();
        try {
            render(prepare, channel, groupRecipient, delivery);
        } catch (BizException ex) {
            delivery.fail(I18nUtils.getMessage(ex));
        }
        return delivery;
    }

    /**
     * 渲染即时通讯渠道消息：单行标题与纯文本/Markdown 正文，并在快照中记录跳转链接和格式
     *
     * @param prepare  准备上下文
     * @param channel  即时通讯渠道
     * @param content  模板内容
     * @param context  取值和格式
     * @param delivery 投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void renderIm(MessageDeliveryPreparation prepare, MessageChannel channel, MessageTemplateContent content,
                          MessageRenderContext context, SysMessageDelivery delivery) {
        String locale = delivery.getLocale();
        String title = MessageContentPolicy.truncate(MessageContentPolicy.singleLine(
                messageTemplateGuard.inField(channel, locale, "title",
                    () -> messageTemplateRenderer.renderText(content.title(), context))),
            MessageContentPolicy.IM_TITLE_MAX);
        String body = MessageContentPolicy.truncate(
            messageTemplateGuard.inField(channel, locale, "body",
                () -> messageTemplateRenderer.renderText(content.body(), context)),
            MessageContentPolicy.IM_BODY_MAX);
        String actionLabel = prepare.actionUrl() == null ? null : I18nUtils.getMessage("message.channel.im.action-label");
        delivery.setTitle(title);
        delivery.setContent(body);
        delivery.setPayloadSnapshot(MessageDeliveryPayload.im(MessageContentFormat.MARKDOWN, prepare.actionUrl(),
            actionLabel, List.of()));
        delivery.queue(prepare.now());
    }

    /**
     * 渲染邮件主题，单行并截断到上限
     *
     * @param content 模板内容
     * @param context 取值和格式
     * @param locale  语言
     * @return {@link String} 主题
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private String emailSubject(MessageTemplateContent content, MessageRenderContext context, String locale) {
        return MessageContentPolicy.truncate(MessageContentPolicy.singleLine(messageTemplateGuard.inField(
                MessageChannel.EMAIL, locale, "subject", () -> messageTemplateRenderer.renderText(content.title(),
                    context))),
            MessageContentPolicy.EMAIL_SUBJECT_MAX);
    }

    /**
     * 渲染邮件正文并套用固定布局
     *
     * @param prepare 准备上下文
     * @param content 模板内容
     * @param context 取值和格式
     * @param locale  语言
     * @return {@link String} 完整的邮件 HTML
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private String emailHtml(MessageDeliveryPreparation prepare, MessageTemplateContent content, MessageRenderContext context,
                             String locale) {
        String body = messageTemplateGuard.inField(MessageChannel.EMAIL, locale, "body",
            () -> messageTemplateRenderer.renderHtml(content.body(), context));
        return messageTemplateRenderer.layoutEmail(body, prepare.brand(), prepare.actionUrl(), context.locale());
    }

    /**
     * 邮件发送参数：附件清单和本次使用的 Logo
     *
     * @param prepare       准备上下文
     * @param attachmentIds 附件文件 ID
     * @return {@link MessageDeliveryPayload} 发送参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static MessageDeliveryPayload emailPayload(MessageDeliveryPreparation prepare, List<Long> attachmentIds) {
        SysFile logo = prepare.logo();
        return MessageDeliveryPayload.email(attachmentIds, logo == null ? null : logo.getId(),
            logo == null ? null : logo.getTenantId());
    }

    /**
     * 短信只能使用场景账号下已审核的服务商模板：预览文案保存为正文，服务商模板编号、签名和实际参数保存为请求快照
     *
     * @param prepare  准备上下文
     * @param content  短信模板内容
     * @param context  取值和格式
     * @param delivery 投递
     * @throws BizException 模板配置不属于场景账号、缺少服务商模板或渲染失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private void renderSms(MessageDeliveryPreparation prepare, MessageTemplateContent content, MessageRenderContext context,
                           SysMessageDelivery delivery) {
        String locale = delivery.getLocale();
        String templateAccount = prepare.template().getSmsChannelCode();
        if (!Objects.equals(templateAccount, delivery.getChannelCode())) {
            throw BizException.i18n("message.template.sms.account-mismatch", Objects.toString(templateAccount, Chars.PLACEHOLDER),
                delivery.getChannelCode());
        }
        if (StringUtils.isAnyBlank(content.providerTemplateCode(), content.signName())) {
            throw BizException.i18n("message.template.sms.provider-missing", locale);
        }
        delivery.setContent(messageTemplateGuard.inField(MessageChannel.SMS, locale, "preview",
            () -> messageTemplateRenderer.renderText(content.preview(), context)));
        delivery.setPayloadSnapshot(MessageDeliveryPayload.sms(content.providerTemplateCode(), content.signName(),
            smsParams(content, context, locale)));
        delivery.queue(prepare.now());
    }

    /**
     * 按参数映射渲染服务商模板参数
     *
     * @param content 短信模板内容
     * @param context 取值和格式
     * @param locale  语言
     * @return {@link Map} 参数，保持映射顺序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private Map<String, String> smsParams(MessageTemplateContent content, MessageRenderContext context,
                                          String locale) {
        Map<String, String> params = new LinkedHashMap<>();
        content.paramMapping().forEach((param, variable) -> params.put(param, messageTemplateGuard.inField(
            MessageChannel.SMS, locale, "provider",
            () -> messageTemplateRenderer.renderText("{{%s}}".formatted(variable), context))));
        return params;
    }

    /**
     * 手动消息直接使用填写的正文：站内信保存 HTML 正文和纯文本摘要，即时通讯渠道保存纯文本，邮件套用固定布局；
     * 短信不转换正文，使用本次选择的审核模板和参数，预览只记录模板编号和参数
     *
     * @param prepare  准备上下文
     * @param channel  渠道
     * @param delivery 投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private void renderManual(MessageDeliveryPreparation prepare, MessageChannel channel, SysMessageDelivery delivery) {
        MessageManualContent content = prepare.message().getManualContent();
        delivery.setTitle(content.title());

        // 短信使用已审核模板及参数，富文本正文不参与短信发送
        if (channel == MessageChannel.SMS) {
            MessageManualContent.Sms sms = content.sms();
            String params = sms.params().entrySet().stream().map(entry -> "%s=%s".formatted(entry.getKey(),
                entry.getValue())).collect(Collectors.joining(Chars.COMMA_SPACE));
            delivery.setContent(I18nUtils.getMessage("message.manual.sms.preview", sms.templateCode(), params));
            delivery.setPayloadSnapshot(MessageDeliveryPayload.sms(sms.templateCode(), sms.signName(), sms.params()));
            delivery.queue(prepare.now());
            return;
        }

        // 站内信直接保存正文和摘要，并标记送达
        if (channel == MessageChannel.IN_APP) {
            delivery.setContent(content.content());
            delivery.setSummary(content.summary());
            delivery.deliverInApp(prepare.now());
            return;
        }

        // 即时通讯渠道使用手动正文转换后的纯文本，不套用邮件布局
        if (channel.isInstantMessaging()) {
            String plain = MessageContentPolicy.truncate(MessageHtmlSanitizer.toPlainText(content.content()),
                MessageContentPolicy.IM_BODY_MAX);
            delivery.setTitle(MessageContentPolicy.truncate(MessageContentPolicy.singleLine(content.title()),
                MessageContentPolicy.IM_TITLE_MAX));
            delivery.setContent(plain);
            delivery.setPayloadSnapshot(MessageDeliveryPayload.im(MessageContentFormat.TEXT, null, null, List.of()));
            delivery.queue(prepare.now());
            return;
        }

        // 邮件套用固定布局并保存发送参数，等待后台投递
        delivery.setContent(messageTemplateRenderer.layoutEmail(content.content(), prepare.brand(), null,
            LocaleUtils.parse(delivery.getLocale())));
        delivery.setPayloadSnapshot(emailPayload(prepare, List.of()));
        delivery.queue(prepare.now());
    }

    /**
     * 一个接收人的变量取值：业务变量加上接收人姓名、公司名称、系统名称、发送时间和跳转链接
     *
     * @param prepare   准备上下文
     * @param recipient 接收人
     * @return {@link Map} 变量取值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static Map<String, Object> renderValues(MessageDeliveryPreparation prepare,
                                                    MessageDeliveryPreparation.Recipient recipient) {
        Map<String, Object> values = new LinkedHashMap<>(prepare.message().getVariables());
        values.put("receiverName", recipient.name());
        values.put("companyName", prepare.companyName());
        values.put("systemName", prepare.systemName());
        values.put(MessageTemplateRenderer.SENT_AT, prepare.now());
        if (prepare.actionUrl() != null) {
            values.put(MessageTemplateRenderer.ACTION_URL, prepare.actionUrl());
        }
        return values;
    }

    /**
     * 汇总准备结果：有待发送的投递时为处理中；全部结束后按成功和失败汇总；没有成功投递时，错误摘要取第一条失败原因，
     * 全部跳过时取第一条跳过原因
     *
     * @param message    消息
     * @param deliveries 投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static void summarize(SysMessage message, List<SysMessageDelivery> deliveries) {
        if (deliveries.isEmpty() && message.getSourceType() == MessageSourceType.ANNOUNCEMENT) {
            message.setStatus(MessageStatus.COMPLETED);
            return;
        }

        // 1. 按状态分组统计接收人数、成功数和失败数
        Map<MessageDeliveryStatus, List<SysMessageDelivery>> groups = deliveries.stream()
            .collect(Collectors.groupingBy(SysMessageDelivery::getStatus,
                () -> new EnumMap<>(MessageDeliveryStatus.class), Collectors.toList()));
        int success = groups.getOrDefault(MessageDeliveryStatus.SUCCEEDED, List.of()).size();
        List<SysMessageDelivery> failed = groups.getOrDefault(MessageDeliveryStatus.FAILED, List.of());
        message.setReceiverCount((int) deliveries.stream().map(SysMessageDelivery::getReceiverKey).distinct().count());
        message.setSuccessCount(success);
        message.setFailedCount(failed.size());

        // 2. 还有待发送的仍在处理中；全部结束后按有没有成功、有没有失败定状态
        if (groups.containsKey(MessageDeliveryStatus.PENDING) || groups.containsKey(MessageDeliveryStatus.SENDING)) {
            message.setStatus(MessageStatus.PROCESSING);
        } else if (success == 0) {
            message.setStatus(MessageStatus.FAILED);
        } else {
            message.setStatus(failed.isEmpty() ? MessageStatus.COMPLETED : MessageStatus.PARTIAL_FAILED);
        }

        // 3. 错误摘要取第一条失败原因；一条都没成功又没有失败时，说明全部跳过或没有接收人
        String error = failed.isEmpty() ? null : failed.getFirst().getLastError();
        if (error == null && success == 0 && !groups.containsKey(MessageDeliveryStatus.PENDING)
            && !groups.containsKey(MessageDeliveryStatus.SENDING)) {
            error = groups.getOrDefault(MessageDeliveryStatus.SKIPPED, List.of()).stream().findFirst()
                .map(skipped -> I18nUtils.getMessage("message.prepare.all-skipped", skipped.getLastError()))
                .orElse(I18nUtils.getMessage("message.prepare.no-receiver"));
        }
        message.setLastError(error);
    }

    /**
     * 当前工作区的运行时设置；读取失败时用默认偏好，不阻止发送
     *
     * @return {@link SysSettingViewVO} 设置，读取失败时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private SysSettingViewVO runtimeSettings() {
        try {
            return sysSettingRuntimeService.getCurrentSettings();
        } catch (RuntimeException ex) {
            log.warn("读取运行时设置失败，消息按默认语言和时区准备", ex);
            return null;
        }
    }

    /**
     * 系统名称，取系统外观设置中的标题
     *
     * @return {@link String} 系统名称，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private String systemName() {
        SysSettingViewVO settings = runtimeSettings();
        return settings == null || settings.systemAppearance() == null ? null
            : settings.systemAppearance().systemTitle();
    }

    /**
     * 公司名称，取租户名称；平台消息为空
     *
     * @param tenantId 工作区
     * @return {@link String} 公司名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private String companyName(Long tenantId) {
        if (tenantId == null) {
            return null;
        }
        SysTenant tenant = sysTenantRepository.findById(tenantId);
        return tenant == null ? null : tenant.getName();
    }

    /**
     * 外部地址的去重键：渠道加规范化地址的摘要，长度固定，不在表中保存可读地址
     *
     * @param address 规范化后的地址
     * @return {@link String} 去重键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static String externalKey(MessageAddress address) {
        return "external:%s".formatted(HashUtils.sha256Hex(address.key()));
    }

    /**
     * 判断给定渠道账号是否配置为群机器人投递模式
     *
     * @param account 渠道账号实体
     * @return {@code boolean} 群机器人模式返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private boolean isBotAccount(SysMessageChannel account) {
        return account != null && messageChannelRegistry.deliveryMode(account) == MessageChannelDeliveryMode.BOT;
    }

    /**
     * 判断投递记录的接收键是否属于群机器人模式
     *
     * @param receiverKey 投递接收键
     * @return {@code boolean} 群机器人接收键返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static boolean isBotReceiverKey(String receiverKey) {
        return receiverKey != null && receiverKey.startsWith(BOT_KEY_PREFIX);
    }

    /**
     * 将登录身份类型映射为对应消息渠道
     *
     * @param type 登录身份类型
     * @return {@link MessageChannel} 对应渠道，不支持时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static MessageChannel identityChannel(IdentityType type) {
        if (type == null) {
            return null;
        }
        return switch (type) {
            case EMAIL -> MessageChannel.EMAIL;
            case PHONE -> MessageChannel.SMS;
            case WECOM -> MessageChannel.WECOM;
            case FEISHU -> MessageChannel.FEISHU;
            case DINGTALK -> MessageChannel.DINGTALK;
            case ACCOUNT, WECHAT -> null;
        };
    }

    /**
     * 将即时通讯消息渠道映射为对应的扫码登录身份类型
     *
     * @param channel 即时通讯渠道
     * @return {@link IdentityType} 登录身份类型，非即时通讯渠道返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static IdentityType imIdentityType(MessageChannel channel) {
        return switch (channel) {
            case WECOM -> IdentityType.WECOM;
            case FEISHU -> IdentityType.FEISHU;
            case DINGTALK -> IdentityType.DINGTALK;
            default -> null;
        };
    }

    /**
     * 对即时通讯平台用户标识做中段脱敏，保留少量首尾字符便于排查
     *
     * @param identifier 平台用户标识
     * @return {@link String} 脱敏后的展示值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static String maskImIdentifier(String identifier) {
        int length = identifier.length();
        if (length <= 4) {
            return Chars.FOUR_CHAR_MASK;
        }
        int keepTail = Math.min(3, length / 3);
        int keepHead = Ints.constrainToRange(length - keepTail - 1, 1, 3);
        return "%s%s%s".formatted(identifier.substring(0, keepHead), Chars.FOUR_CHAR_MASK,
            identifier.substring(length - keepTail));
    }

    /**
     * 读取可查看的消息，平台跨租户查看使用独立权限
     *
     * @param id 消息 ID
     * @return {@link SysMessage} 消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public SysMessage getReadableRecord(Long id) {
        Long tenantId = UserContextHolder.tenantId();
        SysMessage message = tenantId == null && StpUtil.hasPermission("sys:message-record:tenant-query")
            ? sysMessageRepository.findRecordById(id) : sysMessageRepository.findById(tenantId, id);
        return Optional.ofNullable(message)
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "message.record.not-found"));
    }

    /**
     * 固定租户身份范围，平台查询全部或其他租户需专用权限
     *
     * @param queryDTO 查询条件
     * @return {@link Long} 目标租户，平台或全部为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static Long checkedRecordTenant(SysMessageQueryDTO queryDTO) {
        Long current = UserContextHolder.tenantId();
        if (current != null) {
            if (queryDTO.getTenantId() != null && !current.equals(queryDTO.getTenantId())
                || queryDTO.getWorkspace() != null && queryDTO.getWorkspace() != WorkspaceType.TENANT.getCode()) {
                throw BizException.i18n("common.row.not-accessible");
            }
            queryDTO.setWorkspace(WorkspaceType.TENANT.getCode());
            queryDTO.setTenantId(current);
            return current;
        }
        WorkspaceType workspace = WorkspaceType.of(Objects.requireNonNullElse(queryDTO.getWorkspace(),
            WorkspaceType.PLATFORM.getCode()));
        if (workspace == null || workspace == WorkspaceType.TENANT && queryDTO.getTenantId() == null) {
            throw BizException.i18n("common.row.not-accessible");
        }
        if (workspace != WorkspaceType.PLATFORM) {
            StpUtil.checkPermission("sys:message-record:tenant-query");
        }
        queryDTO.setWorkspace(workspace.getCode());
        return workspace == WorkspaceType.TENANT ? queryDTO.getTenantId() : null;
    }

    /**
     * 平台发送记录按租户名称或编码搜索，只返回租户标识和名称
     *
     * @param keyword 搜索词
     * @return {@link Map} 租户选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public Map<Long, String> getRecordTenantOptions(String keyword) {
        WorkspaceContextGuard.assertPlatform();
        StpUtil.checkPermission("sys:message-record:tenant-query");
        var query = new SysTenantQueryDTO();
        query.setPageNo(1);
        query.setPageSize(20);
        query.setName(StringUtils.trimToNull(keyword));
        query.setCode(StringUtils.trimToNull(keyword));
        return sysTenantRepository.findPage(query).data().stream()
            .collect(Collectors.toMap(SysTenantVO::getId,
                SysTenantVO::getName));
    }
}
