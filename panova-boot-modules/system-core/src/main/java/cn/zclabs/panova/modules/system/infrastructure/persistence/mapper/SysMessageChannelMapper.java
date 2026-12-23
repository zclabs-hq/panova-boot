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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageChannelDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 渠道账号 Mapper
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Mapper
public interface SysMessageChannelMapper extends BaseMapper<SysMessageChannelDO> {

    /**
     * 统计使用该编码的账号，包括已删除的；编码唯一约束不带逻辑删除条件
     *
     * @param code 账号编码
     * @return {@code long} 行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    long selectCodeCount(@Param("code") String code);
}
