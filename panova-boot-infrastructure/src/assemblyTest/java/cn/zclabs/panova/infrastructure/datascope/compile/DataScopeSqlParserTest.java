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

package cn.zclabs.panova.infrastructure.datascope.compile;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 外层主表解析：命中登记表、确认辅助表、无法确认时拒绝
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
class DataScopeSqlParserTest {

    @Test
    void parseMatchedSelectUsesRealAlias() {
        DataScopeSqlParser.Result result = DataScopeSqlParser.parse(
            "SELECT id FROM biz_sales_order so WHERE so.status = ?", "biz_sales_order");
        assertEquals(DataScopeSqlParser.Outcome.MATCHED, result.outcome());
        assertEquals("biz_sales_order", result.tableName());
        assertEquals("so", result.alias());
    }

    @Test
    void parseOtherTableSkipsOrgTree() {
        DataScopeSqlParser.Result result = DataScopeSqlParser.parse(
            "SELECT id FROM sys_org o WHERE o.parent_id = ?", "biz_sales_order");
        assertEquals(DataScopeSqlParser.Outcome.OTHER_TABLE, result.outcome());
        assertEquals("sys_org", result.tableName());
        assertNull(result.alias());
    }

    @Test
    void parseExistsWithoutFromIsOtherTable() {
        DataScopeSqlParser.Result result = DataScopeSqlParser.parse(
            "SELECT EXISTS (SELECT 1 FROM sys_user_role ur WHERE ur.user_id = ?)", "sls_order");
        assertEquals(DataScopeSqlParser.Outcome.OTHER_TABLE, result.outcome());
    }

    @Test
    void parseWithRecursiveOuterTableIsMenu() {
        DataScopeSqlParser.Result result = DataScopeSqlParser.parse("""
            WITH RECURSIVE cte_live AS (
                SELECT id, parent_id FROM sys_menu WHERE parent_id = 0
                UNION
                SELECT c.id, c.parent_id FROM sys_menu c INNER JOIN cte_live p ON c.parent_id = p.id
            )
            SELECT m.id FROM sys_menu m WHERE m.id IN (SELECT id FROM cte_live)
            """, "sls_order");
        assertEquals(DataScopeSqlParser.Outcome.OTHER_TABLE, result.outcome());
        assertEquals("sys_menu", result.tableName());
    }

    @Test
    void cteAliasMatchingExpectedTableIsRejected() {
        DataScopeSqlParser.Result result = DataScopeSqlParser.parse("""
            WITH biz_sales_order AS (
                SELECT id FROM sys_org
            )
            SELECT id FROM biz_sales_order
            """, "biz_sales_order");
        assertEquals(DataScopeSqlParser.Outcome.REJECT, result.outcome());
    }

    @Test
    void parseUnionIsRejected() {
        DataScopeSqlParser.Result result = DataScopeSqlParser.parse(
            "SELECT id FROM biz_sales_order UNION SELECT id FROM biz_sales_order", "biz_sales_order");
        assertEquals(DataScopeSqlParser.Outcome.REJECT, result.outcome());
    }

    @Test
    void parseUpdateAndDeleteKeepTable() {
        DataScopeSqlParser.Result update = DataScopeSqlParser.parse(
            "UPDATE biz_sales_order SET remark = ? WHERE id = ?", "biz_sales_order");
        assertEquals(DataScopeSqlParser.Outcome.MATCHED, update.outcome());
        DataScopeSqlParser.Result delete = DataScopeSqlParser.parse(
            "DELETE FROM biz_sales_order WHERE id = ?", "biz_sales_order");
        assertEquals(DataScopeSqlParser.Outcome.MATCHED, delete.outcome());
    }

    @Test
    void parseUpdateFromIsRejected() {
        DataScopeSqlParser.Result result = DataScopeSqlParser.parse(
            "UPDATE biz_sales_order SET remark = ? FROM sys_org WHERE biz_sales_order.org_id = sys_org.id",
            "biz_sales_order");
        assertEquals(DataScopeSqlParser.Outcome.REJECT, result.outcome());
    }
}
