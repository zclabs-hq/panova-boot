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

package cn.zclabs.panova.modules.system.domain.repository;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageDeliveryQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageInboxQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageDeliveryStatsVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageDeliveryVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageInboxVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageDelivery;
import cn.zclabs.panova.modules.system.domain.model.MessageClaim;
import cn.zclabs.panova.modules.system.domain.model.MonitorMessageQueueSummary;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 投递仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
public interface SysMessageDeliveryRepository {

    /**
     * 批量新增一次准备产生的全部投递
     *
     * @param deliveries 投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    void saveAll(List<SysMessageDelivery> deliveries);

    /**
     * 按接收人分页：一位接收人只要有一条投递符合渠道、状态和关键字就算命中，按首条投递的先后排列
     *
     * @param tenantId     消息所属工作区，平台为空
     * @param messageId    消息 ID
     * @param queryDTO     分页、渠道和状态
     * @param keyword      接收人名称关键字，为空时不按关键字筛选
     * @param userIds      关键字命中的内部用户
     * @param receiverKeys 关键字是完整地址时对应的外部接收人标识
     * @return {@link RPage} 接收人标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    RPage<String> findReceiverKeyPage(Long tenantId, Long messageId, SysMessageDeliveryQueryDTO queryDTO, String keyword,
                                      Collection<Long> userIds, Collection<String> receiverKeys);

    /**
     * 查询这些接收人在一条消息下的全部投递，按接收人分组，组内按渠道排列
     *
     * @param tenantId     消息所属工作区，平台为空
     * @param messageId    消息 ID
     * @param receiverKeys 接收人标识
     * @return {@link Map} 接收人标识到投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    Map<String, List<SysMessageDeliveryVO>> findVOMapByReceiverKeys(Long tenantId, Long messageId, Collection<String> receiverKeys);

    /**
     * 一条消息的投递统计：接收人数，以及按渠道和状态的投递数
     *
     * @param tenantId  消息所属工作区，平台为空
     * @param messageId 消息 ID
     * @return {@link SysMessageDeliveryStatsVO} 统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    SysMessageDeliveryStatsVO findStats(Long tenantId, Long messageId);

    /**
     * 分页查询用户在当前工作区收到的站内信，只含发送成功的，可按标题筛选，按收到时间倒序
     *
     * @param tenantId 当前工作区，平台为空
     * @param userId   用户 ID
     * @param queryDTO 分页和筛选条件
     * @return {@link RPage} 站内信，不含正文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    RPage<SysMessageInboxVO> findInboxPage(Long tenantId, Long userId, SysMessageInboxQueryDTO queryDTO);

    /**
     * 统计用户在当前工作区的未读站内信
     *
     * @param tenantId 当前工作区，平台为空
     * @param userId   用户 ID
     * @return {@code long} 未读数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    long findInboxUnreadCount(Long tenantId, Long userId);

    /**
     * 查询用户的一条站内信，含正文
     *
     * @param tenantId 当前工作区，平台为空
     * @param userId   用户 ID
     * @param id       投递 ID
     * @return {@link SysMessageInboxVO} 站内信，不属于该用户或未发送成功时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    SysMessageInboxVO findInboxVO(Long tenantId, Long userId, Long id);

    /**
     * 标记一条站内信已读；已读过的保留首次时间
     *
     * @param tenantId 当前工作区，平台为空
     * @param userId   用户 ID
     * @param id       投递 ID
     * @param readAt   已读时间
     * @return {@code boolean} 本次是否由未读变为已读
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    boolean updateInboxRead(Long tenantId, Long userId, Long id, Instant readAt);

    /**
     * 把操作时已收到的未读站内信全部标记已读，之后到达的不受影响
     *
     * @param tenantId 当前工作区，平台为空
     * @param userId   用户 ID
     * @param readAt   已读时间，也是本次处理范围的截止时间
     * @return {@code int} 标记的条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    int updateInboxAllRead(Long tenantId, Long userId, Instant readAt);

    /**
     * 把一条已读的站内信改回未读，清空已读时间
     *
     * @param tenantId 当前工作区，平台为空
     * @param userId   用户 ID
     * @param id       投递 ID
     * @return {@code boolean} 本次是否由已读变为未读
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    boolean updateInboxUnread(Long tenantId, Long userId, Long id);

    /**
     * 把这些用户在该工作区、该场景下业务键以前缀开头的未读站内信记为已读；
     * 投递状态不限，公告个人记录不在范围内
     *
     * @param tenantId     工作区，平台为空
     * @param userIds      接收用户
     * @param sceneCode    场景编码
     * @param bizKeyPrefix 业务键前缀，按字面匹配
     * @param readAt       已读时间
     * @return {@link Set} 有站内信由未读变为已读的用户；并发下可能多出已被他人标记的用户，只用于提示刷新
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    Set<Long> updateInboxReadByBizKeyPrefix(Long tenantId, Collection<Long> userIds, String sceneCode,
                                            String bizKeyPrefix, Instant readAt);

    /**
     * 是否有投递固定使用该渠道账号；投递要沿原账号重试和核对，被引用的账号不能删除
     *
     * @param code 账号编码
     * @return {@code boolean} 有引用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    boolean existsByChannelCode(String code);

    /**
     * 领取到点的待发送投递，以及停在发送中超过时限的投递
     *
     * @param limit 本次最多领取的条数
     * @param stale 发送中多久未更新视为执行者已退出
     * @return {@link List} 领取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    List<MessageClaim> updateClaimDue(int limit, Duration stale);

    /**
     * 按工作区读取投递
     *
     * @param tenantId 工作区，平台为空
     * @param id       投递 ID
     * @return {@link SysMessageDelivery} 投递，不属于该工作区时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    SysMessageDelivery findById(Long tenantId, Long id);

    /**
     * 开始发送前刷新更新时间；投递已被其他执行者领取或处理时不生效
     *
     * @param id        投递 ID
     * @param claimedAt 领取时写入的更新时间
     * @param startedAt 开始发送的时间
     * @return {@code boolean} 刷新成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    boolean updateSendStart(Long id, Instant claimedAt, Instant startedAt);

    /**
     * 写回一次发送的结果；投递已不在发送中，或更新时间已不是本次开始发送时写入的值时不生效
     *
     * @param delivery 发送后的投递
     * @return {@code boolean} 写入成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    boolean updateSendResult(SysMessageDelivery delivery);

    /**
     * 用重新渲染的内容覆盖一条失败的投递，尝试次数清零；投递已不是失败状态时不生效
     *
     * @param delivery 重新渲染后的投递，ID 为原投递 ID
     * @return {@code boolean} 写入成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    boolean updateRetry(SysMessageDelivery delivery);

    /**
     * 查询本人在这些公告发布消息上的个人记录，用于显示已读和回执状态，以及判断锁定公告的发布名单
     *
     * @param messageIds 发布消息 ID
     * @param userId     用户 ID
     * @return {@link List} 个人记录，只含消息 ID、阅读和回执时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    List<SysMessageDelivery> findAnnouncementRows(Collection<Long> messageIds, Long userId);

    /**
     * 查询一条公告发布消息上的全部个人记录，用于阅读情况统计；锁定公告的发布名单也在其中
     *
     * @param messageId 发布消息 ID
     * @return {@link List} 个人记录，只含用户、阅读和回执时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    List<SysMessageDelivery> findAnnouncementRows(Long messageId);

    /**
     * 补建公告个人记录，已存在时保持原状
     *
     * @param tenantId  发布消息所属工作区，平台公告为空
     * @param messageId 发布消息 ID
     * @param userId    用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    void saveAnnouncementRow(Long tenantId, Long messageId, Long userId);

    /**
     * 一次补建多条公告个人记录，已存在的保持原状
     *
     * @param rows 公告个人记录，只使用所属工作区、发布消息 ID 和用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    void saveAnnouncementRows(Collection<SysMessageDelivery> rows);

    /**
     * 记录公告已读，保留首次阅读时间
     *
     * @param messageIds 发布消息 ID
     * @param userId     用户 ID
     * @param readAt     阅读时间
     * @return {@code int} 本次标记的条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    int updateAnnouncementRead(Collection<Long> messageIds, Long userId, Instant readAt);

    /**
     * 记录公告回执并补记已读，保留首次时间
     *
     * @param messageId 发布消息 ID
     * @param userId    用户 ID
     * @param receiptAt 回执时间
     * @return {@code boolean} 本次新记录回执时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    boolean updateAnnouncementReceipt(Long messageId, Long userId, Instant receiptAt);

    /**
     * 删除一批超过保留期的业务消息和手动消息明细；公告的个人状态、未结束的投递和未读的站内信保留，
     * 消息主记录及其幂等键不受影响
     *
     * @param before 创建时间早于此时刻的明细才删除
     * @param limit  本批最多删除的行数
     * @return {@code int} 删除的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    int removeExpired(Instant before, int limit);

    /**
     * 汇总全系统消息投递的待发送积压与指定时刻以来的失败数，供平台监控展示
     *
     * @param failedSince 统计失败数的起始时刻
     * @return {@link MonitorMessageQueueSummary} 消息投递积压汇总
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    MonitorMessageQueueSummary countMonitorBacklog(Instant failedSince);
}
