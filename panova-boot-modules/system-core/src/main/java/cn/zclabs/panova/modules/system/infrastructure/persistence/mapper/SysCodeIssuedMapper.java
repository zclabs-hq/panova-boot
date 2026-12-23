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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysCodeIssuedDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 已发编号 Mapper
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Mapper
public interface SysCodeIssuedMapper extends BaseMapper<SysCodeIssuedDO> {

    /**
     * 登记一个编号，已登记过时跳过
     * <p>
     * 租户列为空表示平台，唯一约束为 NULLS NOT DISTINCT；必须与递增在同一个短事务中执行
     *
     * @param id        主键
     * @param tenantId  租户 ID，平台为 {@code null}
     * @param ruleCode  规则编码
     * @param codeValue 待登记的编号
     * @return {@link String} 登记成功时为该编号，已登记过时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    String insertIgnoreDuplicate(@Param("id") Long id, @Param("tenantId") Long tenantId,
                                 @Param("ruleCode") String ruleCode, @Param("codeValue") String codeValue);
}
