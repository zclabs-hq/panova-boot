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

package cn.zclabs.panova.modules.system.api.message.receiver.dto;

import cn.zclabs.panova.common.enums.ReceiverRange;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.util.CollectionUtils;
import lombok.Builder;
import org.apache.commons.lang3.BooleanUtils;

import java.util.List;
import java.util.Objects;

/**
 * 按内部用户计算的一条接收人规则，消息中心和工作流的审批人规则共用；外部地址和扩展接收人不在此列，由消息中心处理
 *
 * @param mode         包含或排除
 * @param type         规则类型
 * @param ids          用户、角色、岗位、部门或组织 ID；指定用户时按这里的顺序返回
 * @param base         人员基准编码，用于业务相关人、部门负责人和直属上级
 * @param range        范围限定，只用于角色和岗位
 * @param rangeBase    范围参照：{@link ReceiverRange#BASE_DOCUMENT} 表示单据，其他值为人员基准编码
 * @param includeChild 部门、组织是否包含下级
 * @param level        向上级数，只用于部门负责人和直属上级，为空时取 1
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Builder
public record ReceiverRuleCriteriaDTO(ReceiverRuleMode mode, ReceiverRuleType type, List<Long> ids, String base,
                                      ReceiverRange range, String rangeBase, Boolean includeChild, Integer level) {

    /**
     * 未指定时的向上级数，即直接负责人或直属上级
     */
    private static final int DEFAULT_LEVEL = 1;

    /**
     * ID 列表复制为不可变列表，向上级数为空时取默认值
     *
     * @param mode         包含或排除
     * @param type         规则类型
     * @param ids          ID 列表
     * @param base         人员基准编码
     * @param range        范围限定
     * @param rangeBase    范围参照
     * @param includeChild 是否包含下级
     * @param level        向上级数
     */
    public ReceiverRuleCriteriaDTO {
        ids = CollectionUtils.copyNonNullList(ids);
        level = Objects.requireNonNullElse(level, DEFAULT_LEVEL);
    }

    /**
     * 是否排除规则
     *
     * @return {@code boolean} 排除规则为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean excluded() {
        return mode == ReceiverRuleMode.EXCLUDE;
    }

    /**
     * 是否包含下级，为空时按否处理
     *
     * @return {@code boolean} 包含下级为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean withChildren() {
        return BooleanUtils.isTrue(includeChild);
    }
}
