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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRecycleBinDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 通用回收站 Mapper
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Mapper
public interface SysRecycleBinMapper extends BaseMapper<SysRecycleBinDO> {

    /**
     * 按工作区和主键查询单条回收站记录
     *
     * @param tenantId 租户 ID，平台后台为 {@code null}
     * @param id       回收站记录 ID
     * @return {@link SysRecycleBinDO} 读取的记录，不存在或不属于该工作区时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    SysRecycleBinDO selectByWorkspaceAndId(@Param("tenantId") Long tenantId, @Param("id") Long id);

    /**
     * 跨工作区按主键游标分页查询已到期的可恢复记录，供定时清理任务分批处理
     *
     * @param status  可恢复状态码
     * @param now     当前时间，仅匹配 {@code expire_at < now}
     * @param afterId 上一批最大主键 ID
     * @param limit   单批最大条数
     * @return {@link List} 到期记录列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    List<SysRecycleBinDO> selectExpiredBatch(@Param("status") int status, @Param("now") Instant now,
                                             @Param("afterId") long afterId, @Param("limit") int limit);
}
