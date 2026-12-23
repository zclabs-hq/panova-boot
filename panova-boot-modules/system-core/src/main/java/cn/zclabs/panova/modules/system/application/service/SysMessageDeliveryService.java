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
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.MessageDeliveryStatus;
import cn.zclabs.panova.modules.system.api.enums.MessageSourceType;
import cn.zclabs.panova.modules.system.api.enums.TenantQuotaType;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.message.spi.MessageTodoCountProvider;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageDeliveryAssembler;
import cn.zclabs.panova.modules.system.application.dto.announcement.SysAnnouncementBoardQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageInboxQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateTestDTO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementNoticeVO;
import cn.zclabs.panova.modules.system.controller.vo.message.*;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageChannel;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageDelivery;
import cn.zclabs.panova.modules.system.domain.enums.MessageInboxKind;
import cn.zclabs.panova.modules.system.domain.enums.MessageReceiverType;
import cn.zclabs.panova.modules.system.domain.event.MessageInboxChangedEvent;
import cn.zclabs.panova.modules.system.domain.event.MessageQueuedEvent;
import cn.zclabs.panova.modules.system.domain.model.MessageClaim;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneChannelState;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneRuntime;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageDeliveryPayload;
import cn.zclabs.panova.modules.system.infrastructure.message.*;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import cn.zclabs.panova.plugins.message.channel.api.MessageSender;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageDeliveryCommandDTO;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageSendResultDTO;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageSendStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 管理当前用户的站内信及邮件、短信的发送和重试
 * 后台投递须在所属工作区发送，仅在发送中状态下回写结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysMessageDeliveryService {

    /**
     * 发送中超过这个时长还没写回结果，就认为执行者已退出，重新领取发送；须大于渠道的最长超时（SMTP 读写最长 10 分钟）
     */
    private static final Duration SEND_STALE = Duration.ofMinutes(15);

    /**
     * 账号达到每分钟限速时放回队列的延迟
     */
    private static final Duration RATE_LIMIT_DELAY = Duration.ofSeconds(30);

    /**
     * 可重试错误的最多尝试次数，含首次
     */
    private static final int MAX_ATTEMPTS = 3;

    /**
     * 第 1、2 次可重试失败后的等待时长
     */
    private static final List<Duration> BACKOFF = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5));

    private final SysMessageChannelRepository sysMessageChannelRepository;
    private final SysMessageDeliveryRepository sysMessageDeliveryRepository;
    private final SysMessageRepository sysMessageRepository;
    private final SysTaskRepository sysTaskRepository;
    private final SysUserRepository sysUserRepository;

    private final SysAnnouncementService sysAnnouncementService;
    private final SysFileService sysFileService;
    private final SysMessageSceneService sysMessageSceneService;
    private final SysMessageService sysMessageService;
    private final SysSettingValueService sysSettingValueService;
    private final SysTenantQuotaService sysTenantQuotaService;

    private final List<MessageTodoCountProvider> messageTodoCountProviders;

    private final MessageChannelRegistry messageChannelRegistry;

    private final ApplicationEventPublisher eventPublisher;
    private final MessageAddressCipher messageAddressCipher;
    private final TransactionTemplate transactionTemplate;

    private final SysMessageDeliveryAssembler sysMessageDeliveryAssembler;

    private final OperationLogRecorder operationLog;

    private final MessageInboxPushManager messageInboxPushManager;

    /**
     * 为当前登录建立站内提醒连接，绑定用户、工作区和登录令牌
     *
     * @return {@link SseEmitter} 连接
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public SseEmitter createInboxStream() {
        return messageInboxPushManager.connect(
            UserContextHolder.userId(), UserContextHolder.tenantId(), StpUtil.getTokenValue());
    }

    /**
     * 分页查询我的站内信
     *
     * @param queryDTO 分页和筛选条件
     * @return {@link RPage} 站内信，不含正文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public RPage<SysMessageInboxVO> pageInbox(SysMessageInboxQueryDTO queryDTO) {
        return sysMessageDeliveryRepository.findInboxPage(UserContextHolder.tenantId(), UserContextHolder.userId(), queryDTO);
    }

    /**
     * 我的消息概况：两个页签的未读数、待办数、进行中的任务数，以及公告弹窗和顶部横幅，供页面外框一次读取
     *
     * @return {@link SysMessageInboxSummaryVO} 概况
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public SysMessageInboxSummaryVO getInboxSummary() {
        Long tenantId = UserContextHolder.tenantId();
        Long userId = UserContextHolder.userId();
        long message = sysMessageDeliveryRepository.findInboxUnreadCount(tenantId, userId);
        SysAnnouncementNoticeVO notice = sysAnnouncementService.getNotice();
        long todo = Objects.requireNonNullElse(messageTodoCountProviders, List.<MessageTodoCountProvider>of())
            .stream()
            .mapToLong(MessageTodoCountProvider::countTodo)
            .sum();
        return SysMessageInboxSummaryVO.builder()
            .message(message)
            .announcement(notice.unread())
            .todo(todo)
            .activeTasks(sysTaskRepository.countOwnerActive(tenantId, userId))
            .popups(notice.popups())
            .banners(notice.banners())
            .build();
    }

    /**
     * 打开一条站内信：返回正文，并在第一次打开时记录已读时间
     *
     * @param id 投递 ID
     * @return {@link SysMessageInboxVO} 站内信
     * @throws BizException 消息不属于当前用户或不在当前工作区时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public SysMessageInboxVO getInboxMessage(Long id) {
        Long tenantId = UserContextHolder.tenantId();
        Long userId = UserContextHolder.userId();
        SysMessageInboxVO message = requireInbox(tenantId, userId, id);
        if (message.readAt() == null) {
            // 并发打开时只有一次更新生效；写入后重新读取，得到首次已读时间
            if (sysMessageDeliveryRepository.updateInboxRead(tenantId, userId, id, Instant.now())) {
                notifyChanged(tenantId, userId);
            }
            message = requireInbox(tenantId, userId, id);
        }
        return populateInboxAttachments(message, tenantId);
    }

    /**
     * 读取当前用户收到的站内信附件；下载不改变已读状态
     *
     * @param id     投递 ID
     * @param fileId 文件 ID，必须在消息附件清单中
     * @return {@link FileContentDTO} 文件原件，由调用方关闭
     * @throws BizException 投递不可见、文件不在清单内或文件已失效时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public FileContentDTO getInboxAttachmentContent(Long id, Long fileId) {
        Long tenantId = UserContextHolder.tenantId();
        SysMessageInboxVO message = requireInbox(tenantId, UserContextHolder.userId(), id);
        boolean listed = message.attachments() != null
            && message.attachments().stream().anyMatch(item -> Objects.equals(item.id(), fileId));
        SysFile file = listed ? sysFileService.getInternalFile(fileId, tenantId) : null;
        if (file == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "message.attachment.unavailable", fileId);
        }
        return sysFileService.openInternal(file);
    }

    /**
     * 读取用户可以查看的站内信：发给本人、属于当前工作区且已成功投递；不满足时按不存在处理
     *
     * @param tenantId 当前工作区，平台为空
     * @param userId   当前用户 ID
     * @param id       投递 ID
     * @return {@link SysMessageInboxVO} 站内信详情
     * @throws BizException 站内信不存在或不可查看时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private SysMessageInboxVO requireInbox(Long tenantId, Long userId, Long id) {
        SysMessageInboxVO message = sysMessageDeliveryRepository.findInboxVO(tenantId, userId, id);
        if (message == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "message.inbox.not-found");
        }
        return message;
    }

    /**
     * 一次查出全部附件，补上文件名、类型和大小；文件已失效的附件仍留在列表中，标为不可用
     *
     * @param message  已确认可查看的站内信
     * @param tenantId 当前工作区
     * @return {@link SysMessageInboxVO} 含附件元数据的详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private SysMessageInboxVO populateInboxAttachments(SysMessageInboxVO message, Long tenantId) {
        if (ObjectUtils.isEmpty(message.attachments())) {
            return message.withAttachments(List.of());
        }
        List<Long> fileIds = message.attachments().stream().map(SysMessageInboxVO.Attachment::id).toList();
        Map<Long, SysFile> files = sysFileService.getInternalFileMap(fileIds, tenantId);
        return message.withAttachments(fileIds.stream()
            .map(fileId -> sysMessageDeliveryAssembler.toAttachmentVO(fileId, files.get(fileId))).toList());
    }

    /**
     * 铃铛弹层的最近通知：最近的站内信和公告各取一页
     *
     * @param size 每类最多返回的条数
     * @return {@link SysMessageInboxFeedVO} 最近通知，不含正文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public SysMessageInboxFeedVO getInboxFeed(int size) {
        SysMessageInboxQueryDTO messageQuery = new SysMessageInboxQueryDTO();
        messageQuery.setPageSize(size);
        SysAnnouncementBoardQueryDTO announcementQuery = new SysAnnouncementBoardQueryDTO();
        announcementQuery.setPageSize(size);
        return SysMessageInboxFeedVO.builder()
            .messages(pageInbox(messageQuery).data())
            .announcements(sysAnnouncementService.pageBoard(announcementQuery).data())
            .build();
    }

    /**
     * 把已收到的未读消息全部标为已读，之后到达的仍为未读；必读和需回执的公告要逐条打开，这里不处理
     *
     * @param kind 只处理一个页签，为空时站内信和公告都处理
     * @return {@code int} 本次标记的条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public int updateInboxAllRead(MessageInboxKind kind) {
        int count = 0;

        // 1. 站内信只更新本人在当前工作区的，有变化才提醒其他会话
        if (kind != MessageInboxKind.ANNOUNCEMENT) {
            Long tenantId = UserContextHolder.tenantId();
            Long userId = UserContextHolder.userId();
            count = sysMessageDeliveryRepository.updateInboxAllRead(tenantId, userId, Instant.now());
            if (count > 0) {
                notifyChanged(tenantId, userId);
            }
        }

        // 2. 公告交给公告服务按可见范围处理，由它自行提醒
        if (kind != MessageInboxKind.MESSAGE) {
            count += sysAnnouncementService.updateAllRead();
        }
        return count;
    }

    /**
     * 标记一条站内信已读或未读；状态没有变化时不通知其他会话
     *
     * @param id   投递 ID
     * @param read true 标为已读，false 标为未读
     * @throws BizException 消息不属于当前用户或不在当前工作区时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public void updateInboxReadState(Long id, boolean read) {
        Long tenantId = UserContextHolder.tenantId();
        Long userId = UserContextHolder.userId();
        requireInbox(tenantId, userId, id);
        boolean changed = read
            ? sysMessageDeliveryRepository.updateInboxRead(tenantId, userId, id, Instant.now())
            : sysMessageDeliveryRepository.updateInboxUnread(tenantId, userId, id);
        if (changed) {
            notifyChanged(tenantId, userId);
        }
    }

    /**
     * 业务办结待办后，把这些用户在当前工作区、该场景下业务键以前缀开头的未读站内信记为已读
     * <p>
     * 前缀按字面匹配；未发送完成的同样记为已读，邮件和短信不受影响；加入调用方的事务，提交后只提示有变化的用户刷新
     *
     * @param sceneCode    场景编码
     * @param bizKeyPrefix 业务键前缀
     * @param userIds      接收用户，为空时不处理
     * @throws BizException 业务键前缀为空时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @BizTransactional
    public void updateInboxReadByBizKeyPrefix(String sceneCode, String bizKeyPrefix, Collection<Long> userIds) {
        // 1. 拒绝空前缀，防止标记整个场景；没有接收人时直接返回
        if (StringUtils.isBlank(bizKeyPrefix)) {
            throw BizException.i18n("message.send.biz-key.invalid", SysMessageService.BIZ_KEY_MAX);
        }
        if (ObjectUtils.isEmpty(userIds)) {
            return;
        }

        // 2. 按当前工作区、场景、人员和业务键前缀标记已读
        Long tenantId = UserContextHolder.tenantId();
        Set<Long> changed = sysMessageDeliveryRepository.updateInboxReadByBizKeyPrefix(tenantId, userIds, sceneCode,
            bizKeyPrefix, Instant.now());

        // 3. 只为实际变化的用户发布刷新事件，消息在事务提交后发出
        if (!changed.isEmpty()) {
            eventPublisher.publishEvent(MessageInboxChangedEvent.builder()
                .tenantId(tenantId)
                .userIds(changed)
                .kind(MessageInboxKind.MESSAGE)
                .bizKey(bizKeyPrefix)
                .build());
        }
    }

    /**
     * 提醒该用户在当前工作区的其他会话刷新未读数和列表
     *
     * @param tenantId 当前工作区，平台为空
     * @param userId   用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private void notifyChanged(Long tenantId, Long userId) {
        eventPublisher.publishEvent(MessageInboxChangedEvent.builder()
            .tenantId(tenantId)
            .userIds(Set.of(userId))
            .kind(MessageInboxKind.MESSAGE)
            .build());
    }

    /**
     * 领取到点的待发送投递，以及发送中途中断的投递；须在平台身份下调用
     *
     * @param limit 本次最多领取的条数
     * @return {@link List} 领取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public List<MessageClaim> claimDueDeliveries(int limit) {
        return sysMessageDeliveryRepository.updateClaimDue(limit, SEND_STALE);
    }

    /**
     * 在所属工作区发送已领取投递，发送中状态下才回写结果并汇总消息
     * 账号限速时放回队列且不计尝试次数；可重试错误按退避策略重试，最多 {@value #MAX_ATTEMPTS} 次
     *
     * @param claim 领取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public void sendClaimed(MessageClaim claim) {
        // 1. 确认投递仍归本次领取并刷新更新时间；排队期间已被重新领取或处理的不再发送
        Instant startedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (!sysMessageDeliveryRepository.updateSendStart(claim.id(), claim.claimedAt(), startedAt)) {
            return;
        }
        SysMessageDelivery delivery = sysMessageDeliveryRepository.findById(claim.tenantId(), claim.id());
        if (delivery == null || delivery.getStatus() != MessageDeliveryStatus.SENDING) {
            return;
        }

        // 2. 调用渠道，投递仍为发送中且没有被重新领取时才写入结果
        delivery.setUpdatedAt(startedAt);
        send(delivery);
        transactionTemplate.executeWithoutResult(_ -> {
            if (sysMessageDeliveryRepository.updateSendResult(delivery)) {
                // 3. 投递结果和用量一起提交，避免漏计或重复计数；累计用量时不再校验额度，以免已发送的结果被回滚
                if (delivery.getStatus() == MessageDeliveryStatus.SUCCEEDED) {
                    sysTenantQuotaService.recordMessageAccepted(delivery.getTenantId(), quotaType(delivery), delivery.getSentAt());
                }
                sysMessageRepository.updateSummary(delivery.getMessageId());
            }
        });
    }

    /**
     * 手动重试一条失败的投递：按当前的渠道账号、模板和消息设置重新渲染，尝试次数清零后重新发送
     * 站内信渲染成功后直接进入收件箱；操作人和原因记入操作日志
     *
     * @param messageId  消息 ID
     * @param deliveryId 投递 ID
     * @param reason     操作原因，可为空
     * @throws BizException 投递不存在、不是失败状态或仍然渲染失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @BizTransactional
    public void retryDelivery(Long messageId, Long deliveryId, String reason) {
        // 1. 只有失败的投递可以重试
        Long tenantId = UserContextHolder.tenantId();
        SysMessageDelivery failed = requireDelivery(tenantId, messageId, deliveryId);
        SysMessage message = sysMessageRepository.findById(tenantId, messageId);
        if (failed.getStatus() != MessageDeliveryStatus.FAILED || message == null) {
            throw BizException.i18n("message.delivery.retry.denied");
        }

        // 2. 重新渲染并覆盖原投递，投递已不是失败状态时视为被并发处理；随后重新汇总消息并记录操作日志
        SysMessageDelivery delivery = sysMessageService.rerenderDelivery(message, failed);
        if (!sysMessageDeliveryRepository.updateRetry(delivery)) {
            throw BizException.i18n("message.delivery.retry.denied");
        }
        if (StringUtils.isBlank(message.getTitle())) {
            sysMessageRepository.updateTitleIfAbsent(messageId, delivery.getTitle());
        }
        sysMessageRepository.updateSummary(messageId);
        operationLog.execute(deliveryId, null)
            .reason(StringUtils.trimToNull(reason))
            .record("message.delivery.log.retry", MessageDisplayNames.channelName(delivery.getChannel()));

        // 3. 事务提交后，邮件和短信唤醒后台发送，站内信提醒收件人刷新
        if (delivery.getStatus() == MessageDeliveryStatus.PENDING) {
            eventPublisher.publishEvent(new MessageQueuedEvent());
        } else if (delivery.getChannel() == MessageChannel.IN_APP && delivery.getStatus() == MessageDeliveryStatus.SUCCEEDED) {
            eventPublisher.publishEvent(MessageInboxChangedEvent.builder()
                .tenantId(tenantId)
                .userIds(Set.of(delivery.getUserId()))
                .kind(MessageInboxKind.MESSAGE)
                .bizKey(message.getBizKey())
                .build());
        }
    }

    /**
     * 查看一条投递的完整接收地址；站内信没有地址，每次查看都记入操作日志，便于追查谁看过明文
     *
     * @param messageId  消息 ID
     * @param deliveryId 投递 ID
     * @return {@link SysMessageDeliveryAddressVO} 完整地址
     * @throws BizException 投递不存在或地址无法读取时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public SysMessageDeliveryAddressVO getDeliveryAddress(Long messageId, Long deliveryId) {
        Long tenantId = sysMessageService.getReadableRecord(messageId).getTenantId();
        SysMessageDelivery delivery = requireDelivery(tenantId, messageId, deliveryId);
        String address = messageAddressCipher.decrypt(delivery.getAddressCipher());
        if (StringUtils.isBlank(address)) {
            throw BizException.i18n("message.delivery.address-unavailable");
        }
        operationLog.export(deliveryId, null)
            .record("message.delivery.log.view-address", MessageDisplayNames.channelName(delivery.getChannel()));
        return SysMessageDeliveryAddressVO.builder().value(address).build();
    }

    /**
     * 模板测试发送：用已保存的模板按选定场景渲染后立即调用渠道并等待结果；保存发送记录并计入配额，失败不自动重试
     *
     * @param templateId 模板 ID，须是场景的可用模板
     * @param testDTO    场景、渠道、接收人和变量取值
     * @return {@link List} 每个接收人在每个渠道上的结果
     * @throws BizException 场景不可测试、模板不可用、渠道不可用、没有接收人或变量不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public List<SysMessageDeliveryVO> sendTemplateTest(Long templateId, SysMessageTemplateTestDTO testDTO) {
        // 1. 先保存消息与投递记录，失败和跳过的结果同样可查询
        List<SysMessageDelivery> deliveries = sysMessageService.createTestDeliveries(templateId, testDTO);

        // 2. 使用正式发送的配额和结果写回流程，测试不自动重试
        for (SysMessageDelivery delivery : deliveries) {
            if (delivery.getStatus() == MessageDeliveryStatus.SENDING) {
                sendClaimed(new MessageClaim(delivery.getId(), delivery.getTenantId(), delivery.getUpdatedAt()));
            }
        }
        operationLog.execute(templateId, null).record("system.operation.message.test");
        return deliveries.stream()
            .map(delivery -> sysMessageDeliveryRepository.findById(delivery.getTenantId(), delivery.getId()))
            .map(sysMessageDeliveryAssembler::toVO).toList();
    }

    /**
     * 检查发送条件后调用渠道，结果记在投递上，由调用方写回
     *
     * @param delivery 发送中的投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private void send(SysMessageDelivery delivery) {
        // 1. 消息、场景、渠道和接收人都还有效才发送，否则记为跳过
        SysMessage message = sysMessageRepository.findById(delivery.getTenantId(), delivery.getMessageId());
        String skipReason = message == null ? I18nUtils.getMessage("message.record.not-found") : skipReason(message, delivery);
        if (skipReason != null) {
            delivery.skip(skipReason);
            return;
        }

        // 2. 检查账号、占用限速名额并组装请求；账号、地址或附件不可用时请求还没发出，直接记为失败
        MessageChannelRegistry.ChannelSender sender;
        MessageDeliveryCommandDTO command;
        try {
            sender = requireSender(delivery.getChannelCode());
            if (!messageChannelRegistry.tryAcquire(sender.code(), sender.rateLimit())) {
                // 达到每分钟限速，放回队列稍后再发，不计入尝试次数
                delivery.queue(Instant.now().plus(RATE_LIMIT_DELAY));
                return;
            }
            command = buildCommand(delivery.getTenantId(), delivery);
            sysTenantQuotaService.assertMessageCapacity(delivery.getTenantId(), quotaType(delivery));
        } catch (BizException ex) {
            delivery.fail(I18nUtils.getMessage(ex));
            return;
        }

        // 3. 调用渠道，按结果记为成功、退避重试或失败
        writeResult(delivery, call(sender.sender(), command), delivery.getSourceType() != MessageSourceType.TEST);
    }

    /**
     * 读取启用的渠道账号
     *
     * @param code 账号编码
     * @return {@link MessageChannelRegistry.ChannelSender} 发送器
     * @throws BizException 账号不存在、配置无效或已停用时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private MessageChannelRegistry.ChannelSender requireSender(String code) {
        MessageChannelRegistry.ChannelSender sender = messageChannelRegistry.sender(code);
        if (!sender.enabled()) {
            throw BizException.i18n("message.delivery.account-disabled", code);
        }
        return sender;
    }

    /**
     * 调用渠道，插件抛出的异常沿用原有可重试错误处理
     *
     * @param sender  发送器
     * @param command 投递命令
     * @return {@link MessageSendResultDTO} 发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static MessageSendResultDTO call(MessageSender sender, MessageDeliveryCommandDTO command) {
        try {
            MessageSendResultDTO result = sender.send(command);
            return result != null ? result
                : MessageSendResultDTO.retryable("message.send.empty");
        } catch (RuntimeException ex) {
            log.warn("消息渠道发送异常, deliveryId={}", command.deliveryId(), ex);
            return MessageSendResultDTO.retryable("message.send.exception");
        }
    }

    /**
     * 把发送结果记到投递上：受理记为成功；可重试的错误在次数内按退避时间放回队列，其余记为失败
     *
     * @param delivery 投递
     * @param result   发送结果
     * @param retry    是否允许自动重试，测试发送为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static void writeResult(SysMessageDelivery delivery, MessageSendResultDTO result, boolean retry) {
        Instant now = Instant.now();
        int attempt = delivery.getAttemptCount();
        MessageSendResultDTO effectiveResult = result != null ? result
            : MessageSendResultDTO.retryable("message.send.empty");
        if (effectiveResult.status() == MessageSendStatus.ACCEPTED) {
            delivery.accept(effectiveResult.providerMessageId(), now);
            return;
        }
        String error = I18nUtils.getMessage(effectiveResult.errorKey(), effectiveResult.errorArgs().toArray());
        boolean again = effectiveResult.status() == MessageSendStatus.RETRYABLE && retry && attempt + 1 < MAX_ATTEMPTS;
        delivery.failAttempt(error, again ? now.plus(BACKOFF.get(attempt)) : null);
    }

    /**
     * 判断投递是否应跳过：场景已停用、平台或工作区已关闭该渠道、来源公告已撤回或过期、内部接收人已不是工作区有效成员
     *
     * @param message  消息
     * @param delivery 投递
     * @return {@link String} 跳过原因；可以发送时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private String skipReason(SysMessage message, SysMessageDelivery delivery) {
        // 1. 场景仍然启用
        MessageSceneRuntime scene = sysMessageSceneService.getRuntimeScene(message.getSceneCode());
        if (!scene.enabled()) {
            return I18nUtils.getMessage("message.skip.scene-disabled");
        }

        // 2. 渠道仍在场景中开启；渠道不可用是因为账号停用时不跳过，留给账号检查记为失败
        MessageSceneChannelState channel = scene.findChannel(delivery.getChannel()).orElse(null);
        if (channel == null || (!channel.available() && accountEnabled(delivery.getChannelCode()))) {
            return I18nUtils.getMessage("message.skip.channel-closed",
                MessageDisplayNames.channel(delivery.getChannel()));
        }

        // 3. 来自公告的消息，公告仍在发布中
        boolean announcement = fromAnnouncement(message);
        if (announcement && !sysAnnouncementService.isLive(message.getSourceId())) {
            return I18nUtils.getMessage("message.skip.announcement-offline");
        }

        // 4. 内部接收人仍是工作区有效成员；平台公告的接收人是各投放租户的成员，不属于平台工作区，发布时已按租户核对过
        boolean platformAnnouncement = announcement && message.getTenantId() == null;
        if (delivery.getReceiverType() == MessageReceiverType.USER && !platformAnnouncement && sysUserRepository
            .findActiveWorkspaceMemberIds(message.getTenantId(), List.of(delivery.getUserId())).isEmpty()) {
            return I18nUtils.getMessage("message.skip.member-inactive");
        }
        return null;
    }

    /**
     * 是否为公告发布或公告提醒产生的消息，来源 ID 即公告 ID
     *
     * @param message 消息
     * @return {@code boolean} 来自公告时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static boolean fromAnnouncement(SysMessage message) {
        String sceneCode = message.getSceneCode();
        return message.getSourceId() != null
            && (SysNoticeMessageSceneProvider.ANNOUNCEMENT_PUBLISH.code().equals(sceneCode)
            || SysNoticeMessageSceneProvider.ANNOUNCEMENT_REMIND.code().equals(sceneCode));
    }

    /**
     * 账号是否存在且启用
     *
     * @param code 账号编码
     * @return {@code boolean} 启用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private boolean accountEnabled(String code) {
        SysMessageChannel account = sysMessageChannelRepository.findByCode(code);
        return account != null && account.enabled();
    }

    /**
     * 按准备时固定的内容和请求快照组装投递命令：解密地址；短信带上模板和参数，邮件带上附件和页眉 Logo
     *
     * @param tenantId 投递所属工作区，平台为空
     * @param delivery 投递
     * @return {@link MessageDeliveryCommandDTO} 投递命令
     * @throws BizException 地址或附件不可用时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private MessageDeliveryCommandDTO buildCommand(Long tenantId, SysMessageDelivery delivery) {
        // 1. 解密并校验接收地址，取出准备投递时保存的请求快照
        String address = messageAddressCipher.decrypt(delivery.getAddressCipher());
        if (StringUtils.isBlank(address)) {
            throw BizException.i18n("message.delivery.address-unavailable");
        }
        MessageDeliveryPayload payload = Objects.requireNonNullElse(delivery.getPayloadSnapshot(),
            MessageDeliveryPayload.EMPTY);

        // 2. 短信使用已保存的服务商模板、签名和参数
        if (delivery.getChannel() == MessageChannel.SMS) {
            return MessageDeliveryCommandDTO.builder()
                .deliveryId(delivery.getId())
                .address(address)
                .receiverName(delivery.getReceiverName())
                .content(delivery.getContent())
                .templateCode(payload.templateCode())
                .signName(payload.signName())
                .params(payload.params())
                .build();
        }

        // 3. 即时通讯渠道携带标题、正文、消息格式、跳转链接与提醒目标，不附带邮件附件和 Logo
        if (delivery.getChannel().isInstantMessaging()) {
            return MessageDeliveryCommandDTO.builder()
                .deliveryId(delivery.getId())
                .address(address)
                .receiverName(delivery.getReceiverName())
                .subject(delivery.getTitle())
                .content(delivery.getContent())
                .format(payload.format())
                .actionUrl(payload.actionUrl())
                .actionLabel(payload.actionLabel())
                .extraTargets(payload.extraTargets())
                .build();
        }

        // 4. 邮件重新读取附件和 Logo，再组装投递命令
        List<MessageDeliveryCommandDTO.Attachment> attachments = new ArrayList<>(readAttachments(tenantId, payload.attachmentFileIds()));
        Optional.ofNullable(readLogo(payload)).ifPresent(attachments::add);
        return MessageDeliveryCommandDTO.builder()
            .deliveryId(delivery.getId())
            .address(address)
            .receiverName(delivery.getReceiverName())
            .subject(delivery.getTitle())
            .content(delivery.getContent())
            .attachments(attachments)
            .build();
    }

    /**
     * 读取邮件附件：有文件已删除、不属于消息所在工作区，或超出系统设置的数量和总大小时，整封邮件失败，不会去掉附件后照发
     *
     * @param tenantId 消息所在工作区，平台为空
     * @param fileIds  附件文件 ID，取自投递快照
     * @return {@link List} 附件
     * @throws BizException 附件不可用或超过上限时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private List<MessageDeliveryCommandDTO.Attachment> readAttachments(Long tenantId, List<Long> fileIds) {
        if (fileIds.isEmpty()) {
            return List.of();
        }
        // 发送时按当前的消息设置重新校验，期间文件可能被删除或上限被调低
        return sysMessageService.listAttachmentFiles(tenantId, fileIds).stream()
            .map(file -> MessageDeliveryCommandDTO.Attachment.builder()
                .fileName(file.getOriginalName())
                .contentType(file.getMimeType())
                .content(readBytes(file))
                .build())
            .toList();
    }

    /**
     * 读取邮件页眉 Logo，作为内嵌图片发送；Logo 不可用时只写日志，邮件照常发送
     *
     * @param payload 投递快照，提供 Logo 文件和所属租户
     * @return {@link MessageDeliveryCommandDTO.Attachment} 内嵌图片，没有 Logo 或不可用时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private MessageDeliveryCommandDTO.Attachment readLogo(MessageDeliveryPayload payload) {
        Long logoId = payload.logoFileId();
        if (logoId == null) {
            return null;
        }

        SysFile file = sysFileService.getInternalFile(logoId, payload.logoTenantId());
        if (file == null || file.getSizeBytes() > MessageSetting.EMAIL_LOGO_MAX_BYTES
            || !MessageSetting.isEmailLogoType(file.getMimeType())) {
            log.warn("邮件 Logo 不可用，本封邮件不带 Logo, fileId={}", logoId);
            return null;
        }

        try {
            return MessageDeliveryCommandDTO.Attachment.builder()
                .fileName(file.getOriginalName())
                .contentType(file.getMimeType())
                .content(readBytes(file))
                .contentId(MessageTemplateRenderer.EMAIL_LOGO_CID)
                .build();
        } catch (BizException ex) {
            log.warn("邮件 Logo 读取失败，本封邮件不带 Logo, fileId={}", logoId);
            return null;
        }
    }

    /**
     * 读取文件全部内容
     *
     * @param file 文件
     * @return {@code byte[]} 文件内容
     * @throws BizException 读取失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private byte[] readBytes(SysFile file) {
        try (FileContentDTO content = sysFileService.openInternal(file)) {
            return content.stream().readAllBytes();
        } catch (IOException | RuntimeException ex) {
            log.warn("邮件附件读取失败, fileId={}", file.getId(), ex);
            throw BizException.i18n("message.attachment.unavailable", file.getId());
        }
    }

    /**
     * 读取当前工作区内属于该消息的投递
     *
     * @param tenantId   当前工作区，平台为空
     * @param messageId  消息 ID
     * @param deliveryId 投递 ID
     * @return {@link SysMessageDelivery} 投递
     * @throws BizException 投递不存在或不属于该消息时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private SysMessageDelivery requireDelivery(Long tenantId, Long messageId, Long deliveryId) {
        SysMessageDelivery delivery = sysMessageDeliveryRepository.findById(tenantId, deliveryId);
        if (delivery == null || !Objects.equals(delivery.getMessageId(), messageId)) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "message.delivery.not-found");
        }
        return delivery;
    }

    /**
     * 清理任务调用：按平台设置的保留天数删除一批过期的发送明细；保留天数为 0 时不清理
     *
     * @param limit 本批最多删除的行数
     * @return {@code int} 删除的行数，不清理时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public int removeExpired(int limit) {
        int retentionDays = sysSettingValueService.getMessageSetting(null).deliveryRetentionDays();
        if (retentionDays <= 0) {
            return 0;
        }

        return sysMessageDeliveryRepository.removeExpired(Instant.now().minus(Duration.ofDays(retentionDays)), limit);
    }

    /**
     * 选择短信或邮件配额
     *
     * @param delivery 外部渠道投递
     * @return {@link TenantQuotaType} 配额
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static TenantQuotaType quotaType(SysMessageDelivery delivery) {
        return delivery.getChannel() == MessageChannel.SMS ? TenantQuotaType.SMS_MONTHLY : TenantQuotaType.EMAIL_MONTHLY;
    }

}
