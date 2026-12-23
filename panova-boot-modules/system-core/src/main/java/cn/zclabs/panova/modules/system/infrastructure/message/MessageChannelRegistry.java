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

package cn.zclabs.panova.modules.system.infrastructure.message;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageChannel;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageChannelRepository;
import cn.zclabs.panova.modules.system.infrastructure.support.AbstractDriverRegistry;
import cn.zclabs.panova.plugins.message.channel.api.MessageChannelDriver;
import cn.zclabs.panova.plugins.message.channel.api.MessageSender;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageChannelConfigDTO;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageChannelDeliveryMode;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 按账号缓存发送器并定期核对版本，修改节点提交后立即失效
 * 旧实例延迟关闭，每个应用实例分别按分钟限速
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Slf4j
@Component
public class MessageChannelRegistry extends AbstractDriverRegistry<MessageChannelDriver, MessageSender,
    SysMessageChannel, MessageChannelRegistry.CachedSender> {

    /**
     * 驱动配置校验消息的前缀，即公共的字段必填、无效提示；其唯一参数为配置键
     */
    private static final String[] CONFIG_MESSAGE_PREFIXES = {"common.field."};

    /**
     * 渠道账号仓储
     */
    private final SysMessageChannelRepository sysMessageChannelRepository;

    /**
     * 各账号当前分钟的发送计数
     */
    private final Map<String, RateWindow> rateWindows = new ConcurrentHashMap<>();

    /**
     * 登记插件提供的驱动；驱动标识重复时启动失败
     *
     * @param drivers                     已启用插件的驱动
     * @param sysMessageChannelRepository 渠道账号仓储
     * @param secretCipher                密钥配置解密
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public MessageChannelRegistry(List<MessageChannelDriver> drivers,
                                  SysMessageChannelRepository sysMessageChannelRepository,
                                  SecretCipher secretCipher) {
        super(drivers, MessageChannelDriver::provider, "消息渠道驱动标识重复: %s", secretCipher);
        this.sysMessageChannelRepository = sysMessageChannelRepository;
    }

    /**
     * 判断渠道账号的投递模式；驱动未启用或账号为空时默认按个人模式处理
     *
     * @param channel 渠道账号
     * @return {@link MessageChannelDeliveryMode} 投递模式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public MessageChannelDeliveryMode deliveryMode(SysMessageChannel channel) {
        if (channel == null) {
            return MessageChannelDeliveryMode.APP;
        }
        MessageChannelDriver driver = findDriver(channel.getProvider());
        if (driver == null) {
            return MessageChannelDeliveryMode.APP;
        }
        return driver.deliveryMode(new MessageChannelConfigDTO(JsonUtils.toStringMap(channel.getConfig())));
    }

    /**
     * 按渠道账号编码查询投递模式
     *
     * @param code 账号编码
     * @return {@link MessageChannelDeliveryMode} 投递模式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public MessageChannelDeliveryMode deliveryMode(String code) {
        if (StringUtils.isBlank(code)) {
            return MessageChannelDeliveryMode.APP;
        }
        return deliveryMode(sysMessageChannelRepository.findByCode(code));
    }

    /**
     * 按完整配置创建新发送器，不进入缓存；用于保存前校验和连接测试，调用方负责关闭
     * 配置错误中的字段名按请求语言翻译，与表单名称保持一致
     *
     * @param code     账号编码
     * @param provider 驱动标识
     * @param values   已解密的完整配置
     * @return {@link MessageSender} 新的发送器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public MessageSender open(String code, String provider, Map<String, String> values) {
        return openInstance(provider, CONFIG_MESSAGE_PREFIXES, "message.channel.field.%s.%s",
            driver -> driver.create(code, new MessageChannelConfigDTO(values)));
    }

    /**
     * 取得账号的发送器和当前状态；到达核对间隔后读取配置版本，版本变化时重新创建
     *
     * @param code 账号编码
     * @return {@link ChannelSender} 发送器及账号状态
     * @throws BizException 账号不存在、驱动未启用或配置不可用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public ChannelSender sender(String code) {
        CachedSender cached = current(code);
        return new ChannelSender(code, cached.instance(), cached.enabled(), cached.rateLimit());
    }

    /**
     * 按账号的每分钟上限占用一次发送额度
     *
     * @param code      账号编码
     * @param rateLimit 每分钟上限，为空表示不限
     * @return {@code boolean} 本分钟仍有额度时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public boolean tryAcquire(String code, Integer rateLimit) {
        if (rateLimit == null) {
            return true;
        }
        long minute = TimeUnit.NANOSECONDS.toMinutes(System.nanoTime());
        RateWindow window = rateWindows.compute(code, (_, existing) ->
            existing == null || existing.minute() != minute ? new RateWindow(minute, 1) : existing.next());
        return window.count() <= rateLimit;
    }

    @Override
    protected BizException providerRequiredException() {
        return BizException.i18n("message.channel.provider.required");
    }

    @Override
    protected BizException providerUnavailableException(String provider) {
        var providerName = new DefaultMessageSourceResolvable(
            new String[]{"message.channel.provider.%s".formatted(provider)}, provider);
        return BizException.i18n("message.channel.provider.unavailable", providerName);
    }

    @Override
    protected BizException entryUnavailableException(String code) {
        String displayCode = StringUtils.isBlank(code) ? Chars.PLACEHOLDER : code;
        return BizException.i18n("message.channel.account-unavailable", displayCode);
    }

    @Override
    protected SysMessageChannel loadRow(String code) {
        return sysMessageChannelRepository.findByCode(code);
    }

    @Override
    protected Integer rowVersion(SysMessageChannel row) {
        return row.getVersion();
    }

    @Override
    protected CachedSender refreshEntry(CachedSender existing, SysMessageChannel row, long now) {
        return existing.refreshed(row, now);
    }

    @Override
    protected CachedSender createEntry(SysMessageChannel row, long now) {
        return new CachedSender(build(row), row.getVersion(), row.enabled(), row.getRateLimit(), now);
    }

    @Override
    protected void logCloseFailure(MessageSender instance, Exception ex) {
        log.warn("消息渠道发送器关闭失败", ex);
    }

    /**
     * 按配置创建发送器；驱动缺失或配置不可用时记录原因并返回统一提示
     *
     * @param row 渠道账号
     * @return {@link MessageSender} 新的发送器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    private MessageSender build(SysMessageChannel row) {
        try {
            Map<String, String> values = decryptConfig(row.getConfig(), row.getSecretConfig());
            return open(row.getCode(), row.getProvider(), values);
        } catch (RuntimeException ex) {
            log.warn("消息渠道不可用, channelCode={}, provider={}", row.getCode(), row.getProvider(), ex);
            throw BizException.i18n("message.channel.account-unavailable", row.getCode());
        }
    }

    /**
     * 账号的发送器及当前状态
     *
     * @param code      账号编码
     * @param sender    发送器
     * @param enabled   账号是否启用
     * @param rateLimit 每分钟上限，为空表示不限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public record ChannelSender(String code, MessageSender sender, boolean enabled, Integer rateLimit) {
    }

    /**
     * 缓存的发送器及其配置版本
     *
     * @param instance  发送器
     * @param version   创建时的配置版本
     * @param enabled   账号是否启用
     * @param rateLimit 每分钟上限
     * @param checkedAt 最近一次核对版本的时间，{@link System#nanoTime()}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    protected record CachedSender(MessageSender instance, Integer version, boolean enabled,
                                  Integer rateLimit, long checkedAt) implements CachedEntry<MessageSender> {

        /**
         * 版本未变时刷新核对时间和账号状态；状态和限速修改不递增配置以外的版本时也能及时生效
         *
         * @param row 最新的账号
         * @param now 当前 {@link System#nanoTime()}
         * @return {@link CachedSender} 刷新后的缓存
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-04
         */
        CachedSender refreshed(SysMessageChannel row, long now) {
            return new CachedSender(instance, version, row.enabled(), row.getRateLimit(), now);
        }
    }

    /**
     * 一个账号在某一分钟内的发送计数
     *
     * @param minute 分钟序号
     * @param count  已占用的额度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    private record RateWindow(long minute, int count) {

        /**
         * 同一分钟内再占用一次
         *
         * @return {@link RateWindow} 计数加一后的窗口
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-04
         */
        RateWindow next() {
            return new RateWindow(minute, count + 1);
        }
    }
}
