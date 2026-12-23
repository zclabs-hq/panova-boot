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

package cn.zclabs.panova.infrastructure.security.session;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.cache.VersionedLoadUtils;
import cn.zclabs.panova.infrastructure.security.AuthRedisKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 按用户缓存各工作区的身份、权限和展示视图，键格式为 {@code panova:auth:user:{userId}}
 * 缓存的用户上下文不含会话；TTL 作用于整个 Hash，读取不续期，有效期和设置版本由 {@link UserContextSettingProvider} 提供
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserContextCache {

    /**
     * 用户上下文 Hash 键模板，{@code %s = userId}
     *
     * @since 1.0.0 - 2026-02-01
     */
    private static final String USER_HASH_KEY = AuthRedisKeys.PREFIX + "user:%s";

    /**
     * 用户信息字段模板，{@code p} 表示平台，{@code t{tenantId}} 表示指定租户
     *
     * @since 1.0.0 - 2026-02-01
     */
    private static final String CTX_FIELD = "ctx:%s";

    /**
     * 权限字段模板，{@code p} 表示平台，{@code t{tenantId}} 表示指定租户
     *
     * @since 1.0.0 - 2026-02-01
     */
    private static final String PERM_FIELD = "perm:%s";

    /**
     * 当前用户上下文视图字段模板，范围标识与 {@code ctx}、{@code perm} 相同
     *
     * @since 1.0.0 - 2026-02-01
     */
    private static final String VIEW_FIELD = "view:%s";

    /**
     * 公共菜单使用全局版本，角色、组织和租户菜单使用各自工作区的版本
     *
     * @since 1.0.0 - 2026-02-01
     */
    private static final String STRUCTURE_VERSION_KEY = AuthRedisKeys.PREFIX + "user-context-structure-version";

    /**
     * 视图最长保留时间；漏掉的失效路径最多把旧视图留到这个时长
     *
     * @since 1.0.0 - 2026-02-01
     */
    private static final Duration VIEW_MAX_AGE = Duration.ofMinutes(10);

    /**
     * 平台身份使用的字段标识
     *
     * @since 1.0.0 - 2026-02-01
     */
    private static final String PLATFORM_SCOPE = "p";

    /**
     * 租户身份使用的字段标识模板，{@code %s = tenantId}
     *
     * @since 1.0.0 - 2026-02-01
     */
    private static final String TENANT_SCOPE = "t%s";

    private final RedisClient redisClient;
    private final UserContextSettingProvider settingProvider;

    /**
     * 重新加载数据前读取设置版本，构建完成和写入缓存后再次核对
     * 版本变化时重建，写入内容保留构建时的版本号，避免被误认为新配置；重试次数不设上限
     *
     * @param tenantId 当前租户 ID；平台身份传 {@code null}
     * @param loader   每次调用都重新读取生效设置的上下文构建器
     * @return {@link UserContext} 通过设置版本复核的上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public UserContext loadAndSave(Long tenantId, Supplier<UserContext> loader) {
        return VersionedLoadUtils.loadStable(() -> settingProvider.settingVersion(tenantId), loader, (version, context) -> {
            // 内容与构建版本一起写入，不保存会话，续期仍作用于整个用户 Hash
            String key = userHashKey(context.userId());
            redisClient.hashPutObject(key, ctxField(tenantId), new VersionedContext(version, context.withSession(null)));
            redisClient.expire(key, cacheTimeout());
            return true;
        });
    }

    /**
     * 上下文和权限完整且版本有效时仅续期，否则重建后按原值原子替换
     * 设置版本或原值变化时重试，续期仅核对字段存在
     *
     * @param userId           用户 ID
     * @param tenantId         当前租户 ID；平台身份传 {@code null}
     * @param loader           重新读取角色、组织等数据的构建器
     * @param permissionLoader 使用本次新角色计算权限的构建器
     * @return {@link UserContext} 已复用或与权限一起发布的上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public UserContext refreshOrRebuild(Long userId, Long tenantId, Supplier<UserContext> loader,
                                        Function<UserContext, List<String>> permissionLoader) {
        Objects.requireNonNull(loader, "loader");
        Objects.requireNonNull(permissionLoader, "permissionLoader");
        String key = userHashKey(userId);
        String contextField = ctxField(tenantId);
        String permissionField = permField(tenantId);
        while (true) {
            // 1. 一次读出两个字段的原值，再取当前设置版本
            List<Object> oldFields = redisClient.hashGetPair(key, contextField, permissionField);
            Object oldContext = oldFields.get(0);
            Object oldPermissions = oldFields.get(1);
            String version = settingProvider.settingVersion(tenantId);

            // 2. 当前用户的上下文版本有效且权限字段存在时，只续期现有 Hash；字段消失则重新读取
            VersionedContext cached = JsonUtils.fromJson(Objects.toString(oldContext, null), VersionedContext.class);
            if (cached != null && cached.context() != null && Objects.equals(userId, cached.context().userId())
                && version.equals(cached.version()) && !ObjectUtils.isEmpty(oldPermissions)) {
                if (renewExisting(userId, tenantId)) {
                    return cached.context();
                }
                continue;
            }

            // 3. 任一字段缺失或版本失效时，在内存中重新读取角色及权限，失败不改 Redis
            UserContext context = loader.get();
            if (!Objects.equals(userId, context.userId())) {
                throw new IllegalStateException("用户上下文与刷新令牌所属用户不一致");
            }
            List<String> permissions = Objects.requireNonNullElse(permissionLoader.apply(context), List.of());

            // 4. 设置已更新时丢弃本次结果，重新读取用户数据
            if (!version.equals(settingProvider.settingVersion(tenantId))) {
                continue;
            }

            // 5. 原字段仍与读取值一致时，一次写入上下文和权限并续期；不一致则重新构建
            boolean written = redisClient.hashPutPairIfUnchanged(key,
                new RedisClient.HashFieldUpdate(contextField, Objects.toString(oldContext, null),
                    new VersionedContext(version, context)),
                new RedisClient.HashFieldUpdate(permissionField, Objects.toString(oldPermissions, null),
                    permissions),
                cacheTimeout());
            if (!written) {
                continue;
            }

            // 6. 写入缓存后再核对设置版本，本请求不能返回已经失效的上下文
            if (version.equals(settingProvider.settingVersion(tenantId))) {
                return context;
            }
        }
    }

    /**
     * 先读取带版本的上下文字段，再与实时设置版本比较
     * 字段缺失、旧格式或版本不一致均按未命中；重新加载数据时另行核对加载前后的版本
     *
     * @param userId   用户 ID
     * @param tenantId 当前租户 ID；平台身份传 {@code null}
     * @return {@link Optional} 已验证的上下文，旧格式或旧版本为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public Optional<UserContext> get(Long userId, Long tenantId) {
        VersionedContext cached = redisClient.hashGetObject(userHashKey(userId), ctxField(tenantId), VersionedContext.class);
        if (cached == null || cached.context() == null
            || !settingProvider.settingVersion(tenantId).equals(cached.version())) {
            return Optional.empty();
        }
        return Optional.of(cached.context());
    }

    /**
     * Redis 内部缓存格式，版本和上下文一起写入，不改变对外 UserContext 协议
     *
     * @param version 构建前捕获的设置版本
     * @param context 同一版本下构建的用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public record VersionedContext(String version, UserContext context) {
    }

    /**
     * 读取所有工作区共用的菜单结构版本
     *
     * @return {@link String} 当前结构版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public String currentStructureVersion() {
        String version = redisClient.get(STRUCTURE_VERSION_KEY);
        return StringUtils.defaultIfBlank(version, Chars.ZERO);
    }

    /**
     * 工作区视图同时依赖公共菜单和本工作区的结构
     *
     * @param tenantId 目标租户 ID，平台传 {@code null}
     * @return {@link String} 当前工作区的组合版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    public String currentStructureVersion(Long tenantId) {
        return redisClient.getVersionPair(STRUCTURE_VERSION_KEY, structureVersionKey(tenantId));
    }

    /**
     * 公共菜单变更后递增全局版本，所有工作区都需要重新加载
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public void bumpStructureVersion() {
        Long version = redisClient.increment(STRUCTURE_VERSION_KEY);
        log.debug("递增用户上下文结构版本, version={}", version);
    }

    /**
     * 角色、组织或租户菜单变更后，只更新所属工作区的版本
     *
     * @param tenantId 目标租户 ID，平台传 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    public void bumpStructureVersion(Long tenantId) {
        redisClient.increment(structureVersionKey(tenantId));
    }

    /**
     * 生成工作区结构版本键，平台自身的变更不影响租户
     *
     * @param tenantId 目标租户 ID，平台传 {@code null}
     * @return {@link String} 工作区结构版本键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    private static String structureVersionKey(Long tenantId) {
        return STRUCTURE_VERSION_KEY + Chars.COLON + UserContext.Session.scope(tenantId, Chars.COLON);
    }

    /**
     * 先读取带版本的视图字段，再读取实时设置版本和结构版本，并检查最长保留时间
     * 字段缺失、旧格式或版本不一致均按未命中；重新加载数据时仍核对加载前后及写入后的版本
     *
     * @param userId   用户 ID
     * @param tenantId 当前租户 ID；平台身份传 {@code null}
     * @param type     数据类型
     * @param <T>      数据类型
     * @return {@link Optional} 仍有效的视图；未命中时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public <T> Optional<T> getView(Long userId, Long tenantId, Class<T> type) {
        Objects.requireNonNull(type, "type");
        VersionedView cached = readView(userId, tenantId);
        if (cached == null) {
            return Optional.empty();
        }
        if (!isFreshView(cached, currentViewVersion(tenantId))) {
            return Optional.empty();
        }
        T payload = JsonUtils.fromJson(cached.payloadJson(), type);
        if (payload == null) {
            log.debug("用户上下文视图载荷无法解析，按未命中处理, userId={}, tenantId={}", userId, tenantId);
            return Optional.empty();
        }
        return Optional.of(payload);
    }

    /**
     * 在稳定的设置和结构版本下构建视图，版本变化时重试，不返回旧版本结果
     * {@code cacheable=false} 时不写缓存，缓存 TTL 与用户上下文相同
     *
     * @param userId    用户 ID
     * @param tenantId  当前租户 ID；平台身份传 {@code null}
     * @param type      数据类型，只用于约束调用方，写入时按运行时对象序列化
     * @param loader    未命中时的构建器；每次调用都重新读取
     * @param cacheable 本次结果能否写入缓存；读取失败后的空回退应返回 false
     * @param <T>       数据类型
     * @return {@code T} 通过两个版本复核的视图；不可缓存时为本次构建结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public <T> T loadAndSaveView(Long userId, Long tenantId, Class<T> type, Supplier<T> loader, Predicate<T> cacheable) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(cacheable, "cacheable");
        return VersionedLoadUtils.loadStable(() -> currentViewVersion(tenantId), loader, (version, value) -> {
            // 调用方判定不可缓存时只返回本次结果；可缓存结果与两项构建前读取的版本一同写入
            if (!cacheable.test(value)) {
                return false;
            }
            VersionedView stored = new VersionedView(version.settings(), version.structure(), Instant.now().toEpochMilli(),
                JsonUtils.toJson(value));
            String key = userHashKey(userId);
            redisClient.hashPutObject(key, viewField(tenantId), stored);
            redisClient.expire(key, cacheTimeout());
            return true;
        });
    }

    /**
     * 读取视图依赖的设置版本和结构版本，任一不同都需要重新构建
     *
     * @param tenantId 目标租户 ID，平台传 {@code null}
     * @return {@link ViewVersion} 当前两项版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private ViewVersion currentViewVersion(Long tenantId) {
        return new ViewVersion(settingProvider.settingVersion(tenantId), currentStructureVersion(tenantId));
    }

    /**
     * 视图构建时依赖的两项版本
     *
     * @param settings  设置版本
     * @param structure 上下文结构版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private record ViewVersion(String settings, String structure) {
    }

    /**
     * 视图在 Redis 中的保存格式；设置版本和结构版本一起写入，调用方只取得其中的业务数据
     *
     * @param settingsVersion     构建前捕获的设置版本
     * @param structureVersion    构建前捕获的结构版本
     * @param cachedAtEpochMillis 写入时的纪元毫秒，用于最长保留时间
     * @param payloadJson         同一对版本下构建的业务数据 JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public record VersionedView(String settingsVersion, String structureVersion, long cachedAtEpochMillis,
                                String payloadJson) {
    }

    /**
     * 删除用户在平台和所有租户下的信息与权限缓存，但不退出登录
     * 角色、权限或状态变化后调用，只删该用户唯一 Hash 键，无需扫描 Redis
     *
     * @param userId 用户 ID；为空时不处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public void evict(Long userId) {
        if (userId == null) {
            return;
        }
        redisClient.delete(userHashKey(userId));
        invalidateCurrentRequest(Set.of(userId), true, null);
        log.debug("驱逐用户全部维度上下文及权限缓存, userId={}", userId);
    }

    /**
     * 删除用户在平台或指定租户下的信息、权限和视图缓存，只删对应 {@code ctx}/{@code perm}/{@code view} 字段，
     * 保留其他租户下的缓存
     *
     * @param userId   用户 ID；为空时不处理
     * @param tenantId 租户 ID；平台身份传 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public void evict(Long userId, Long tenantId) {
        if (userId == null) {
            return;
        }
        Long hashed = redisClient.hashDelete(
            userHashKey(userId), ctxField(tenantId), permField(tenantId), viewField(tenantId));
        invalidateCurrentRequest(Set.of(userId), false, tenantId);
        log.debug("驱逐用户上下文、权限及视图缓存, hashed={}, userId={}, tenantId={}", hashed, userId, tenantId);
    }

    /**
     * 批量删除多个用户的全部缓存，角色、菜单等变化波及大量用户时使用，分批发送而不是逐个用户往返
     *
     * @param targets 用户 ID，允许为空或含 null，内部去重
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public void evict(Collection<Long> targets) {
        Set<Long> userIds = CollectionUtils.toUniqueSet(targets);
        if (userIds.isEmpty()) {
            return;
        }
        long removed = redisClient.deleteInBatches(userIds.stream().map(this::userHashKey).toList());
        invalidateCurrentRequest(userIds, true, null);
        log.debug("批量驱逐用户全部维度上下文及权限缓存, userCount={}, removed={}", userIds.size(), removed);
    }

    /**
     * 批量删除多个用户在平台或指定租户下的信息、权限和视图缓存，保留其他租户下的缓存
     *
     * @param targets  用户 ID，允许为空或含 null，内部去重
     * @param tenantId 租户 ID；平台身份传 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public void evict(Collection<Long> targets, Long tenantId) {
        Set<Long> userIds = CollectionUtils.toUniqueSet(targets);
        if (userIds.isEmpty()) {
            return;
        }
        redisClient.hashDeleteInBatches(userIds.stream().map(this::userHashKey).toList(),
            ctxField(tenantId), permField(tenantId), viewField(tenantId));
        invalidateCurrentRequest(userIds, false, tenantId);
        log.debug("批量驱逐用户上下文、权限及视图缓存, userCount={}, tenantId={}", userIds.size(), tenantId);
    }

    /**
     * 清除范围包含本次请求的用户及工作区时，使已读取的角色和权限失效
     *
     * @param userIds    已清除缓存的用户 ID
     * @param allTenants 是否清除了这些用户在所有工作区的缓存
     * @param tenantId   只清除单个工作区缓存时的租户 ID；平台为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private static void invalidateCurrentRequest(Set<Long> userIds, boolean allTenants, Long tenantId) {
        RequestPermissionCache current = RequestPermissionCache.current();
        if (current != null && userIds.contains(current.getUserId())
            && (allTenants || Objects.equals(current.getTenantId(), tenantId))) {
            current.invalidateAuthorization();
        }
    }

    /**
     * 保存用户在平台或指定租户下的按钮权限，供 Sa-Token {@code StpInterface} 鉴权使用
     * 写入权限字段时续期整个用户 Hash，保留原有 TTL 策略
     *
     * @param userId      用户 ID
     * @param tenantId    当前租户 ID；平台身份传 {@code null}
     * @param permissions 按钮权限标识列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public void savePermissions(Long userId, Long tenantId, List<String> permissions) {
        List<String> safePermissions = Objects.requireNonNullElse(permissions, List.of());
        String key = userHashKey(userId);
        redisClient.hashPutListAndExpire(key, permField(tenantId), safePermissions, cacheTimeout());
        log.debug("写入用户权限缓存, userId={}, tenantId={}, size={}", userId, tenantId, safePermissions.size());
    }

    /**
     * 刷新令牌复用缓存时，只给仍有上下文和权限字段的用户 Hash 续期，不回写已读出的旧内容
     * 任一字段被并发驱逐时返回 false，让调用方重新构建
     *
     * @param userId   用户 ID
     * @param tenantId 当前租户 ID；平台身份传 {@code null}
     * @return {@code boolean} 两个字段仍存在且续期成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private boolean renewExisting(Long userId, Long tenantId) {
        return redisClient.hashExpireIfFieldsExist(userHashKey(userId), ctxField(tenantId), permField(tenantId),
            cacheTimeout());
    }

    /**
     * 读取用户在平台或指定租户下的按钮权限
     *
     * @param userId   用户 ID
     * @param tenantId 当前租户 ID；平台身份传 {@code null}
     * @return {@link Optional} 字段缺失时为空；字段存在但列表为空或无法解析时，返回包含空列表的 Optional
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public Optional<List<String>> getPermissions(Long userId, Long tenantId) {
        return redisClient.hashGetListOptional(userHashKey(userId), permField(tenantId), String.class);
    }

    /**
     * 生成用户唯一的 Hash 键
     *
     * @param userId 用户 ID
     * @return {@link String} Redis Hash 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private String userHashKey(Long userId) {
        return USER_HASH_KEY.formatted(userId);
    }

    /**
     * 生成平台或指定租户下的用户信息字段名
     *
     * @param tenantId 租户 ID；平台身份传 {@code null}
     * @return {@link String} Hash 字段名，如 {@code ctx:p} / {@code ctx:t100}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private String ctxField(Long tenantId) {
        return CTX_FIELD.formatted(scope(tenantId));
    }

    /**
     * 生成平台或指定租户下的权限字段名
     *
     * @param tenantId 租户 ID；平台身份传 {@code null}
     * @return {@link String} Hash 字段名，如 {@code perm:p} / {@code perm:t100}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private String permField(Long tenantId) {
        return PERM_FIELD.formatted(scope(tenantId));
    }

    /**
     * 生成平台或指定租户下的视图字段名
     *
     * @param tenantId 租户 ID；平台身份传 {@code null}
     * @return {@link String} Hash 字段名，如 {@code view:p} / {@code view:t100}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private String viewField(Long tenantId) {
        return VIEW_FIELD.formatted(scope(tenantId));
    }

    /**
     * 原始 HGET 缺失直接返回空；有值但无法解析时记调试日志并按未命中处理
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID；平台身份传 {@code null}
     * @return {@link VersionedView} 已解析的视图；缺失或旧格式时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private VersionedView readView(Long userId, Long tenantId) {
        String key = userHashKey(userId);
        String field = viewField(tenantId);
        Object raw = redisClient.hashGet(key, field);
        if (raw == null) {
            return null;
        }
        VersionedView cached = JsonUtils.fromJson(raw.toString(), VersionedView.class);
        if (cached == null) {
            log.debug("用户上下文视图缓存无法解析，按未命中处理, userId={}, tenantId={}", userId, tenantId);
        }
        return cached;
    }

    /**
     * 视图同时满足设置版本、结构版本，且写入时间距现在不超过 {@link #VIEW_MAX_AGE}
     *
     * @param cached  已解析的视图，为空时无效
     * @param version 读取视图后取得的设置版本和结构版本
     * @return {@code boolean} 仍可返回给当前请求时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private boolean isFreshView(VersionedView cached, ViewVersion version) {
        if (cached == null || cached.settingsVersion() == null || cached.structureVersion() == null
            || cached.payloadJson() == null) {
            return false;
        }
        long ageMillis = Instant.now().toEpochMilli() - cached.cachedAtEpochMillis();
        return version.settings().equals(cached.settingsVersion())
            && version.structure().equals(cached.structureVersion())
            && ageMillis <= VIEW_MAX_AGE.toMillis();
    }

    /**
     * 生成身份范围标识：平台身份返回 {@link #PLATFORM_SCOPE}，租户身份返回 {@code t{tenantId}}
     *
     * @param tenantId 租户 ID；平台身份传 {@code null}
     * @return {@link String} 平台或租户的字段标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private String scope(Long tenantId) {
        return tenantId == null ? PLATFORM_SCOPE : TENANT_SCOPE.formatted(tenantId);
    }

    /**
     * 统一获取缓存 TTL，取值来自登录会话安全策略中各端免登录保持时长的最大值，与免登录时长共用同一处配置
     *
     * @return {@link Duration} 缓存超时时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private Duration cacheTimeout() {
        return settingProvider.userContextCacheTtl();
    }
}
