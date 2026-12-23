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

package cn.zclabs.panova.modules.system.infrastructure.persistence.mapper;

import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageDeliveryCountVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDeliveryDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * 投递 Mapper
 * <p>
 * 外部渠道投递的领取和结果回写各是一条带状态条件的语句，时间取数据库时钟
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Mapper
public interface SysMessageDeliveryMapper extends BaseMapper<SysMessageDeliveryDO> {

    /**
     * 领取到点的待发送投递，以及停在发送中超过时限的投递（执行者在发送途中退出）
     * 被其他实例锁住的行直接跳过；超时的投递重新发送，接收人可能收到重复消息
     *
     * @param limit        本次最多领取的条数
     * @param staleSeconds 发送中多久未更新视为执行者已退出，须大于渠道的最长超时
     * @return {@link List} 领取结果，只含 ID、租户、消息 ID 和领取时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    List<SysMessageDeliveryDO> updateClaimDue(@Param("limit") int limit, @Param("staleSeconds") long staleSeconds);

    /**
     * 开始发送前刷新更新时间，只在投递仍为发送中且未被重新领取时生效；排队等待发送线程的时间不计入超时
     *
     * @param id        投递 ID
     * @param claimedAt 领取时写入的更新时间
     * @param startedAt 开始发送的时间，精确到微秒
     * @return {@code int} 更新行数，为 0 说明投递已被其他执行者领取或处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    int updateSendStart(@Param("id") Long id, @Param("claimedAt") Instant claimedAt, @Param("startedAt") Instant startedAt);

    /**
     * 写回一次发送的结果，只在投递仍为发送中且更新时间仍是本次开始发送时写入的值时生效；
     * 超时被重新领取后更新时间已经变化，旧执行者的结果不再覆盖
     *
     * @param delivery 只用到 ID、状态、尝试次数、下次尝试时间、服务商消息 ID、发送时间、错误摘要和开始发送时间（更新时间）
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    int updateSendResult(SysMessageDeliveryDO delivery);

    /**
     * 一条语句写入多条公告个人记录，已存在的不做任何修改；普通公告首次阅读和全部已读时调用，并发阅读只保留一行
     *
     * @param rows 记录，只读取 ID、所属工作区、发布消息 ID 和用户 ID，不可为空
     * @return {@code int} 新写入的条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    int insertAnnouncementRows(@Param("rows") Collection<SysMessageDeliveryDO> rows);

    /**
     * 分页读取有匹配投递的接收人，按首条匹配投递排序
     *
     * @param page         分页参数
     * @param tenantId     消息所属工作区，平台为空
     * @param messageId    消息 ID
     * @param channel      渠道，为空时不筛选
     * @param status       投递状态，为空时不筛选
     * @param statuses     只看异常时的投递状态范围，为空时不筛选
     * @param keyword      接收人名称关键字，为空时不按关键字筛选
     * @param userIds      关键字命中的内部用户
     * @param receiverKeys 关键字是完整地址时对应的外部接收人标识
     * @return {@link IPage} 接收人标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    IPage<String> selectReceiverKeyPage(IPage<String> page, @Param("tenantId") Long tenantId,
                                        @Param("messageId") Long messageId, @Param("channel") String channel,
                                        @Param("status") String status,
                                        @Param("statuses") Collection<String> statuses,
                                        @Param("keyword") String keyword,
                                        @Param("userIds") Collection<Long> userIds,
                                        @Param("receiverKeys") Collection<String> receiverKeys);

    /**
     * 一条消息的接收人数
     *
     * @param tenantId  消息所属工作区，平台为空
     * @param messageId 消息 ID
     * @return {@code long} 接收人数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    long selectReceiverCount(@Param("tenantId") Long tenantId, @Param("messageId") Long messageId);

    /**
     * 一条消息按渠道和状态的投递数
     *
     * @param tenantId  消息所属工作区，平台为空
     * @param messageId 消息 ID
     * @return {@link List} 每个渠道和状态组合一行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    List<SysMessageDeliveryCountVO> selectStatusCounts(@Param("tenantId") Long tenantId,
                                                       @Param("messageId") Long messageId);

    /**
     * 查找指定工作区和场景中业务键匹配前缀的未读站内投递，不限投递状态，排除公告个人记录
     *
     * @param tenantId   工作区，平台为空
     * @param userIds    接收用户，不能为空集合
     * @param sceneCode  场景编码
     * @param bizKeyLike 已转义通配符的前缀匹配模式
     * @return {@link List} 投递，只含 ID 和用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    List<SysMessageDeliveryDO> selectInboxUnreadByBizKeyPrefix(@Param("tenantId") Long tenantId,
                                                               @Param("userIds") Collection<Long> userIds,
                                                               @Param("sceneCode") String sceneCode,
                                                               @Param("bizKeyLike") String bizKeyLike);

    /**
     * 物理删除一批超过保留期的业务消息和手动消息明细；公告的名单、阅读和回执状态不在范围内，
     * 未结束的投递和未读的站内信保留
     *
     * @param before 创建时间早于此时刻的明细才删除
     * @param limit  本批最多删除的行数
     * @return {@code int} 删除的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    int deleteExpired(@Param("before") Instant before, @Param("limit") int limit);
}
