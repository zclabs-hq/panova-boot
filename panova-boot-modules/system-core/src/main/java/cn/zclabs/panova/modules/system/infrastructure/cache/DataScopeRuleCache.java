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

package cn.zclabs.panova.modules.system.infrastructure.cache;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.domain.event.RoleDataRuleChangedEvent;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleDataRuleRepository;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 角色数据规则的本机快照，用 Redis 版本号发现其他实例的保存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Component
@RequiredArgsConstructor
public class DataScopeRuleCache {

    /**
     * 资源规则缓存版本的 Redis 键
     */
    private static final String VERSION_KEY = "panova:system:data-scope-rule-version";

    private final SysRoleDataRuleRepository sysRoleDataRuleRepository;

    private final RedisClient redisClient;

    /**
     * 每个工作区独立保存规则快照，版本变化时只替换该工作区的快照
     */
    private final Cache<String, Generation> generations = Caffeine.newBuilder()
        .maximumSize(512).expireAfterWrite(Duration.ofMinutes(10)).build();

    /**
     * 按角色、资源和操作读取规则；版本变化后丢弃本机快照
     *
     * @param roleIds      当前用户角色
     * @param resourceCode 资源编码
     * @param action       READ 或 WRITE
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public List<SysRoleDataRule> list(Collection<Long> roleIds, String resourceCode, String action) {
        String versionKey = versionKey(UserContextHolder.tenantId());
        String key = cacheKey(roleIds, resourceCode, action);
        while (true) {
            String version = currentVersion(versionKey);
            Generation snapshot = generations.asMap().compute(versionKey, (_, previous) ->
                previous != null && version.equals(previous.version())
                    ? previous : new Generation(version, new ConcurrentHashMap<>()));
            // 回源期间可能提交新规则；结果只写入捕获的代次，并在返回前复核共享版本
            List<SysRoleDataRule> result = snapshot.rules().computeIfAbsent(key, ignored -> List.copyOf(
                sysRoleDataRuleRepository.findByRoleIdsAndResource(roleIds, resourceCode, action)));
            if (version.equals(currentVersion(versionKey))) {
                return result;
            }
        }
    }

    /**
     * 规则保存后递增共享版本，并清掉本机快照
     *
     * @param event 规则变更
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @EventListener
    public void evict(RoleDataRuleChangedEvent event) {
        String versionKey = versionKey(event.getTenantId());
        try {
            redisClient.increment(versionKey);
        } finally {
            generations.invalidate(versionKey);
        }
    }

    /**
     * 平台角色和各租户的角色互不继承，分别维护规则版本
     *
     * @param tenantId 角色所属租户，平台角色为 {@code null}
     * @return {@link String} 工作区规则版本键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    private static String versionKey(Long tenantId) {
        return VERSION_KEY + Chars.COLON + UserContext.Session.scope(tenantId, Chars.COLON);
    }

    /**
     * 读取共享版本；Redis 失败向调用方传播，不使用失去一致性保证的旧权限
     *
     * @param versionKey 工作区规则版本键
     * @return {@link String} 共享规则版本，首次使用为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private String currentVersion(String versionKey) {
        String version = redisClient.get(versionKey);
        return ObjectUtils.getIfNull(version, Chars.ZERO);
    }

    /**
     * 按稳定角色顺序生成资源与动作维度的键
     *
     * @param roleIds      角色 ID 集合
     * @param resourceCode 资源编码
     * @param action       READ 或 WRITE
     * @return {@link String} 规则查询键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static String cacheKey(Collection<Long> roleIds, String resourceCode, String action) {
        return roleIds.stream().sorted().map(String::valueOf)
            .reduce((left, right) -> left + Chars.COMMA + right).orElse(Chars.EMPTY)
            + Chars.PIPE + resourceCode + Chars.PIPE + action;
    }

    /**
     * 一次共享版本对应的本机快照
     *
     * @param version 共享版本
     * @param rules   仅由本代次加载任务写入的规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private record Generation(String version, Map<String, List<SysRoleDataRule>> rules) {
    }

}
