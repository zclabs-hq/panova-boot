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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageSceneDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 消息场景配置 Mapper
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Mapper
public interface SysMessageSceneMapper extends BaseMapper<SysMessageSceneDO> {

    /**
     * 统计各工作区引用该渠道账号的场景配置，不区分租户
     *
     * @param code 账号编码
     * @return {@code long} 引用的配置数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    long selectChannelReferenceCount(@Param("code") String code);

    /**
     * 查询各工作区关联了该模板编码的场景配置，不区分租户
     *
     * @param code 模板编码
     * @return {@link List} 配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<SysMessageSceneDO> selectByTemplateCode(@Param("code") String code);
}
