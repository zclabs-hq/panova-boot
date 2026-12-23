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

package cn.zclabs.panova.modules.system.infrastructure.support;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.support.DefaultMessageSourceResolvable;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 外部驱动与运行时实例注册表基类，统一管理驱动登记、版本定时核对、配置解密缓存及旧实例延迟关闭
 *
 * @param <D> 驱动类型
 * @param <I> 运行时实例类型
 * @param <R> 数据库配置实体类型
 * @param <C> 缓存条目类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public abstract class AbstractDriverRegistry<D, I extends AutoCloseable, R,
    C extends AbstractDriverRegistry.CachedEntry<I>> implements DisposableBean {

    /**
     * 核对配置版本的间隔
     */
    private static final Duration REFRESH_INTERVAL = Duration.ofSeconds(30);

    /**
     * 被替换实例的关闭延迟
     */
    private static final Duration CLOSE_DELAY = Duration.ofMinutes(10);

    /**
     * 按驱动标识登记的驱动
     */
    private final Map<String, D> drivers;

    /**
     * 密钥配置解密
     */
    private final SecretCipher secretCipher;

    /**
     * 已创建的运行时实例缓存
     */
    private final Map<String, C> instances = new ConcurrentHashMap<>();

    /**
     * 等待关闭的旧实例及关闭时间（{@link System#nanoTime()}）
     */
    private final Map<I, Long> pendingClose = new ConcurrentHashMap<>();

    /**
     * 登记插件提供的驱动并检验标识唯一性，驱动标识重复时启动失败
     *
     * @param drivers                已启用插件的驱动列表
     * @param providerExtractor      驱动标识提取器
     * @param duplicateDriverMessage 驱动重复异常提示模板，包含单个 {@code %s} 占位符
     * @param secretCipher           密钥配置解密
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected AbstractDriverRegistry(List<D> drivers, Function<D, String> providerExtractor,
                                     String duplicateDriverMessage, SecretCipher secretCipher) {
        this.drivers = Collections.unmodifiableMap(drivers.stream()
            .collect(Collectors.toMap(providerExtractor, Function.identity(), (existing, _) -> {
                throw new IllegalStateException(duplicateDriverMessage.formatted(providerExtractor.apply(existing)));
            }, LinkedHashMap::new)));
        this.secretCipher = secretCipher;
    }

    /**
     * 已启用的驱动
     *
     * @return {@link List} 按插件注册顺序排列的驱动
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public List<D> drivers() {
        return List.copyOf(drivers.values());
    }

    /**
     * 驱动是否已启用
     *
     * @param provider 驱动标识
     * @return {@code boolean} 已启用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public boolean hasDriver(String provider) {
        return provider != null && drivers.containsKey(provider);
    }

    /**
     * 取得指定驱动，未选择或未启用时抛出业务异常
     *
     * @param provider 驱动标识
     * @return {@link D} 已启用的驱动
     * @throws BizException 驱动标识为空或驱动未启用时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public D requireDriver(String provider) {
        if (StringUtils.isBlank(provider)) {
            throw providerRequiredException();
        }
        D driver = drivers.get(provider);
        if (driver == null) {
            throw providerUnavailableException(provider);
        }
        return driver;
    }

    /**
     * 移除缓存的运行时实例，下次使用时按最新配置重建；旧实例延迟关闭，避免中断进行中的请求
     *
     * @param code 配置标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public void evict(String code) {
        C removed = instances.remove(code);
        if (removed == null) {
            return;
        }
        closeLater(removed.instance());
    }

    /**
     * 应用关闭时释放全部实例，包括等待延迟关闭的旧实例
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Override
    public void destroy() {
        pendingClose.keySet().forEach(this::closeQuietly);
        pendingClose.clear();
        instances.values().forEach(cached -> closeQuietly(cached.instance()));
        instances.clear();
    }

    /**
     * 查找已登记的驱动，不存在时返回空
     *
     * @param provider 驱动标识
     * @return {@link D} 驱动实例，不存在时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final D findDriver(String provider) {
        return provider == null ? null : drivers.get(provider);
    }

    /**
     * 创建不进缓存的运行时实例，并将驱动字段校验异常中的配置键改写为按驱动区分的表单字段名
     *
     * @param provider              驱动标识
     * @param configMessagePrefixes 需要改写字段名的消息前缀列表
     * @param fieldKeyFormat        字段国际化键格式，依次填入驱动标识和配置键
     * @param creator               根据驱动创建实例的函数
     * @return {@link I} 新创建的实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final I openInstance(String provider, String[] configMessagePrefixes, String fieldKeyFormat,
                                   Function<D, I> creator) {
        D driver = requireDriver(provider);
        try {
            return creator.apply(driver);
        } catch (BizException ex) {
            // 驱动的配置错误只带配置键，换成按驱动区分的字段名消息，与表单显示一致
            Object[] args = ex.getMessageArgs();
            if (Strings.CS.startsWithAny(ex.getMessageKey(), configMessagePrefixes)
                && args.length == 1 && args[0] instanceof String key) {
                var fieldName = new DefaultMessageSourceResolvable(
                    new String[]{fieldKeyFormat.formatted(provider, key)}, key);
                throw BizException.i18n(ex.getResultCode(), ex.getMessageKey(), ex, fieldName);
            }
            throw ex;
        }
    }

    /**
     * 合并明文配置与解密后的密钥配置
     *
     * @param configJson       明文配置 JSON
     * @param secretConfigJson 密文配置 JSON
     * @return {@link Map} 合并后的完整配置键值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final Map<String, String> decryptConfig(String configJson, String secretConfigJson) {
        Map<String, String> values = new LinkedHashMap<>(JsonUtils.toStringMap(configJson));
        values.putAll(secretCipher.decryptValues(JsonUtils.toStringMap(secretConfigJson)));
        return values;
    }

    /**
     * 取得缓存实例；到达核对间隔后读取配置版本，版本变化时重建并延迟关闭旧实例
     *
     * @param code 配置标识
     * @return {@link C} 当前有效的缓存条目
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final C current(String code) {
        if (StringUtils.isBlank(code)) {
            throw entryUnavailableException(code);
        }

        // 1. 未到核对间隔时直接使用缓存
        C cached = instances.get(code);
        long now = System.nanoTime();
        if (cached != null && now - cached.checkedAt() < REFRESH_INTERVAL.toNanos()) {
            return cached;
        }

        // 2. 顺带关闭到期的旧实例，再读取最新配置；配置已删除时移除缓存
        closeExpired(now);
        R row = loadRow(code);
        if (row == null) {
            evict(code);
            throw entryUnavailableException(code);
        }

        // 3. 加锁后重新比较版本，避免并发请求重复创建；版本未变只刷新核对时间和行内状态
        synchronized (instances) {
            C current = instances.get(code);
            if (current != null && Objects.equals(current.version(), rowVersion(row))) {
                C refreshed = refreshEntry(current, row, now);
                instances.put(code, refreshed);
                return refreshed;
            }

            // 4. 版本变化时按新配置创建实例，旧实例延迟关闭
            C created = createEntry(row, now);
            instances.put(code, created);
            if (current != null) {
                closeLater(current.instance());
            }
            return created;
        }
    }

    /**
     * 构造未选择驱动时的业务异常
     *
     * @return {@link BizException} 异常实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected abstract BizException providerRequiredException();

    /**
     * 构造驱动未启用时的业务异常
     *
     * @param provider 驱动标识
     * @return {@link BizException} 异常实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected abstract BizException providerUnavailableException(String provider);

    /**
     * 构造配置不存在或不可用时的业务异常
     *
     * @param code 配置标识，可能为空白
     * @return {@link BizException} 异常实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected abstract BizException entryUnavailableException(String code);

    /**
     * 按配置标识读取最新数据库配置记录
     *
     * @param code 配置标识
     * @return {@link R} 配置记录，不存在时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected abstract R loadRow(String code);

    /**
     * 读取数据库配置记录的版本号
     *
     * @param row 配置记录
     * @return {@link Integer} 版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected abstract Integer rowVersion(R row);

    /**
     * 版本未变化时刷新缓存条目的核对时间与行内状态
     *
     * @param existing 当前缓存条目
     * @param row      最新数据库配置记录
     * @param now      当前 {@link System#nanoTime()}
     * @return {@link C} 刷新后的缓存条目
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected abstract C refreshEntry(C existing, R row, long now);

    /**
     * 根据最新数据库配置创建新的实例及缓存条目
     *
     * @param row 数据库配置记录
     * @param now 当前 {@link System#nanoTime()}
     * @return {@link C} 新创建的缓存条目
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected abstract C createEntry(R row, long now);

    /**
     * 记录实例关闭失败日志
     *
     * @param instance 运行时实例
     * @param ex       关闭异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected abstract void logCloseFailure(I instance, Exception ex);

    /**
     * 登记被替换的实例，到期后由 {@link #closeExpired(long)} 关闭
     *
     * @param instance 被替换的实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void closeLater(I instance) {
        pendingClose.put(instance, System.nanoTime() + CLOSE_DELAY.toNanos());
    }

    /**
     * 关闭已到期的旧实例
     *
     * @param now 当前 {@link System#nanoTime()}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void closeExpired(long now) {
        pendingClose.entrySet().removeIf(entry -> {
            if (now - entry.getValue() < 0) {
                return false;
            }
            closeQuietly(entry.getKey());
            return true;
        });
    }

    /**
     * 关闭实例，失败只委托子类记录日志
     *
     * @param instance 运行时实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void closeQuietly(I instance) {
        try {
            instance.close();
        } catch (Exception ex) {
            logCloseFailure(instance, ex);
        }
    }

    /**
     * 注册表缓存条目接口，提供底层实例、配置版本与上次核对时间
     *
     * @param <I> 运行时实例类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected interface CachedEntry<I> {

        /**
         * 获取底层实例
         *
         * @return {@link I} 运行时实例
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        I instance();

        /**
         * 获取创建时对应的配置版本
         *
         * @return {@link Integer} 配置版本号
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        Integer version();

        /**
         * 获取最近一次核对版本的时间（{@link System#nanoTime()}）
         *
         * @return {@code long} 纳秒时间戳
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        long checkedAt();
    }
}
