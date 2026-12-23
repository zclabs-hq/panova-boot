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
import cn.zclabs.panova.modules.system.controller.vo.auth.SysAuthMenuTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * 认证菜单树对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysAuthMenuTreeAssembler {

    /**
     * 菜单返回对象 → {@link SysAuthMenuTreeVO}（剥离审计等管理端字段）
     *
     * @param menu 菜单返回对象
     * @return {@link SysAuthMenuTreeVO} 认证菜单树节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Mapping(target = "children", ignore = true)
    SysAuthMenuTreeVO toTreeNode(SysMenuVO menu);

    /**
     * 菜单返回对象列表 → 认证菜单树节点列表
     *
     * @param menus 菜单返回对象列表
     * @return {@link List} 认证菜单树节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    List<SysAuthMenuTreeVO> toTreeNodeList(List<SysMenuVO> menus);
}
