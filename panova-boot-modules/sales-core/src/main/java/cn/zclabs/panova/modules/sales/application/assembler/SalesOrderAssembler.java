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

package cn.zclabs.panova.modules.sales.application.assembler;

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.*;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderCreateDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderImportRowDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderUpdateDTO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.Map;

/**
 * 销售订单对象转换器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
@Mapper(config = MapStructConfiguration.class)
public interface SalesOrderAssembler extends Assembler<SalesOrder, SalesOrderVO, SalesOrderDO>,
    Assembler.Command<SalesOrder, SalesOrderCreateDTO, SalesOrderUpdateDTO> {

    /**
     * 将工作簿的一行转为创建请求，组织和部门在插入时填充
     *
     * @param row 工作表的一行
     * @return {@link SalesOrderCreateDTO} 创建请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Mapping(target = "orgId", ignore = true)
    @Mapping(target = "deptId", ignore = true)
    @Mapping(target = "extFields", ignore = true)
    SalesOrderCreateDTO toCreateDTO(SalesOrderImportRowDTO row);

    /**
     * 创建请求转订单实体，单据号由应用服务取号后写入
     *
     * @param dto 创建请求
     * @return {@link SalesOrder} 不带单据号的订单实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "billNo", ignore = true)
    @Mapping(target = "approvalSubmitted", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Override
    SalesOrder toCreateEntity(SalesOrderCreateDTO dto);

    /**
     * 更新请求转订单实体，单据号创建后不可改
     *
     * @param dto 更新请求
     * @return {@link SalesOrder} 不带单据号的订单实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @IgnoreAuditFields
    @Mapping(target = "billNo", ignore = true)
    @Mapping(target = "approvalSubmitted", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Override
    SalesOrder toUpdateEntity(SalesOrderUpdateDTO dto);

    /**
     * 销售订单示例只返回所属组织和部门 ID，不额外查询展示名称
     *
     * @param dataObject 数据对象
     * @return {@link SalesOrderVO} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @Mapping(target = "orgName", ignore = true)
    @Mapping(target = "deptName", ignore = true)
    @Mapping(target = "extFields", qualifiedByName = "jsonToExtFields")
    @Override
    SalesOrderVO toVO(SalesOrderDO dataObject);

    /**
     * 订单实体转响应对象，提交审批的准备结果用它与试算共享同一次读取；组织和部门名称由应用服务填写
     *
     * @param entity 订单实体
     * @return {@link SalesOrderVO} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    @Mapping(target = "orgName", ignore = true)
    @Mapping(target = "deptName", ignore = true)
    SalesOrderVO toVO(SalesOrder entity);

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Mapping(target = "extFields", qualifiedByName = "jsonToExtFields")
    @Override
    SalesOrder toEntity(SalesOrderDO dataObject);

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    @Mapping(target = "extFields", qualifiedByName = "extFieldsToJson")
    @Override
    SalesOrderDO toDO(SalesOrder entity);

    /**
     * 将扩展字段映射序列化为 JSON 对象文本；为 {@code null} 表示本次不修改，返回 {@code null} 让按实体更新跳过该列
     *
     * @param extFields 扩展字段映射，可为空
     * @return {@link String} JSON 对象字符串，未提交时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Named("extFieldsToJson")
    default String extFieldsToJson(Map<String, Object> extFields) {
        if (extFields == null) {
            return null;
        }
        if (extFields.isEmpty()) {
            return "{}";
        }
        return JsonUtils.toJson(extFields, "{}");
    }

    /**
     * 将 JSONB 文本反序列化为扩展字段映射
     *
     * @param extFieldsJson JSON 字符串，可为空
     * @return {@link Map} 扩展字段键值映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Named("jsonToExtFields")
    default Map<String, Object> jsonToExtFields(String extFieldsJson) {
        return JsonUtils.readMapWithExactDecimalsOrEmpty(extFieldsJson);
    }
}
