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
import cn.zclabs.panova.infrastructure.datascope.DataScopeOwnershipBuilder;
import cn.zclabs.panova.modules.system.application.dto.recyclebin.SysRecycleBinQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.recyclebin.SysRecycleBinVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRecycleBin;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 回收站仓储；表不走租户拦截器，各方法显式限定工作区范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public interface SysRecycleBinRepository {

    /**
     * 新增回收站记录
     *
     * @param record 回收站实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    void save(SysRecycleBin record);

    /**
     * 按乐观锁版本号更新回收站记录
     *
     * @param record 回收站实体
     * @return {@code boolean} 更新成功返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    boolean update(SysRecycleBin record);

    /**
     * 在指定工作区内按业务类型与业务主键查找可恢复的回收站记录
     *
     * @param tenantId 租户 ID，平台后台为 {@code null}
     * @param bizType  业务类型编码
     * @param bizId    业务主键 ID
     * @return {@link SysRecycleBin} 匹配的可恢复记录，不存在时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    SysRecycleBin findRecyclableByBiz(Long tenantId, String bizType, Long bizId);

    /**
     * 按工作区和主键查询回收站记录
     *
     * @param tenantId 租户 ID，平台后台为 {@code null}
     * @param id       回收站记录 ID
     * @return {@link SysRecycleBin} 读取的记录，不存在或不属于该工作区时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    SysRecycleBin findByWorkspaceAndId(Long tenantId, Long id);

    /**
     * 分页查询指定工作区与可见范围的回收站记录
     *
     * @param tenantId   租户 ID，平台后台为 {@code null}
     * @param queryDTO   查询与分页参数
     * @param visibility 当前查看人的回收站可见业务类型与归属范围
     * @return {@link RPage} 回收站分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    RPage<SysRecycleBinVO> findPage(Long tenantId, SysRecycleBinQueryDTO queryDTO, Visibility visibility);

    /**
     * 跨工作区按主键升序分批查询已到期的可恢复记录，供后台定时清理任务使用
     *
     * @param now     当前时间，仅筛选 {@code expire_at < now} 的记录
     * @param afterId 上一批最大主键 ID，首批传 0
     * @param limit   单批最大条数
     * @return {@link List} 待清理记录列表（仅含必要调度字段）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    List<SysRecycleBin> findExpiredBatch(Instant now, long afterId, int limit);

    /**
     * 当前查看人在回收站列表查询中可见的业务类型及归属范围条件
     * <p>
     * 管理员放行当前工作区全部记录；普通成员按各已装配业务类型的 {@code READ} 归属范围生成 SQL 过滤条件
     *
     * @param unrestricted   是否不限数据范围（平台管理员或租户管理员为 {@code true}）
     * @param rulesByBizType 按业务类型编码索引的归属过滤规则，值为 {@link DataScopeOwnershipBuilder.AllowedOwnership#ALL} 表示该类型全量可见
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    record Visibility(boolean unrestricted,
                      Map<String, DataScopeOwnershipBuilder.AllowedOwnership> rulesByBizType) {

        /**
         * 当前工作区全部回收站记录均可见的规则实例
         */
        private static final Visibility UNRESTRICTED = new Visibility(true, Map.of());

        /**
         * 规范化业务类型规则映射为不可变副本
         */
        public Visibility {
            rulesByBizType = Map.copyOf(Objects.requireNonNullElse(rulesByBizType, Map.of()));
        }

        /**
         * 返回不限数据范围的可见性实例，用于平台与租户管理员查看回收站
         *
         * @return {@link Visibility} 无行级限制的可见性实例
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        public static Visibility allowAll() {
            return UNRESTRICTED;
        }

        /**
         * 判断当前查看人是否没有任何可见的业务类型记录
         *
         * @return {@code boolean} 非管理员且没有任何可见业务类型时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        public boolean isEmpty() {
            return !unrestricted && rulesByBizType.isEmpty();
        }
    }
}
