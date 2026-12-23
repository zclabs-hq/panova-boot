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

package cn.zclabs.panova.modules.system.domain.model;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 一个基准人逐级向上查找部门负责人的过程，记录当前部门、已计入的人员和已查过的部门
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public final class DeptLeaderSearch {

    /**
     * 基准人
     */
    private final Long userId;

    /**
     * 要找的级数
     */
    private final int level;

    /**
     * 已经计入的人员，含基准人本身
     */
    private final Set<Long> seenUsers = new HashSet<>();

    /**
     * 已经查过的部门，防止部门数据循环引用时无限向上
     */
    private final Set<Long> seenDeptIds = new HashSet<>();

    /**
     * 当前所在部门
     */
    private Long deptId;

    /**
     * 已经找到的级数
     */
    private int found;

    /**
     * 第 {@code level} 级的负责人，找到前为空
     */
    private List<Long> leaders = List.of();

    /**
     * @param userId 基准人
     * @param level  要找的级数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public DeptLeaderSearch(Long userId, int level) {
        this.userId = userId;
        this.level = level;
        seenUsers.add(userId);
    }

    /**
     * 移到下一个部门
     *
     * @param nextDeptId 下一个部门 ID，可为空
     * @return {@code boolean} 还能继续查找时为 true；部门为空或已经查过时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean moveTo(Long nextDeptId) {
        deptId = nextDeptId;
        return deptId != null && seenDeptIds.add(deptId);
    }

    /**
     * 计入当前部门的有效负责人；只有出现尚未计入的人时才算向上一级
     *
     * @param activePrincipals 当前部门的有效负责人
     * @return {@code boolean} 还要继续向上时为 true；已经找到第 {@code level} 级时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean visit(List<Long> activePrincipals) {
        List<Long> fresh = activePrincipals.stream().filter(id -> !seenUsers.contains(id)).toList();
        if (fresh.isEmpty()) {
            return true;
        }
        found++;
        if (found == level) {
            leaders = fresh;
            return false;
        }
        seenUsers.addAll(fresh);
        return true;
    }

    /**
     * @return {@link Long} 基准人
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public Long userId() {
        return userId;
    }

    /**
     * @return {@link Long} 当前所在部门
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public Long deptId() {
        return deptId;
    }

    /**
     * @return {@link List} 第 {@code level} 级的负责人；没找到时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public List<Long> leaders() {
        return leaders;
    }
}
