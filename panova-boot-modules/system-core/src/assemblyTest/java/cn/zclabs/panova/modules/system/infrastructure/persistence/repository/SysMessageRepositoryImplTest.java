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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * 消息仓储整行写回：按 ID 和版本号更新，重新准备成功后清空错误摘要
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@ExtendWith(MockitoExtension.class)
class SysMessageRepositoryImplTest {

    @Mock
    private SysMessageMapper mapper;
    @Mock
    private SysMessageAssembler assembler;
    @InjectMocks
    private SysMessageRepositoryImpl repository;

    /**
     * 初始化消息表元数据
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @BeforeAll
    static void initializeTableMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.getTypeHandlerRegistry().register(JsonbStringTypeHandler.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), SysMessageDO.class);
    }

    @Test
    void updateWritesWholeRowById() {
        SysMessage message = SysMessage.builder().build();
        SysMessageDO dataObject = new SysMessageDO();
        when(assembler.toDO(message)).thenReturn(dataObject);
        when(mapper.updateById(dataObject)).thenReturn(0);

        assertFalse(repository.update(message));
    }

    @Test
    void clearedLastErrorIsWrittenAsNull() {
        TableFieldInfo lastError = TableInfoHelper.getTableInfo(SysMessageDO.class).getFieldList().stream()
            .filter(field -> "lastError".equals(field.getProperty()))
            .findFirst()
            .orElseThrow();

        assertFalse(lastError.getSqlSet(false, "et.").contains("<if"));
        assertTrue(lastError.getSqlSet(false, "et.").contains("last_error"));
    }
}
