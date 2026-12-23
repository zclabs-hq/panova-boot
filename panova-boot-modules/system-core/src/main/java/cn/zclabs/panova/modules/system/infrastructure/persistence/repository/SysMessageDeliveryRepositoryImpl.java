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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlLikeUtils;
import cn.zclabs.panova.modules.system.api.enums.MessageDeliveryStatus;
import cn.zclabs.panova.modules.system.api.enums.MessageSourceType;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageDeliveryAssembler;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageDeliveryQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageInboxQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageDeliveryStatsVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageDeliveryVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageInboxVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageDelivery;
import cn.zclabs.panova.modules.system.domain.model.MessageClaim;
import cn.zclabs.panova.modules.system.domain.model.MonitorMessageQueueSummary;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageDeliveryRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDeliveryDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageDeliveryMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * 投递仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@Repository
@RequiredArgsConstructor
public class SysMessageDeliveryRepositoryImpl implements SysMessageDeliveryRepository {

    private final SysMessageDeliveryMapper sysMessageDeliveryMapper;
    private final SysMessageMapper sysMessageMapper;

    private final SysMessageDeliveryAssembler sysMessageDeliveryAssembler;

    @Override
    public void saveAll(List<SysMessageDelivery> deliveries) {
        if (deliveries.isEmpty()) {
            return;
        }
        List<SysMessageDeliveryDO> dataObjects = sysMessageDeliveryAssembler.toDOList(deliveries);
        sysMessageDeliveryMapper.insert(dataObjects);
        IntStream.range(0, deliveries.size())
            .forEach(index -> deliveries.get(index).setId(dataObjects.get(index).getId()));
    }

    @Override
    public RPage<String> findReceiverKeyPage(Long tenantId, Long messageId, SysMessageDeliveryQueryDTO queryDTO,
                                             String keyword, Collection<Long> userIds,
                                             Collection<String> receiverKeys) {
        List<String> statuses = BooleanUtils.isTrue(queryDTO.getAbnormal())
            ? MessageDeliveryStatus.ABNORMAL.stream().map(Enum::name).toList() : List.of();
        IPage<String> page = sysMessageDeliveryMapper.selectReceiverKeyPage(PageSupport.toPage(queryDTO), tenantId,
            messageId, StringUtils.trimToNull(queryDTO.getChannel()), StringUtils.trimToNull(queryDTO.getStatus()),
            statuses, StringUtils.trimToNull(keyword), userIds, receiverKeys);
        return PageSupport.toResult(page);
    }

    @Override
    public Map<String, List<SysMessageDeliveryVO>> findVOMapByReceiverKeys(Long tenantId, Long messageId,
                                                                           Collection<String> receiverKeys) {
        if (ObjectUtils.isEmpty(receiverKeys)) {
            return Map.of();
        }
        QueryConditions<SysMessageDeliveryDO> conditions = QueryConditions.lambda(SysMessageDeliveryDO.class)
            .eqAlways(SysMessageDeliveryDO::getMessageId, messageId)
            .inAlways(SysMessageDeliveryDO::getReceiverKey, receiverKeys);
        if (tenantId == null) {
            conditions.isNull(SysMessageDeliveryDO::getTenantId);
        } else {
            conditions.eqAlways(SysMessageDeliveryDO::getTenantId, tenantId);
        }
        LambdaQueryWrapper<SysMessageDeliveryDO> wrapper = conditions
            .orderByAsc(SysMessageDeliveryDO::getChannel, SysMessageDeliveryDO::getId)
            .build();
        return sysMessageDeliveryMapper.selectList(wrapper).stream()
            .collect(Collectors.groupingBy(SysMessageDeliveryDO::getReceiverKey,
                Collectors.mapping(sysMessageDeliveryAssembler::toVO, Collectors.toList())));
    }

    @Override
    public SysMessageDeliveryStatsVO findStats(Long tenantId, Long messageId) {
        return SysMessageDeliveryStatsVO.builder()
            .receivers(sysMessageDeliveryMapper.selectReceiverCount(tenantId, messageId))
            .counts(sysMessageDeliveryMapper.selectStatusCounts(tenantId, messageId))
            .build();
    }

    @Override
    public RPage<SysMessageInboxVO> findInboxPage(Long tenantId, Long userId, SysMessageInboxQueryDTO queryDTO) {
        QueryConditions<SysMessageDeliveryDO> conditions = inboxConditions(tenantId, userId)
            .like(SysMessageDeliveryDO::getTitle, StringUtils.trim(queryDTO.getTitle()));
        if (BooleanUtils.isTrue(queryDTO.getUnread())) {
            conditions.isNull(SysMessageDeliveryDO::getReadAt);
        }
        LambdaQueryWrapper<SysMessageDeliveryDO> wrapper = conditions
            .orderByDesc(SysMessageDeliveryDO::getCreatedAt, SysMessageDeliveryDO::getId)
            .build();
        IPage<SysMessageDeliveryDO> page = sysMessageDeliveryMapper.selectPage(PageSupport.toPage(queryDTO), wrapper);
        Map<Long, SysMessageDO> messages = findInboxMessages(page.getRecords());
        return PageSupport.toResult(page)
            .map(delivery -> sysMessageDeliveryAssembler.toInboxVO(delivery, messages.get(delivery.getMessageId())));
    }

    @Override
    public long findInboxUnreadCount(Long tenantId, Long userId) {
        LambdaQueryWrapper<SysMessageDeliveryDO> wrapper = inboxConditions(tenantId, userId)
            .isNull(SysMessageDeliveryDO::getReadAt)
            .build();
        return sysMessageDeliveryMapper.selectCount(wrapper);
    }

    @Override
    public SysMessageInboxVO findInboxVO(Long tenantId, Long userId, Long id) {
        LambdaQueryWrapper<SysMessageDeliveryDO> wrapper = inboxConditions(tenantId, userId)
            .eqAlways(SysMessageDeliveryDO::getId, id)
            .build();
        SysMessageDeliveryDO delivery = sysMessageDeliveryMapper.selectOne(wrapper);
        if (delivery == null) {
            return null;
        }
        return sysMessageDeliveryAssembler.toInboxDetailVO(delivery,
            sysMessageMapper.selectById(delivery.getMessageId()));
    }

    @Override
    public boolean updateInboxRead(Long tenantId, Long userId, Long id, Instant readAt) {
        LambdaUpdateWrapper<SysMessageDeliveryDO> wrapper = inboxUpdate(tenantId, userId)
            .set(SysMessageDeliveryDO::getReadAt, readAt)
            .eq(SysMessageDeliveryDO::getId, id)
            .isNull(SysMessageDeliveryDO::getReadAt)
            .build();
        return sysMessageDeliveryMapper.update(null, wrapper) > 0;
    }

    @Override
    public int updateInboxAllRead(Long tenantId, Long userId, Instant readAt) {
        LambdaUpdateWrapper<SysMessageDeliveryDO> wrapper = inboxUpdate(tenantId, userId)
            .set(SysMessageDeliveryDO::getReadAt, readAt)
            .isNull(SysMessageDeliveryDO::getReadAt)
            .le(SysMessageDeliveryDO::getCreatedAt, readAt)
            .build();
        return sysMessageDeliveryMapper.update(null, wrapper);
    }

    @Override
    public boolean updateInboxUnread(Long tenantId, Long userId, Long id) {
        LambdaUpdateWrapper<SysMessageDeliveryDO> wrapper = inboxUpdate(tenantId, userId)
            .setNull(SysMessageDeliveryDO::getReadAt)
            .eq(SysMessageDeliveryDO::getId, id)
            .isNotNull(SysMessageDeliveryDO::getReadAt)
            .build();
        return sysMessageDeliveryMapper.update(null, wrapper) > 0;
    }

    @Override
    public Set<Long> updateInboxReadByBizKeyPrefix(Long tenantId, Collection<Long> userIds, String sceneCode,
                                                   String bizKeyPrefix, Instant readAt) {
        // 1. 从用户的站内投递出发找出未读行，按消息的场景和业务键前缀过滤，前缀中的通配符先转义
        List<SysMessageDeliveryDO> unread = sysMessageDeliveryMapper.selectInboxUnreadByBizKeyPrefix(tenantId,
            userIds, sceneCode, SqlLikeUtils.startsWith(bizKeyPrefix));
        if (unread.isEmpty()) {
            return Set.of();
        }

        // 2. 按 ID 标记已读，期间已被本人打开的行保留首次已读时间
        LambdaUpdateWrapper<SysMessageDeliveryDO> wrapper = UpdateConditions.lambda(SysMessageDeliveryDO.class)
            .set(SysMessageDeliveryDO::getReadAt, readAt)
            .set(SysMessageDeliveryDO::getUpdatedAt, readAt)
            .in(SysMessageDeliveryDO::getId, unread.stream().map(SysMessageDeliveryDO::getId).toList())
            .isNull(SysMessageDeliveryDO::getReadAt)
            .build();
        if (sysMessageDeliveryMapper.update(null, wrapper) == 0) {
            return Set.of();
        }
        return unread.stream().map(SysMessageDeliveryDO::getUserId).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * 个人收件箱的范围：当前工作区、本人、站内信、发送成功；公告个人记录在公告页签另行查询
     *
     * @param tenantId 当前工作区，平台为空
     * @param userId   用户 ID
     * @return {@link QueryConditions} 查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static QueryConditions<SysMessageDeliveryDO> inboxConditions(Long tenantId, Long userId) {
        QueryConditions<SysMessageDeliveryDO> conditions = QueryConditions.lambda(SysMessageDeliveryDO.class)
            .eqAlways(SysMessageDeliveryDO::getUserId, userId)
            .eqAlways(SysMessageDeliveryDO::getChannel, MessageChannel.IN_APP.name())
            .eqAlways(SysMessageDeliveryDO::getStatus, MessageDeliveryStatus.SUCCEEDED.name())
            .neAlways(SysMessageDeliveryDO::getSourceType, MessageSourceType.ANNOUNCEMENT.name());
        if (tenantId == null) {
            conditions.isNull(SysMessageDeliveryDO::getTenantId);
        } else {
            conditions.eqAlways(SysMessageDeliveryDO::getTenantId, tenantId);
        }
        return conditions;
    }

    /**
     * 个人收件箱的更新范围，与查询范围一致，同时刷新更新时间
     *
     * @param tenantId 当前工作区，平台为空
     * @param userId   用户 ID
     * @return {@link UpdateConditions} 更新条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static UpdateConditions<SysMessageDeliveryDO> inboxUpdate(Long tenantId, Long userId) {
        UpdateConditions<SysMessageDeliveryDO> conditions = UpdateConditions.lambda(SysMessageDeliveryDO.class)
            .set(SysMessageDeliveryDO::getUpdatedAt, Instant.now())
            .eq(SysMessageDeliveryDO::getUserId, userId)
            .eq(SysMessageDeliveryDO::getChannel, MessageChannel.IN_APP.name())
            .eq(SysMessageDeliveryDO::getStatus, MessageDeliveryStatus.SUCCEEDED.name())
            .ne(SysMessageDeliveryDO::getSourceType, MessageSourceType.ANNOUNCEMENT.name());
        return tenantId == null
            ? conditions.isNull(SysMessageDeliveryDO::getTenantId)
            : conditions.eq(SysMessageDeliveryDO::getTenantId, tenantId);
    }

    /**
     * 批量读取一页站内信所属的消息，用于补充分类、优先级和跳转目标
     *
     * @param deliveries 一页投递
     * @return {@link Map} 消息 ID 到消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private Map<Long, SysMessageDO> findInboxMessages(List<SysMessageDeliveryDO> deliveries) {
        List<Long> messageIds = deliveries.stream().map(SysMessageDeliveryDO::getMessageId).distinct().toList();
        if (messageIds.isEmpty()) {
            return Map.of();
        }
        return sysMessageMapper.selectByIds(messageIds).stream()
            .collect(Collectors.toMap(SysMessageDO::getId, Function.identity()));
    }

    @Override
    public boolean existsByChannelCode(String code) {
        return sysMessageDeliveryMapper.exists(QueryConditions.lambda(SysMessageDeliveryDO.class)
            .eqAlways(SysMessageDeliveryDO::getChannelCode, code).build());
    }

    @Override
    public List<MessageClaim> updateClaimDue(int limit, Duration stale) {
        return sysMessageDeliveryMapper.updateClaimDue(limit, stale.toSeconds()).stream()
            .map(row -> new MessageClaim(row.getId(), row.getTenantId(), row.getUpdatedAt()))
            .toList();
    }

    @Override
    public SysMessageDelivery findById(Long tenantId, Long id) {
        QueryConditions<SysMessageDeliveryDO> conditions = QueryConditions.lambda(SysMessageDeliveryDO.class)
            .eqAlways(SysMessageDeliveryDO::getId, id);
        if (tenantId == null) {
            conditions.isNull(SysMessageDeliveryDO::getTenantId);
        } else {
            conditions.eqAlways(SysMessageDeliveryDO::getTenantId, tenantId);
        }
        return sysMessageDeliveryAssembler.toEntity(sysMessageDeliveryMapper.selectOne(conditions.build()));
    }

    @Override
    public boolean updateSendStart(Long id, Instant claimedAt, Instant startedAt) {
        if (id == null || claimedAt == null || startedAt == null) {
            return false;
        }
        return sysMessageDeliveryMapper.updateSendStart(id, claimedAt, startedAt) > 0;
    }

    @Override
    public boolean updateSendResult(SysMessageDelivery delivery) {
        return sysMessageDeliveryMapper.updateSendResult(sysMessageDeliveryAssembler.toDO(delivery)) > 0;
    }

    @Override
    public boolean updateRetry(SysMessageDelivery delivery) {
        SysMessageDeliveryDO values = sysMessageDeliveryAssembler.toDO(delivery);
        values.setId(null);
        LambdaUpdateWrapper<SysMessageDeliveryDO> wrapper = UpdateConditions.lambda(SysMessageDeliveryDO.class)
            .set(SysMessageDeliveryDO::getNextAttemptAt, delivery.getNextAttemptAt())
            .setNull(SysMessageDeliveryDO::getProviderMessageId)
            .set(SysMessageDeliveryDO::getLastError, delivery.getLastError())
            .set(SysMessageDeliveryDO::getUpdatedAt, Instant.now())
            .eq(SysMessageDeliveryDO::getId, delivery.getId())
            .eq(SysMessageDeliveryDO::getStatus, MessageDeliveryStatus.FAILED.name())
            .build();
        return sysMessageDeliveryMapper.update(values, wrapper) > 0;
    }

    @Override
    public List<SysMessageDelivery> findAnnouncementRows(Collection<Long> messageIds, Long userId) {
        if (messageIds.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapper<SysMessageDeliveryDO> wrapper = announcementConditions()
            .inAlways(SysMessageDeliveryDO::getMessageId, messageIds)
            .eqAlways(SysMessageDeliveryDO::getUserId, userId)
            .select(SysMessageDeliveryDO::getId, SysMessageDeliveryDO::getMessageId, SysMessageDeliveryDO::getUserId,
                SysMessageDeliveryDO::getReadAt, SysMessageDeliveryDO::getReceiptAt)
            .build();
        return sysMessageDeliveryMapper.selectList(wrapper).stream().map(sysMessageDeliveryAssembler::toEntity).toList();
    }

    @Override
    public List<SysMessageDelivery> findAnnouncementRows(Long messageId) {
        LambdaQueryWrapper<SysMessageDeliveryDO> wrapper = announcementConditions()
            .eqAlways(SysMessageDeliveryDO::getMessageId, messageId)
            .select(SysMessageDeliveryDO::getId, SysMessageDeliveryDO::getMessageId, SysMessageDeliveryDO::getUserId,
                SysMessageDeliveryDO::getReadAt, SysMessageDeliveryDO::getReceiptAt)
            .build();
        return sysMessageDeliveryMapper.selectList(wrapper).stream().map(sysMessageDeliveryAssembler::toEntity).toList();
    }

    @Override
    public void saveAnnouncementRow(Long tenantId, Long messageId, Long userId) {
        sysMessageDeliveryMapper.insertAnnouncementRows(List.of(announcementRow(tenantId, messageId, userId)));
    }

    @Override
    public void saveAnnouncementRows(Collection<SysMessageDelivery> rows) {
        if (rows.isEmpty()) {
            return;
        }
        sysMessageDeliveryMapper.insertAnnouncementRows(rows.stream()
            .map(row -> announcementRow(row.getTenantId(), row.getMessageId(), row.getUserId())).toList());
    }

    /**
     * 公告个人记录的写入参数，其余列由插入语句固定
     *
     * @param tenantId  发布消息所属工作区，平台公告为空
     * @param messageId 发布消息 ID
     * @param userId    用户 ID
     * @return {@link SysMessageDeliveryDO} 带新 ID 的写入参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static SysMessageDeliveryDO announcementRow(Long tenantId, Long messageId, Long userId) {
        SysMessageDeliveryDO row = new SysMessageDeliveryDO();
        row.setId(IdWorker.getId());
        row.setTenantId(tenantId);
        row.setMessageId(messageId);
        row.setUserId(userId);
        return row;
    }

    @Override
    public int updateAnnouncementRead(Collection<Long> messageIds, Long userId, Instant readAt) {
        if (messageIds.isEmpty()) {
            return 0;
        }
        LambdaUpdateWrapper<SysMessageDeliveryDO> wrapper = announcementUpdate(userId)
            .set(SysMessageDeliveryDO::getReadAt, readAt)
            .in(SysMessageDeliveryDO::getMessageId, messageIds)
            .isNull(SysMessageDeliveryDO::getReadAt)
            .build();
        return sysMessageDeliveryMapper.update(null, wrapper);
    }

    @Override
    public boolean updateAnnouncementReceipt(Long messageId, Long userId, Instant receiptAt) {
        LambdaUpdateWrapper<SysMessageDeliveryDO> wrapper = announcementUpdate(userId)
            .set(SysMessageDeliveryDO::getReceiptAt, receiptAt)
            // 同一 UPDATE 右侧读到的是更新前的 receipt_at（仍为空），首次阅读时间直接取本次回执时间
            .setSql("read_at = COALESCE(read_at, {0})", receiptAt)
            .eq(SysMessageDeliveryDO::getMessageId, messageId)
            .isNull(SysMessageDeliveryDO::getReceiptAt)
            .build();
        return sysMessageDeliveryMapper.update(null, wrapper) > 0;
    }

    /**
     * 公告个人记录：公告来源的站内行
     *
     * @return {@link QueryConditions} 查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static QueryConditions<SysMessageDeliveryDO> announcementConditions() {
        return QueryConditions.lambda(SysMessageDeliveryDO.class)
            .eqAlways(SysMessageDeliveryDO::getSourceType, MessageSourceType.ANNOUNCEMENT.name())
            .eqAlways(SysMessageDeliveryDO::getChannel, MessageChannel.IN_APP.name());
    }

    /**
     * 本人公告个人记录的更新范围，同时刷新更新时间
     *
     * @param userId 用户 ID
     * @return {@link UpdateConditions} 更新条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static UpdateConditions<SysMessageDeliveryDO> announcementUpdate(Long userId) {
        return UpdateConditions.lambda(SysMessageDeliveryDO.class)
            .set(SysMessageDeliveryDO::getUpdatedAt, Instant.now())
            .eq(SysMessageDeliveryDO::getSourceType, MessageSourceType.ANNOUNCEMENT.name())
            .eq(SysMessageDeliveryDO::getChannel, MessageChannel.IN_APP.name())
            .eq(SysMessageDeliveryDO::getUserId, userId);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Override
    public int removeExpired(Instant before, int limit) {
        return sysMessageDeliveryMapper.deleteExpired(before, limit);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Override
    public MonitorMessageQueueSummary countMonitorBacklog(Instant failedSince) {
        long pending = sysMessageDeliveryMapper.selectCount(QueryConditions.lambda(SysMessageDeliveryDO.class)
            .inAlways(SysMessageDeliveryDO::getStatus, List.of(
                MessageDeliveryStatus.PENDING.name(), MessageDeliveryStatus.SENDING.name()))
            .build());
        long failed = sysMessageDeliveryMapper.selectCount(QueryConditions.lambda(SysMessageDeliveryDO.class)
            .eqAlways(SysMessageDeliveryDO::getStatus, MessageDeliveryStatus.FAILED.name())
            .ge(SysMessageDeliveryDO::getUpdatedAt, failedSince)
            .build());
        return new MonitorMessageQueueSummary(pending, failed);
    }
}
