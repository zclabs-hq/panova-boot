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

package cn.zclabs.panova.common.filter;

import cn.zclabs.panova.common.enums.ContractEnum;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.ObjectUtils;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 高级筛选和角色授权筛选共用的表达式协议
 * <p>
 * 表达式只有分组和规则两种节点；它只描述条件，不包含表名、列名或 SQL
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXISTING_PROPERTY, property = "nodeType", visible = true)
@JsonSubTypes({
    @JsonSubTypes.Type(value = FilterExpression.Group.class, name = "GROUP"),
    @JsonSubTypes.Type(value = FilterExpression.Rule.class, name = "RULE")
})
public sealed interface FilterExpression extends Serializable
    permits FilterExpression.Group, FilterExpression.Rule {

    /**
     * 返回传输协议中的节点类型
     *
     * @return {@link NodeType} 分组或规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    NodeType getNodeType();

    /**
     * 筛选表达式节点类型
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    @ContractEnum
    enum NodeType {
        /**
         * 分组节点
         */
        GROUP,

        /**
         * 规则节点
         */
        RULE
    }

    /**
     * 同一筛选分组内的连接方式
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    @ContractEnum(dict = true)
    enum Logic {
        /**
         * 所有子节点都需满足
         */
        AND,

        /**
         * 任一子节点满足即可
         */
        OR
    }

    /**
     * 筛选分组，可嵌套规则或子分组
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    @Getter
    @Setter
    @Schema(name = "FilterExpression.Group")
    final class Group implements FilterExpression {

        /**
         * 序列化版本号
         */
        @Serial
        private static final long serialVersionUID = 7616679190543271933L;

        /**
         * 节点类型固定为分组
         */
        private NodeType nodeType = NodeType.GROUP;

        /**
         * 子节点之间的连接方式
         */
        private Logic logic;

        /**
         * 分组包含的规则或子分组
         */
        private List<@Valid FilterExpression> children = new ArrayList<>();

        /**
         * 是否只包含扁平规则，不含嵌套分组，基础视图只允许根分组下的规则
         *
         * @return {@code boolean} 子节点为空或全部为规则时为 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        public boolean isFlatRules() {
            return ObjectUtils.isEmpty(children) || children.stream().allMatch(Rule.class::isInstance);
        }
    }

    /**
     * 单条筛选规则
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    @Getter
    @Setter
    @Schema(name = "FilterExpression.Rule")
    final class Rule implements FilterExpression {

        /**
         * 序列化版本号
         */
        @Serial
        private static final long serialVersionUID = -5999600535468496151L;

        /**
         * 节点类型固定为规则
         */
        private NodeType nodeType = NodeType.RULE;

        /**
         * 运行时开放清单中的字段标识
         */
        private String fieldKey;

        /**
         * 当前规则使用的操作符
         */
        private FilterOperator operator;

        /**
         * 与操作符匹配的单值、多值或范围值
         */
        private Object value;
    }
}
