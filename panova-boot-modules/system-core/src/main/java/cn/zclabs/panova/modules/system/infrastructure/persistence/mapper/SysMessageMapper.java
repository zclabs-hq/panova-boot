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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 消息 Mapper
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Mapper
public interface SysMessageMapper extends BaseMapper<SysMessageDO> {

    /**
     * 对业务键加事务级咨询锁，事务结束自动释放；同一业务键的并发发送排队执行，先查后插不会重复
     *
     * @param key 由工作区、场景和业务键拼成的锁键
     * @return {@link Integer} 固定为 1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    Integer selectBizKeyLock(@Param("key") String key);

    /**
     * 领取到点的待准备消息，以及停在准备中超过时限的消息（执行者在领取后、准备前退出）
     * 正在准备的消息持有行锁，会被 SKIP LOCKED 跳过，不会被重复领取
     *
     * @param limit        本次最多领取的条数
     * @param staleSeconds 准备中多久未更新视为执行者已退出
     * @return {@link List} 领取到的消息，只含 ID、租户和领取时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    List<SysMessageDO> updateClaimDue(@Param("limit") int limit, @Param("staleSeconds") long staleSeconds);

    /**
     * 读取并锁住准备中的消息；已被其他执行者准备完成时返回空
     *
     * @param id 消息 ID
     * @return {@link SysMessageDO} 消息，未命中时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    SysMessageDO selectClaimed(@Param("id") Long id);

    /**
     * 锁住消息行，让随后的汇总语句读到其他发送线程已提交的结果
     *
     * @param id 消息 ID
     * @return {@link Long} 消息 ID，不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    Long selectLock(@Param("id") Long id);

    /**
     * 按投递结果汇总状态、统计和最近一次成功发送时间：有待发送或发送中的为处理中，全部结束后按成功和失败汇总
     * 公告的站内名单和阅读行不参与；没有可汇总的投递时不改动
     *
     * @param id 消息 ID
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    int updateSummary(@Param("id") Long id);
}
