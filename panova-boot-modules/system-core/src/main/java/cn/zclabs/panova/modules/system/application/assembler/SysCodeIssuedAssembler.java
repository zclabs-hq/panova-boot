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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeIssuedVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysCodeIssuedDO;
import org.mapstruct.Mapper;

/**
 * 已发放编号转换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysCodeIssuedAssembler {

    /**
     * 发放记录转视图
     *
     * @param dataObject 发放记录
     * @return {@link SysCodeIssuedVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    SysCodeIssuedVO toVO(SysCodeIssuedDO dataObject);
}
