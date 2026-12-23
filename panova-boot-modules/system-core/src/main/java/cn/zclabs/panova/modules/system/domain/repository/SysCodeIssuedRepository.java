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
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeIssuedQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeIssuedVO;

/**
 * 已发编号仓储：取号时登记，管理页按规则分页查看
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
public interface SysCodeIssuedRepository {

    /**
     * 登记一个编号，已登记过时跳过
     *
     * @param tenantId  租户 ID，平台为 {@code null}
     * @param ruleCode  规则编码
     * @param codeValue 待登记的编号
     * @return {@code boolean} 本次登记成功为 true，已登记过为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    boolean saveIgnoreDuplicate(Long tenantId, String ruleCode, String codeValue);

    /**
     * 分页查询一条规则在工作区内发出的编号，最近发出的在前
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param ruleCode 规则编码
     * @param queryDTO 分页和编号关键字
     * @return {@link RPage} 已发编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    RPage<SysCodeIssuedVO> findPage(Long tenantId, String ruleCode, SysCodeIssuedQueryDTO queryDTO);
}
