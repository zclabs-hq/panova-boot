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

package cn.zclabs.panova.modules.system.infrastructure.schedule;

import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.async.BackgroundBatchLoop;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.job.PanovaJob;
import cn.zclabs.panova.infrastructure.job.PanovaJobContext;
import cn.zclabs.panova.modules.system.application.service.SysAnnouncementService;
import cn.zclabs.panova.modules.system.application.service.SysMessageDeliveryService;
import cn.zclabs.panova.modules.system.application.service.SysMessageService;
import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;
import cn.zclabs.panova.modules.system.domain.event.MessageQueuedEvent;
import cn.zclabs.panova.modules.system.domain.model.MessageClaim;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/**
 * 准备预约消息并发送邮件、短信，同时处理预约公告及过期状态
 * 提交事件即时触发，调度中心定时补查；实例内单轮执行，多实例通过领取行锁去重
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Slf4j
@Component
public class MessageDispatchJob {

    /**
     * 任务名称，用于审计
     */
    private static final String JOB_NAME = "message-dispatch";

    /**
     * 每轮领取的消息数
     */
    private static final int PREPARE_BATCH = 20;

    /**
     * 每轮领取的投递数
     */
    private static final int SEND_BATCH = 50;

    /**
     * 预约公告发布和过期同步
     */
    private final SysAnnouncementService sysAnnouncementService;

    /**
     * 投递发送
     */
    private final SysMessageDeliveryService sysMessageDeliveryService;

    /**
     * 消息准备
     */
    private final SysMessageService sysMessageService;

    /**
     * 合并唤醒的处理循环
     */
    private final BackgroundBatchLoop batchLoop;

    /**
     * 并发发送外部渠道的执行器
     */
    private final TaskExecutor messageSendExecutor;

    /**
     * 注入按名称区分的线程池
     *
     * @param sysMessageService         消息服务
     * @param sysMessageDeliveryService 投递服务
     * @param sysAnnouncementService    公告服务
     * @param messageDispatchExecutor   处理线程
     * @param messageSendExecutor       发送线程
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageDispatchJob(SysMessageService sysMessageService,
                              SysMessageDeliveryService sysMessageDeliveryService,
                              SysAnnouncementService sysAnnouncementService,
                              @Qualifier("messageDispatchExecutor") TaskExecutor messageDispatchExecutor,
                              @Qualifier("messageSendExecutor") TaskExecutor messageSendExecutor) {
        this.sysMessageService = sysMessageService;
        this.sysMessageDeliveryService = sysMessageDeliveryService;
        this.sysAnnouncementService = sysAnnouncementService;
        this.batchLoop = new BackgroundBatchLoop(JOB_NAME, messageDispatchExecutor, this::dispatchDue);
        this.messageSendExecutor = messageSendExecutor;
    }

    /**
     * 每分钟执行一次，发布到点的预约公告，同步公告过期状态，再处理到点的消息和投递
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @SuppressWarnings("unused")
    @PanovaJob("panovaMessageDispatch")
    public void dispatchOnSchedule() {
        publishDueAnnouncements();
        try {
            int expired = BackgroundIdentity.callAsPlatform(JOB_NAME, sysAnnouncementService::updateExpired);
            PanovaJobContext.log("公告过期同步完成: {}", expired);
        } catch (RuntimeException ex) {
            log.warn("同步公告过期状态失败，下一分钟重试", ex);
        }
        batchLoop.trigger();
    }

    /**
     * 有新消息或新投递的事务提交后立即处理
     *
     * @param event 事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @TransactionalEventListener(fallbackExecution = true)
    public void onMessageQueued(MessageQueuedEvent event) {
        log.debug("有新消息或新投递待处理，事务提交后立即触发: eventId={}, occurredAt={}", event.getEventId(), event.getOccurredAt());
        batchLoop.trigger();
    }

    /**
     * 准备和发送各领取一批，两步都要执行
     *
     * @return {@code boolean} 任一步领满时为 true，说明可能还有
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    private boolean dispatchDue() {
        boolean prepared = prepareDue();
        boolean sent = sendDue();
        return prepared || sent;
    }

    /**
     * 领取到点的消息，逐条在所属工作区内准备；单条失败只写日志，超时后被重新领取
     *
     * @return {@code boolean} 是否领满，领满说明可能还有
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    private boolean prepareDue() {
        List<MessageClaim> claims = BackgroundIdentity.callAsPlatform(JOB_NAME,
            () -> sysMessageService.claimDueMessages(PREPARE_BATCH));
        for (MessageClaim claim : claims) {
            try {
                BackgroundIdentity.runInWorkspace(JOB_NAME, claim.tenantId(),
                    () -> sysMessageService.prepareMessage(claim));
            } catch (RuntimeException ex) {
                log.error("消息准备失败，稍后重新领取: messageId={}, tenantId={}", claim.id(), claim.tenantId(), ex);
            }
        }
        return claims.size() == PREPARE_BATCH;
    }

    /**
     * 领取待发送的投递，交给发送线程；发送线程忙不过来时由当前线程自己发送
     *
     * @return {@code boolean} 是否领满，领满说明可能还有
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    private boolean sendDue() {
        // 1. 以平台身份领取各工作区到点的投递
        List<MessageClaim> claims = BackgroundIdentity.callAsPlatform(JOB_NAME,
            () -> sysMessageDeliveryService.claimDueDeliveries(SEND_BATCH));

        // 2. 逐条提交发送任务，在投递所属工作区执行，发送异常在对应任务内记录
        for (MessageClaim claim : claims) {
            messageSendExecutor.execute(() -> {
                try {
                    BackgroundIdentity.runInWorkspace(JOB_NAME, claim.tenantId(),
                        () -> sysMessageDeliveryService.sendClaimed(claim));
                } catch (RuntimeException ex) {
                    log.error("消息发送失败，稍后重新领取: deliveryId={}, tenantId={}", claim.id(), claim.tenantId(), ex);
                }
            });
        }

        // 3. 本批达到上限时，通知后台循环继续领取
        return claims.size() == SEND_BATCH;
    }

    /**
     * 逐条在所属工作区内发布到点的预约公告；配置问题记给管理员并停止发布，其他故障只写日志，下一分钟再试
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private void publishDueAnnouncements() {
        // 1. 以平台身份查询各工作区到点的预约公告，查询失败时等待下一轮
        List<SysAnnouncement> due;
        try {
            due = BackgroundIdentity.callAsPlatform(JOB_NAME,
                sysAnnouncementService::listDuePublish);
        } catch (RuntimeException ex) {
            log.warn("查询到点的预约公告失败，下一分钟重试", ex);
            return;
        }

        // 2. 切换到每条公告所属工作区，再执行发布
        for (SysAnnouncement item : due) {
            Long id = item.getId();
            try {
                BackgroundIdentity.runInWorkspace(JOB_NAME, item.getTenantId(),
                    () -> sysAnnouncementService.publishScheduled(id));
            } catch (BizException ex) {
                // 3. 业务配置错误记入公告并停止自动发布，其他运行异常仅记录日志后等待重试
                String error = I18nUtils.getMessage(ex);
                BackgroundIdentity.runInWorkspace(JOB_NAME, item.getTenantId(),
                    () -> sysAnnouncementService.updatePublishFailed(id, error));
            } catch (RuntimeException ex) {
                log.warn("预约公告发布失败，下一分钟重试: announcementId={}, tenantId={}", id, item.getTenantId(), ex);
            }
        }
    }
}
