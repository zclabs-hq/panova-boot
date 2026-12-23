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

package cn.zclabs.panova.modules.system.application.dto.imports;

import cn.zclabs.panova.common.util.CollectionUtils;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import org.apache.commons.lang3.ObjectUtils;

import java.util.List;
import java.util.Map;

/**
 * 随导入任务保存的模板 ID、源文件 ID 和业务参数
 *
 * @param templateId     使用的导入模板 ID
 * @param businessModule 模板所属业务模块
 * @param businessType   模板所属业务类型
 * @param purpose        模板关联的导入用途编码
 * @param businessId     按单据导入时指定的单据 ID
 * @param businessNo     按单据导入时由后端业务接口查出的单号
 * @param sourceIds      随任务保存的原始文件 ID 列表
 * @param remark         导入备注
 * @param extra          业务扩展参数
 * @param locale         提交任务时的语言标签
 * @param timeZone       提交任务时的时区标识
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@Builder(toBuilder = true)
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImportTaskPayloadDTO(
    Long templateId,
    String businessModule,
    String businessType,
    String purpose,
    Long businessId,
    String businessNo,
    List<Long> sourceIds,
    String remark,
    Map<String, Object> extra,
    String locale,
    String timeZone
) {

    /**
     * 过滤空的源文件 ID，复制文件列表和扩展参数，避免调用方随后修改
     *
     * @param templateId     使用的导入模板 ID
     * @param businessModule 模板所属业务模块
     * @param businessType   模板所属业务类型
     * @param purpose        模板关联的导入用途编码
     * @param businessId     按单据导入时指定的单据 ID
     * @param businessNo     按单据导入时由后端业务接口查出的单号
     * @param sourceIds      随任务保存的原始文件 ID 列表
     * @param remark         导入备注
     * @param extra          业务扩展参数
     * @param locale         提交任务时的语言标签
     * @param timeZone       提交任务时的时区标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public ImportTaskPayloadDTO {
        sourceIds = CollectionUtils.copyNonNullList(sourceIds);
        extra = CollectionUtils.copyOrderedMap(extra);
    }

    /**
     * 读取历史任务时兼容旧的单文件字段 {@code sourceId}，忽略已移除的字段
     *
     * @param templateId     使用的导入模板 ID
     * @param businessModule 模板所属业务模块
     * @param businessType   模板所属业务类型
     * @param purpose        模板关联的导入用途编码
     * @param businessId     按单据导入时指定的单据 ID
     * @param businessNo     按单据导入时由后端业务接口查出的单号
     * @param sourceIds      多文件任务的源文件 ID 列表
     * @param legacySourceId 旧版单文件任务的源文件 ID
     * @param remark         导入备注
     * @param extra          业务扩展参数
     * @param locale         提交任务时的语言标签
     * @param timeZone       提交任务时的时区标识
     * @return {@link ImportTaskPayloadDTO} 标准化任务负载
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @JsonCreator
    public static ImportTaskPayloadDTO fromJson(
        @JsonProperty("templateId") Long templateId,
        @JsonProperty("businessModule") String businessModule,
        @JsonProperty("businessType") String businessType,
        @JsonProperty("purpose") String purpose,
        @JsonProperty("businessId") Long businessId,
        @JsonProperty("businessNo") String businessNo,
        @JsonProperty("sourceIds") List<Long> sourceIds,
        @JsonProperty("sourceId") Long legacySourceId,
        @JsonProperty("remark") String remark,
        @JsonProperty("extra") Map<String, Object> extra,
        @JsonProperty("locale") String locale,
        @JsonProperty("timeZone") String timeZone
    ) {
        List<Long> mergedSources = ObjectUtils.isNotEmpty(sourceIds)
            ? sourceIds
            : (legacySourceId != null ? List.of(legacySourceId) : List.of());
        return ImportTaskPayloadDTO.builder()
            .templateId(templateId)
            .businessModule(businessModule)
            .businessType(businessType)
            .purpose(purpose)
            .businessId(businessId)
            .businessNo(businessNo)
            .sourceIds(mergedSources)
            .remark(remark)
            .extra(extra)
            .locale(locale)
            .timeZone(timeZone)
            .build();
    }

    /**
     * 返回第一个源文件的 ID，供任务详情默认显示该文件
     *
     * @return {@link Long} 首个文件 ID，无有效文件时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public Long firstSourceId() {
        return ObjectUtils.isEmpty(sourceIds) ? null : sourceIds.getFirst();
    }
}
