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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMenuDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 菜单 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Mapper
public interface SysMenuMapper extends BaseMapper<SysMenuDO> {

    /**
     * 查询用户通过角色获得的菜单列表
     *
     * @param userId          用户 ID
     * @param platformContext 是否平台工作区
     * @return {@link List} 菜单数据对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysMenuDO> selectListByUserId(@Param("userId") Long userId,
                                       @Param("platformContext") boolean platformContext);

    /**
     * 查询全部启用菜单，供平台管理员使用；上级菜单禁用时不返回其下级菜单，也不按角色过滤
     *
     * @return {@link List} 菜单数据对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysMenuDO> selectAllEnabled();
}
