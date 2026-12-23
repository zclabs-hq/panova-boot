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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysCodeSequenceDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 编码计数 Mapper，递增和调大都是单条原子语句
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Mapper
public interface SysCodeSequenceMapper extends BaseMapper<SysCodeSequenceDO> {

    /**
     * 原子取号，计数键不存在时插入初始值，已存在时加增量，返回本次当前值
     * <p>
     * 租户列为空表示平台，唯一约束为 NULLS NOT DISTINCT；必须在独立短事务中执行，行锁持有到提交
     *
     * @param id           新行主键，仅插入分支使用
     * @param tenantId     租户 ID，平台为 {@code null}
     * @param ruleCode     规则编码
     * @param periodValue  周期值
     * @param dimKey       维度键
     * @param initialValue 计数键不存在时写入的值，即这一批最后一个流水值
     * @param delta        计数键已存在时增加的值，即数量乘以步长
     * @return {@link Long} 执行后的当前值，即这一批最后一个流水值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    Long insertOrAdvance(@Param("id") Long id, @Param("tenantId") Long tenantId,
                         @Param("ruleCode") String ruleCode, @Param("periodValue") String periodValue,
                         @Param("dimKey") String dimKey, @Param("initialValue") long initialValue,
                         @Param("delta") long delta);

    /**
     * 批量调大当前流水值，冲突时取较大值，不会调小
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param ruleCode 规则编码
     * @param items    待写入的计数键与值，计数键不能重复
     * @return {@link List} 每个计数键执行后的当前值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    List<SysCodeSequenceDO> insertOrRaiseAll(@Param("tenantId") Long tenantId,
                                             @Param("ruleCode") String ruleCode,
                                             @Param("items") List<SysCodeSequenceDO> items);
}
