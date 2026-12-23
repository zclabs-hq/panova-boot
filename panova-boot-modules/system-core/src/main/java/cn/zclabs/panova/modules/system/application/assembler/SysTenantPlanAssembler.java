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
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.plan.SysTenantPlanVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantPlan;
import cn.zclabs.panova.modules.system.domain.valueobject.TenantQuotas;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantPlanDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import tools.jackson.databind.JsonNode;

import java.util.List;

/**
 * 套餐实体、请求和 JSONB 持久化字段转换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysTenantPlanAssembler extends Assembler<SysTenantPlan, SysTenantPlanVO, SysTenantPlanDO>,
    Assembler.Command<SysTenantPlan, SysTenantPlanCreateDTO, SysTenantPlanUpdateDTO> {

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Override
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "quotas", qualifiedByName = "quotasFromRequest")
    SysTenantPlan toCreateEntity(SysTenantPlanCreateDTO dto);

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Override
    @IgnoreAuditFields
    @Mapping(target = "quotas", qualifiedByName = "quotasFromRequest")
    SysTenantPlan toUpdateEntity(SysTenantPlanUpdateDTO dto);

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysTenantPlanDO toDO(SysTenantPlan entity);

    /**
     * 实体转成详情
     *
     * @param entity 套餐
     * @return {@link SysTenantPlanVO} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Mapping(target = "quotas", qualifiedByName = "quotasToNode")
    SysTenantPlanVO toVO(SysTenantPlan entity);

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Override
    @Mapping(target = "quotas", qualifiedByName = "storedQuotasToNode")
    SysTenantPlanVO toVO(SysTenantPlanDO dataObject);

    /**
     * 库中配额 → 配额配置，无效项记录日志后跳过
     *
     * @param json 库中的 JSON 文本
     * @return {@link TenantQuotas} 配额配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    default TenantQuotas readQuotas(String json) {
        return TenantQuotasJson.parseStored(json);
    }

    /**
     * 配额配置 → 库中 JSON
     *
     * @param quotas 配额配置
     * @return {@link String} JSON 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    default String writeQuotas(TenantQuotas quotas) {
        return TenantQuotasJson.toJson(quotas);
    }

    /**
     * 配额配置 → 前端 JSON，额度保持数字
     *
     * @param quotas 配额配置
     * @return {@link JsonNode} 编码到额度的对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Named("quotasToNode")
    default JsonNode quotasToNode(TenantQuotas quotas) {
        return TenantQuotasJson.toNode(quotas);
    }

    /**
     * 库中配额 → 前端 JSON，先按库中数据的规则容错读取
     *
     * @param json 库中的 JSON 文本
     * @return {@link JsonNode} 编码到额度的对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Named("storedQuotasToNode")
    default JsonNode storedQuotasToNode(String json) {
        return TenantQuotasJson.toNode(TenantQuotasJson.parseStored(json));
    }

    /**
     * 请求中的配额 → 配额配置，格式不正确时拒绝
     *
     * @param node 请求中的配额对象
     * @return {@link TenantQuotas} 配额配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Named("quotasFromRequest")
    default TenantQuotas quotasFromRequest(JsonNode node) {
        return TenantQuotasJson.parseRequest(node);
    }

    /**
     * 读取菜单 ID 数组，空值或解析失败返回空数组
     *
     * @param json 数据库文本
     * @return {@link List} 菜单 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    default List<Long> readMenus(String json) {
        return JsonUtils.fromJsonList(json, Long.class);
    }

    /**
     * 菜单转持久化文本
     *
     * @param ids 菜单 ID
     * @return {@link String} JSON 数组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    default String writeMenus(List<Long> ids) {
        return JsonUtils.toJson(ids);
    }
}
