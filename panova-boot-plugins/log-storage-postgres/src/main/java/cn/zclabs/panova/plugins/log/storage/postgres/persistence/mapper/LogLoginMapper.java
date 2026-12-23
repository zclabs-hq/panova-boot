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

package cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper;

import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogLoginDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 登录日志读写，列表分页使用条件构造器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
public interface LogLoginMapper extends BaseMapper<LogLoginDO> {

}
