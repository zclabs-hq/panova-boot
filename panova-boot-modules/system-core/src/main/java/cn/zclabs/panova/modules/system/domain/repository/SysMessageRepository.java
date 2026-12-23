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
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.domain.model.MessageClaim;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * 消息仓储；平台与租户的消息同表保存，查询都显式带上工作区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
public interface SysMessageRepository {

    /**
     * 在当前事务内锁住一个业务键，事务结束释放
     *
     * @param tenantId  工作区，平台为空
     * @param sceneCode 场景编码
     * @param bizKey    业务键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    void lockBizKey(Long tenantId, String sceneCode, String bizKey);

    /**
     * 按业务键查询
     *
     * @param tenantId  工作区，平台为空
     * @param sceneCode 场景编码
     * @param bizKey    业务键
     * @return {@link SysMessage} 消息，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    SysMessage findByBizKey(Long tenantId, String sceneCode, String bizKey);

    /**
     * 按 ID 查询工作区内的消息
     *
     * @param tenantId 工作区，平台为空
     * @param id       消息 ID
     * @return {@link SysMessage} 消息，不属于该工作区时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    SysMessage findById(Long tenantId, Long id);

    /**
     * 分页查询工作区内的发送记录，按记录创建时间倒序
     *
     * @param tenantId 工作区，平台为空
     * @param queryDTO 查询条件
     * @return {@link RPage} 发送记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    RPage<SysMessageVO> findPage(Long tenantId, SysMessageQueryDTO queryDTO);

    /**
     * 新增消息
     *
     * @param message 消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    void save(SysMessage message);

    /**
     * 领取到点的待准备消息，以及停在准备中超过时限的消息
     *
     * @param limit 本次最多领取的条数
     * @param stale 准备中多久未更新视为执行者已退出
     * @return {@link List} 领取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    List<MessageClaim> updateClaimDue(int limit, Duration stale);

    /**
     * 读取并锁住准备中的消息，须在事务中调用
     *
     * @param id 消息 ID
     * @return {@link SysMessage} 消息；已被其他执行者准备完成时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    SysMessage findClaimed(Long id);

    /**
     * 按版本号更新消息，调用方须先读出完整消息再修改，如写回准备结果
     *
     * @param message 消息
     * @return {@code boolean} 版本一致并更新成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    boolean update(SysMessage message);

    /**
     * 重试首次生成标题时补写，已有标题不被覆盖
     *
     * @param id    消息 ID
     * @param title 新生成的标题，空白时不写入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    void updateTitleIfAbsent(Long id, String title);

    /**
     * 取消尚未开始准备的消息
     *
     * @param tenantId 工作区，平台为空
     * @param id       消息 ID
     * @return {@code boolean} 取消成功时返回 true；已开始准备或已结束时返回 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    boolean updateCanceled(Long tenantId, Long id);

    /**
     * 修改尚未到点的手动预约的发送时间；业务消息的发送时间由业务决定，不在这里修改
     *
     * @param tenantId        工作区，平台为空
     * @param id              消息 ID
     * @param sendAt          新的发送时间
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code boolean} 修改成功时返回 true；不是手动预约、已开始准备、已结束或版本不匹配时返回 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    boolean updateScheduledSendAt(Long tenantId, Long id, Instant sendAt, Integer expectedVersion);

    /**
     * 按投递结果汇总状态、统计和实际发送时间；先锁住消息行再汇总，避免并发覆盖，须在事务中调用
     *
     * @param id 消息 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    void updateSummary(Long id);

    /**
     * 查询某个来源在某个场景下最近一条消息的创建时间，不限工作区；用于限制公告两次提醒的间隔
     *
     * @param sceneCode 场景编码
     * @param sourceId  来源 ID
     * @return {@link Instant} 创建时间，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    Instant findLatestCreatedAt(String sceneCode, Long sourceId);

    /**
     * 某个来源在某个场景下是否已有该业务键的消息，不限工作区；平台公告的一次提醒可能按租户拆成多条消息
     *
     * @param sceneCode 场景编码
     * @param sourceId  来源 ID
     * @param bizKey    业务键
     * @return {@code boolean} 已存在时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    boolean existsBySourceAndBizKey(String sceneCode, Long sourceId, String bizKey);

    /**
     * 平台跨租户读取消息，调用方须先校验专用查询权限
     *
     * @param id 消息 ID
     * @return {@link SysMessage} 消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    SysMessage findRecordById(Long id);
}
