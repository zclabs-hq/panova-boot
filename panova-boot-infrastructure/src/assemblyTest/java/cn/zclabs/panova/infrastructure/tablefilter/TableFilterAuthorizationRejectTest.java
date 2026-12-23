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

package cn.zclabs.panova.infrastructure.tablefilter;

import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlCondition;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlParameterMarker;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;

/**
 * 数据资源授权筛选遇到空值或无效条件时不放行任何数据，归属字段只接受该字段登记的范围类型
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
@ExtendWith(MockitoExtension.class)
class TableFilterAuthorizationRejectTest {

    /**
     * 授权字段只由资源元数据声明，与页面 tableKey 无关
     */
    private static final DataResourceMetadata RESOURCE = DataResourceMetadata.builder()
        .code("demo.order")
        .labelKey("订单")
        .tableName("biz_demo")
        .entityType(DemoOrderDO.class)
        .filterFields(List.of("billType", "amount"))
        .build();

    /**
     * 登记了归属人、组织和部门列的资源，归属字段随之开放
     */
    private static final DataResourceMetadata OWNED = DataResourceMetadata.builder()
        .code("demo.owned")
        .labelKey("订单")
        .tableName("biz_demo")
        .entityType(DemoOrderDO.class)
        .ownerColumn("created_by")
        .orgColumn("org_id")
        .deptColumn("dept_id")
        .filterFields(List.of("billType"))
        .build();

    /**
     * 只登记了归属人列的资源，相当于在 unsupportedColumns 中声明不支持组织和部门
     */
    private static final DataResourceMetadata OWNER_ONLY = DataResourceMetadata.builder()
        .code("demo.owner-only")
        .labelKey("订单")
        .tableName("biz_demo")
        .entityType(DemoOrderDO.class)
        .ownerColumn("created_by")
        .filterFields(List.of("billType"))
        .build();

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new Configuration(), ""), DemoOrderDO.class);
    }

    @Mock
    private ObjectProvider<TableFilterLimitProvider> limitProvider;

    /**
     * 被测授权筛选编译器，验证授权字段与操作符
     */
    private ResourceFilterCompiler compiler;

    @BeforeEach
    void setUp() {
        // 只列字段的用例不读取上限，其余用例编译时都会读取
        lenient().when(limitProvider.getIfAvailable()).thenReturn(null);
        compiler = new ResourceFilterCompiler(limitProvider);
    }

    @Test
    void emptyStringReturnsNoRows() {
        FilterExpression.Group filter = group(rule("billType", FilterOperator.EQ, ""));
        assertEquals("1 = 0", unwrap(compiler.compileResourceCondition(RESOURCE, "so", filter, null).sql()));
    }

    @Test
    void emptyArrayReturnsNoRows() {
        FilterExpression.Group filter = group(rule("billType", FilterOperator.IN, List.of()));
        assertEquals("1 = 0", unwrap(compiler.compileResourceCondition(RESOURCE, "so", filter, null).sql()));
    }

    @Test
    void emptyRangeReturnsNoRows() {
        FilterExpression.Group filter = group(rule("amount", FilterOperator.BETWEEN,
            Map.of("start", "", "end", "")));
        assertEquals("1 = 0", unwrap(compiler.compileResourceCondition(RESOURCE, "so", filter, null).sql()));
    }

    @Test
    void nestedGroupAllVacantReturnsNoRows() {
        FilterExpression.Group nested = new FilterExpression.Group();
        nested.setLogic(FilterExpression.Logic.AND);
        nested.getChildren().add(rule("billType", FilterOperator.EQ, "  "));
        FilterExpression.Group filter = group(nested);
        assertEquals("1 = 0", unwrap(compiler.compileResourceCondition(RESOURCE, "so", filter, null).sql()));
    }

    @Test
    void vacantNestedGroupCannotMakeOrConditionAlwaysTrue() {
        FilterExpression.Group vacant = new FilterExpression.Group();
        vacant.setLogic(FilterExpression.Logic.AND);
        vacant.getChildren().add(rule("billType", FilterOperator.EQ, ""));
        FilterExpression.Group filter = new FilterExpression.Group();
        filter.setLogic(FilterExpression.Logic.OR);
        filter.getChildren().add(vacant);
        filter.getChildren().add(rule("billType", FilterOperator.EQ, "STANDARD"));

        SqlCondition condition = compiler.compileResourceCondition(RESOURCE, "so", filter, null);

        assertFalse(condition.sql().contains(SqlCondition.ALL_ROWS_SQL));
        assertTrue(condition.sql().contains("so.bill_type"));
        assertEquals(List.of("STANDARD"), condition.params());
    }

    @Test
    void vacantPlusValidKeepsOnlyValidCondition() {
        FilterExpression.Group filter = group(
            rule("billType", FilterOperator.EQ, ""),
            rule("billType", FilterOperator.EQ, "STANDARD"));
        SqlCondition condition = compiler.compileResourceCondition(RESOURCE, "so", filter, null);
        assertTrue(condition.sql().contains("so.bill_type"));
        assertEquals(List.of("STANDARD"), condition.params());
        assertNotNoRows(condition);
    }

    @Test
    void isNullProducesCondition() {
        FilterExpression.Group filter = group(rule("amount", FilterOperator.IS_NULL, null));
        SqlCondition condition = compiler.compileResourceCondition(RESOURCE, "so", filter, null);
        assertTrue(condition.sql().toUpperCase().contains("IS NULL"));
        assertTrue(condition.params().isEmpty());
        assertNotNoRows(condition);
    }

    @Test
    void isNotNullProducesCondition() {
        FilterExpression.Group filter = group(rule("amount", FilterOperator.IS_NOT_NULL, null));
        SqlCondition condition = compiler.compileResourceCondition(RESOURCE, "so", filter, null);
        assertTrue(condition.sql().toUpperCase().contains("IS NOT NULL"));
        assertTrue(condition.params().isEmpty());
        assertNotNoRows(condition);
    }

    @Test
    void resourceFieldsListBusinessFieldsBeforeOwnershipFields() {
        List<FilterFieldDefinition> fields = compiler.resourceFields(OWNED);
        assertEquals(List.of("billType", "OWNER", "ORG", "DEPT"),
            fields.stream().map(FilterFieldDefinition::fieldKey).toList());
        assertEquals(FilterOptionType.NONE, fields.get(0).optionType());
        assertEquals(FilterOptionType.FIXED, fields.get(2).optionType());
        assertEquals(List.of("ORG", "ORG_AND_CHILD", "CHILD_ORG"), fields.get(2).options());
    }

    @Test
    void resourceFieldsSkipOwnershipDimensionsWithoutColumn() {
        List<FilterFieldDefinition> fields = compiler.resourceFields(OWNER_ONLY);
        assertEquals(List.of("billType", "OWNER"), fields.stream().map(FilterFieldDefinition::fieldKey).toList());
    }

    @Test
    void ownershipFieldUsesConditionOfSelectedScopeType() {
        FilterExpression.Group filter = group(rule("ORG", FilterOperator.EQ, "ORG_AND_CHILD"));
        List<DataScopeType> requested = new ArrayList<>();
        SqlCondition condition = compiler.compileResourceCondition(OWNED, "so", filter, type -> {
            requested.add(type);
            return new SqlCondition("so.org_id = ANY(" + SqlParameterMarker.at(0) + ")", List.of(100L));
        });
        assertEquals(List.of(DataScopeType.ORG_AND_CHILD), requested);
        assertEquals("so.org_id = ANY(" + SqlParameterMarker.at(0) + ")", unwrap(unwrap(condition.sql())));
        assertEquals(List.of(100L), condition.params());
    }

    @Test
    void ownershipFieldNotEqualNegatesScopeConditionAfterEarlierParams() {
        FilterExpression.Group filter = group(rule("billType", FilterOperator.EQ, "A"),
            rule("OWNER", FilterOperator.NE, "SELF"));
        SqlCondition condition = compiler.compileResourceCondition(OWNED, "so", filter,
            _ -> new SqlCondition("so.created_by = ANY(" + SqlParameterMarker.at(0) + ")", List.of(7L)));
        assertTrue(condition.sql().contains("NOT (so.created_by = ANY(" + SqlParameterMarker.at(1) + "))"));
        assertEquals(List.of("A", 7L), condition.params());
    }

    @Test
    void ownershipFieldWithoutScopeIsNoRowsEvenForNotEqual() {
        FilterExpression.Group filter = group(rule("DEPT", FilterOperator.NE, "DEPT"));
        SqlCondition condition = compiler.compileResourceCondition(OWNED, "so", filter, _ -> SqlCondition.noRows());
        assertTrue(condition.isNoRows());
    }

    @Test
    void ownershipFieldRejectsLiteralIdAndScopeTypesOfOtherFields() {
        for (String value : List.of("100", "SELF", "CUSTOM_ORG")) {
            FilterExpression.Group filter = group(rule("ORG", FilterOperator.EQ, value));
            assertThrows(BizException.class,
                () -> compiler.compileResourceCondition(OWNED, "so", filter, _ -> SqlCondition.allRows()));
        }
    }

    @Test
    void ownershipFieldNotOpenWhenResourceHasNoColumn() {
        FilterExpression.Group filter = group(rule("OWNER", FilterOperator.EQ, "SELF"));
        assertThrows(BizException.class,
            () -> compiler.compileResourceCondition(RESOURCE, "so", filter, _ -> SqlCondition.allRows()));
    }

    @Test
    void validationDoesNotDependOnOperatorsOwnAssignments() {
        FilterExpression.Group filter = group(rule("DEPT", FilterOperator.EQ, "DEPT_AND_CHILD"));
        assertNotNoRows(compiler.validateResourceCondition(OWNED, filter));
    }

    private static void assertNotNoRows(SqlCondition condition) {
        assertFalse(condition.isNoRows());
    }

    private static FilterExpression.Group group(FilterExpression... children) {
        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.AND);
        for (FilterExpression child : children) {
            group.getChildren().add(child);
        }
        return group;
    }

    private static FilterExpression.Rule rule(String fieldKey, FilterOperator operator, Object value) {
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey(fieldKey);
        rule.setOperator(operator);
        rule.setValue(value);
        return rule;
    }

    private static String unwrap(String sql) {
        String trimmed = sql.trim();
        if (trimmed.startsWith("(") && trimmed.endsWith(")")) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    @TableName("biz_demo")
    private static class DemoOrderDO {

        /** 主键 */
        @TableId
        private Long id;

        /** 单据类型 */
        @TableField("bill_type")
        private String billType;

        /** 金额 */
        @SuppressWarnings("unused")
        private Integer amount;
    }
}
