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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysLoginSessionDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * 登录会话 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Mapper
public interface SysLoginSessionMapper extends BaseMapper<SysLoginSessionDO> {

    /**
     * 条件过期并返回实际更新行；必须再次核对 {@code expired_at}，避免扫描后已被续期的会话被改成 EXPIRED
     *
     * @param ids           扫描出的主键
     * @param now           判定时刻
     * @param activeStatus  ACTIVE 存储值
     * @param expiredStatus EXPIRED 存储值
     * @return {@link List} 实际更新的行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<SysLoginSessionDO> updateMarkExpiredReturning(@Param("ids") Collection<Long> ids,
                                                       @Param("now") Instant now,
                                                       @Param("activeStatus") Integer activeStatus,
                                                       @Param("expiredStatus") Integer expiredStatus);
}
