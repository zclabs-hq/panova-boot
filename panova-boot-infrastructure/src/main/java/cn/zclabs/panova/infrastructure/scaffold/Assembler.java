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

package cn.zclabs.panova.infrastructure.scaffold;

import java.util.List;

/**
 * 定义 DO、领域实体和 VO 之间的转换契约，写入请求转换由 Command 子接口提供
 * <p>
 * 子接口绑定具体类型并声明 MapStruct 配置后生成实现，字段忽略策略由具体映射方法声明
 * 转换本身不负责持久化、权限判断或业务校验
 *
 * @param <ENTITY> 领域实体类型
 * @param <VO>     视图对象类型
 * @param <DO>     持久化数据对象类型（基础设施层）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
public interface Assembler<ENTITY, VO, DO> {

    /**
     * 数据对象 → 视图对象（CQRS 读路径）
     *
     * @param dataObject 数据对象
     * @return {@code VO} 视图对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    VO toVO(DO dataObject);

    // ==================== 单条转换 ====================

    /**
     * 数据对象 → 领域实体（写前读场景）
     *
     * @param dataObject 数据对象
     * @return {@code ENTITY} 领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    ENTITY toEntity(DO dataObject);

    /**
     * 将领域实体转为持久化对象，审计、版本、租户和删除字段是否参与映射由具体子接口决定
     *
     * @param entity 领域实体
     * @return {@code DO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    DO toDO(ENTITY entity);

    /**
     * 数据对象列表 → 视图对象列表
     *
     * @param dataObjects 数据对象列表
     * @return {@link List} 视图对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    List<VO> toVOList(List<DO> dataObjects);

    // ==================== 列表转换 ====================

    /**
     * 数据对象列表 → 领域实体列表
     *
     * @param dataObjects 数据对象列表
     * @return {@link List} 领域实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    List<ENTITY> toEntityList(List<DO> dataObjects);

    /**
     * 领域实体列表 → 数据对象列表
     *
     * @param entities 领域实体列表
     * @return {@link List} 数据对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    List<DO> toDOList(List<ENTITY> entities);

    /**
     * 写命令转换能力：将 Create/Update DTO 转换为领域实体
     *
     * @param <ENTITY> 领域实体类型
     * @param <CREATE> 创建 DTO 类型
     * @param <UPDATE> 更新 DTO 类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    interface Command<ENTITY, CREATE, UPDATE> {

        /**
         * 创建 DTO → 领域实体
         *
         * @param createDTO 创建请求对象
         * @return {@code ENTITY} 领域实体
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-11
         */
        ENTITY toCreateEntity(CREATE createDTO);

        /**
         * 更新 DTO → 领域实体
         *
         * @param updateDTO 更新请求对象
         * @return {@code ENTITY} 领域实体
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-11
         */
        ENTITY toUpdateEntity(UPDATE updateDTO);
    }
}
