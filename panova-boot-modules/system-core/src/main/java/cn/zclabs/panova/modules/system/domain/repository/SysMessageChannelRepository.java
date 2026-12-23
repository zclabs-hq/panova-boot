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

import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageChannelVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageChannel;

import java.util.List;
import java.util.Set;

/**
 * 渠道账号仓储；账号只属于平台，租户场景配置也从这里选择，读取不受当前工作区影响
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
public interface SysMessageChannelRepository
    extends Repository<SysMessageChannel, SysMessageChannelVO, SysMessageChannelQueryDTO, Long> {

    /**
     * 查询全部未删除的账号，按渠道类型和编码排序；不读取配置和密钥
     *
     * @return {@link List} 渠道账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    List<SysMessageChannel> findAll();

    /**
     * 读取投递需要的账号和配置，包括显式绑定的账号及未绑定渠道的启用默认账号
     *
     * @param codes        场景绑定的账号编码
     * @param defaultTypes 需要默认账号的渠道类型
     * @return {@link List} 带驱动配置的渠道账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    List<SysMessageChannel> findDeliveryAccounts(Set<String> codes, Set<String> defaultTypes);

    /**
     * 按编码读取未删除的账号，含配置和密钥密文
     *
     * @param code 账号编码
     * @return {@link SysMessageChannel} 账号，不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    SysMessageChannel findByCode(String code);

    /**
     * 编码是否已被使用；已删除的账号也算，编码被历史投递引用，不能复用
     *
     * @param code 账号编码
     * @return {@code boolean} 已使用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    boolean existsAnyByCode(String code);

    /**
     * 修改状态并递增版本
     *
     * @param id     账号 ID
     * @param status 目标状态
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    int updateStatus(Long id, Integer status);

    /**
     * 取消某渠道类型当前的默认账号，需与 {@link #markDefault(Long)} 在同一事务中执行
     *
     * @param channelType 渠道类型
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    int clearDefault(String channelType);

    /**
     * 将启用的账号设为其渠道类型的默认账号
     *
     * @param id 账号 ID
     * @return {@code int} 更新行数；账号不存在或已停用时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    int markDefault(Long id);
}
