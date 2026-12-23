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

import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationVO;
import cn.zclabs.panova.modules.log.domain.entity.LogOperation;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.assembler.PostgresLogOperationAssembler;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogOperationDO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 操作日志存储到详情的转换保留业务摘要，列表只返回操作类型
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogOperationAssemblerTest {

    /** 存储记录转领域对象 */
    private final LogStorageRecordAssembler records = Mappers.getMapper(LogStorageRecordAssembler.class);

    /** 领域对象转接口响应 */
    private final LogOperationAssembler operations = Mappers.getMapper(LogOperationAssembler.class);

    /** 验证接口输出字段 */
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void detailKeepsExtraThroughStorageAndDomainMappings() {
        LogOperationDO stored = new LogOperationDO();
        stored.setId(UuidUtils.generateV7());
        stored.setOperationType("FILE_UPLOAD");
        stored.setBizId("87");
        stored.setContent("上传附件 1 个");
        stored.setContext("{\"effective_user_id\":7}");
        stored.setExtra("""
            {"files":[{"id":"9","name":"合同.pdf"}]}
            """);

        LogOperation operation = records.toOperation(PostgresLogOperationAssembler.INSTANCE.toOperationRecord(stored));
        LogOperationDetailVO detail = operations.toDetailVO(operation);

        assertThat(operation.extra()).isEqualTo(stored.getExtra());
        assertThat(detail.getOperationType()).isEqualTo("FILE_UPLOAD");
        assertThat(detail.getContext()).isEqualTo(stored.getContext());
        assertThat(detail.getExtra()).isEqualTo(Map.of("files", List.of(Map.of("id", "9", "name", "合同.pdf"))));
        assertThat(json.readTree(json.writeValueAsString(detail)).get("extra").isObject()).isTrue();

        LogOperationVO listItem = operations.toVO(operation);
        var listJson = json.readTree(json.writeValueAsString(listItem));
        assertThat(listJson.get("operationType").asString()).isEqualTo("FILE_UPLOAD");
        assertThat(listJson.has("extra")).isFalse();
        assertThat(listJson.has("context")).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"{}", "[]", "not-json"})
    void absentOrInvalidExtraBecomesEmptyObject(String extra) {
        LogOperationDO stored = new LogOperationDO();
        stored.setOperationType("UPDATE");
        stored.setExtra(extra);

        LogOperationDetailVO detail = operations.toDetailVO(
            records.toOperation(PostgresLogOperationAssembler.INSTANCE.toOperationRecord(stored)));

        assertThat(detail.getExtra()).isEmpty();
    }
}
