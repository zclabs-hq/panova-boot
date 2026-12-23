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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysAnnouncementDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 公告 Mapper
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Mapper
public interface SysAnnouncementMapper extends BaseMapper<SysAnnouncementDO> {

    /**
     * 查询到点待发布的预约公告；记有发布错误、等待人工修正的预约不在其中
     *
     * @param limit 本次最多处理的条数
     * @return {@link List} 只含 ID 和所属租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    List<SysAnnouncementDO> selectDuePublish(@Param("limit") int limit);

    /**
     * 把到达过期时间的已发布公告标记为已过期；查看时另按过期时间判断，这里只同步管理列表的状态
     *
     * @return {@code int} 更新条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    int updateExpired();

    /**
     * 按工作区查询单条已逻辑删除的公告，供回收站恢复前校验状态
     *
     * @param tenantId 租户 ID，平台公告为 {@code null}
     * @param id       公告 ID
     * @return {@link SysAnnouncementDO} 已删除公告，不存在或不属于该工作区时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    SysAnnouncementDO selectDeletedById(@Param("tenantId") Long tenantId, @Param("id") Long id);

    /**
     * 按工作区恢复一条已逻辑删除的公告，还原删除标记并递增版本号
     *
     * @param tenantId      租户 ID，平台公告为 {@code null}
     * @param id            公告 ID
     * @param updatedAt     恢复时间
     * @param updatedBy     恢复人 ID
     * @param updatedByName 恢复人名称
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    int updateRestoreDeleted(@Param("tenantId") Long tenantId, @Param("id") Long id,
                             @Param("updatedAt") Instant updatedAt, @Param("updatedBy") Long updatedBy,
                             @Param("updatedByName") String updatedByName);

    /**
     * 按工作区物理删除一条已逻辑删除的公告，供回收站彻底删除与到期清理使用
     *
     * @param tenantId 租户 ID，平台公告为 {@code null}
     * @param id       公告 ID
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    int deletePurgedById(@Param("tenantId") Long tenantId, @Param("id") Long id);
}
