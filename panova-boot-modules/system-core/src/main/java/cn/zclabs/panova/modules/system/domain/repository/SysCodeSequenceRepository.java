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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeSequence;
import cn.zclabs.panova.modules.system.domain.valueobject.CodeSequenceKey;

import java.util.List;
import java.util.Map;

/**
 * 编码计数仓储，写入都是单条原子语句
 * <p>
 * 维度以键值对传入，转成存储用的维度键并检查长度由实现负责
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
public interface SysCodeSequenceRepository {

    /**
     * 原子取号，计数键不存在时以初始值创建，已存在时加增量
     *
     * @param key          计数键
     * @param initialValue 计数键不存在时写入的值
     * @param delta        计数键已存在时增加的值
     * @return {@code long} 执行后的当前值
     * @throws BizException 维度键超过长度上限时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    long saveOrAdvance(CodeSequenceKey key, long initialValue, long delta);

    /**
     * 批量调大当前流水值，已有值更大时保持不变，计数键不能重复
     *
     * @param tenantId  租户 ID，平台为 {@code null}
     * @param ruleCode  规则编码
     * @param sequences 待设置的计数键与值，只取周期值、维度和当前值
     * @return {@link List} 每个计数键设置后的当前值
     * @throws BizException 维度键超过长度上限时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    List<SysCodeSequence> saveOrRaiseAll(Long tenantId, String ruleCode, List<SysCodeSequence> sequences);

    /**
     * 批量查询同一工作区和规则下的已有计数值
     *
     * @param tenantId 租户 ID，平台为空
     * @param ruleCode 规则编码
     * @param keys     已校验并去重的计数键
     * @return {@link Map} 已存在的计数键和当前值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    Map<CodeSequenceKey, Long> findCurrentValues(Long tenantId, String ruleCode, List<CodeSequenceKey> keys);

    /**
     * 查询规则最近更新的计数行
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param ruleCode 规则编码
     * @param limit    最多返回的行数
     * @return {@link List} 按更新时间倒序的计数行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    List<SysCodeSequence> findRecentByRuleCode(Long tenantId, String ruleCode, int limit);
}
