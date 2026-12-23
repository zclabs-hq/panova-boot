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

import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogExceptionDO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogExceptionGroupDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import org.apache.ibatis.annotations.Param;

/**
 * 异常日志读写，列表分页使用条件构造器，聚合分页写在 XML 中
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
public interface LogExceptionMapper extends BaseMapper<LogExceptionDO> {

    /**
     * 按条件筛选异常事件后聚合，聚合排序写在 XML 中，不进入事件 WHERE
     *
     * @param page    分页
     * @param wrapper 时间与业务查询条件，不带排序
     * @return {@link IPage} 异常分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    IPage<LogExceptionGroupDO> selectGroupPage(IPage<LogExceptionGroupDO> page,
                                               @Param(Constants.WRAPPER) LambdaQueryWrapper<LogExceptionDO> wrapper);
}
