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

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.*;
import cn.zclabs.panova.modules.system.application.dto.menu.SysMenuCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.menu.SysMenuUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMenu;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMenuDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * 菜单对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysMenuAssembler
    extends Assembler<SysMenu, SysMenuVO, SysMenuDO>, Assembler.Command<SysMenu, SysMenuCreateDTO, SysMenuUpdateDTO> {

    /**
     * Create请求对象 → 领域实体
     *
     * @param dto 创建请求对象
     * @return {@link SysMenu} 菜单领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Override
    SysMenu toCreateEntity(SysMenuCreateDTO dto);

    /**
     * Update请求对象 → 领域实体
     *
     * @param dto 更新请求对象
     * @return {@link SysMenu} 菜单领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @IgnoreAuditFields
    @Override
    SysMenu toUpdateEntity(SysMenuUpdateDTO dto);

    /**
     * 领域实体 → 返回对象
     *
     * @param entity 领域实体
     * @return {@link SysMenuVO} {@link SysMenu} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    SysMenuVO toVO(SysMenu entity);

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysMenuDO} {@link SysMenu} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    @Mapping(target = "menuDomains", source = "domains")
    SysMenuDO toDO(SysMenu entity);

    /**
     * 数据对象 → 返回对象（覆盖基类版本，桥接 menu_domains JSON 字符串与域集合）
     *
     * @param dataObject 数据对象
     * @return {@link SysMenuVO} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @Mapping(target = "domains", source = "menuDomains")
    SysMenuVO toVO(SysMenuDO dataObject);

    /**
     * 数据对象 → 领域实体（覆盖基类版本，桥接 menu_domains JSON 字符串与域集合）
     *
     * @param dataObject 数据对象
     * @return {@link SysMenu} 领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @Mapping(target = "domains", source = "menuDomains")
    SysMenu toEntity(SysMenuDO dataObject);

    /**
     * menu_domains JSON 字符串 → 域集合；空串 / 非法值按空集合处理
     *
     * @param menuDomains JSON 数组字符串，如 {@code [1,2]}
     * @return {@link List} 域编码列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    default List<Integer> menuDomainsToList(String menuDomains) {
        return JsonUtils.fromJsonList(menuDomains, Integer.class);
    }

    /**
     * 将菜单可用范围转成 menu_domains JSON 字符串
     * {@code null} 表示更新时未提交该字段，返回 {@code null} 以便 NOT_NULL 更新策略保持原值；
     * 空集合是显式设置，保存为 {@code []}，表示任何地方都不展示
     *
     * @param domains 域编码列表
     * @return {@link String} JSON 数组字符串；入参为 {@code null} 时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    default String listToMenuDomains(List<Integer> domains) {
        if (domains == null) {
            return null;
        }
        return domains.isEmpty() ? "[]" : JsonUtils.toJson(domains);
    }
}
