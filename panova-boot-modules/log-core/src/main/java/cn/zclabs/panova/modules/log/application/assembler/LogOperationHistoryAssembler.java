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

package cn.zclabs.panova.modules.log.application.assembler;

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationFieldChangeVO;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationHistoryVO;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationRelatedChangeVO;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationRequestVO;
import cn.zclabs.panova.modules.log.domain.entity.LogApi;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChangeTableCount;
import cn.zclabs.panova.modules.log.domain.entity.LogOperationTimelineEntry;
import cn.zclabs.panova.modules.log.domain.model.LogFieldChange;
import org.apache.commons.lang3.ObjectUtils;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;
import java.util.Map;

/**
 * 单据操作记录接口的对象转换：时间线项、字段变更、关联变更数量和请求摘要
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Mapper(config = MapStructConfiguration.class)
public interface LogOperationHistoryAssembler {

    /**
     * 转单据操作记录项
     *
     * @param entry          时间线项
     * @param changes        本单据被修改的字段
     * @param relatedChanges 同一请求中其他数据的变更数量
     * @return {@link LogOperationHistoryVO} 操作记录项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "extra", source = "entry.extra", qualifiedByName = "extraMap")
    @Mapping(target = "changes", source = "changes")
    LogOperationHistoryVO toItem(LogOperationTimelineEntry entry, List<LogFieldChange> changes,
                                 List<LogOperationRelatedChangeVO> relatedChanges);

    /**
     * 转字段变更，列名转成驼峰属性名
     *
     * @param change 合并后的字段变更
     * @return {@link LogOperationFieldChangeVO} 字段变更
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "field", source = "field", qualifiedByName = "camel")
    LogOperationFieldChangeVO toFieldChange(LogFieldChange change);

    /**
     * 转同一请求中其他数据的变更数量
     *
     * @param count 按表统计的变更行数
     * @return {@link LogOperationRelatedChangeVO} 关联变更数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    LogOperationRelatedChangeVO toRelatedChange(LogDataChangeTableCount count);

    /**
     * 按接口日志生成请求摘要
     *
     * @param api 操作关联的入站接口日志
     * @return {@link LogOperationRequestVO} 请求摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "expired", constant = "false")
    LogOperationRequestVO toRequest(LogApi api);

    /**
     * 解析附加信息，没有内容时为空 Map
     *
     * @param json 附加信息 JSON
     * @return {@link Map} 附加信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Named("extraMap")
    @SuppressWarnings("unchecked")
    static Map<String, Object> extraMap(String json) {
        Map<String, Object> extra = JsonUtils.fromJson(json, Map.class);
        return ObjectUtils.isEmpty(extra) ? Map.of() : extra;
    }

    /**
     * 列名转成驼峰属性名
     *
     * @param column 列名
     * @return {@link String} 驼峰属性名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Named("camel")
    default String camel(String column) {
        return SqlIdentifiers.toCamel(column);
    }
}
