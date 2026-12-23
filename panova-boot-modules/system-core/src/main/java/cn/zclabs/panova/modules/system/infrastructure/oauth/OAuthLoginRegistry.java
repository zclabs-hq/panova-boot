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

package cn.zclabs.panova.modules.system.infrastructure.oauth;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.application.service.SysIdentityService;
import cn.zclabs.panova.modules.system.domain.setting.OAuthLoginSetting;
import cn.zclabs.panova.plugins.oauth.login.api.OAuthLoginClient;
import cn.zclabs.panova.plugins.oauth.login.api.OAuthLoginDriver;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthLoginConfigDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登记扫码登录驱动，按登录身份策略中的平台配置创建并缓存客户端
 * <p>
 * 驱动按插件标识的大写形式对应登录身份类型，对应不上的驱动不登记；同一身份类型出现两个驱动时启动失败
 * 客户端按身份类型和端类型缓存，调用方每次传入刚读出的配置，配置内容变化时按新配置重建，其他节点修改配置后无需重启
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
@Slf4j
@Component
public class OAuthLoginRegistry {

    /**
     * 驱动配置校验消息的前缀，即公共的字段必填、无效提示；其唯一参数为配置键
     */
    private static final String CONFIG_MESSAGE_PREFIX = "common.field.";

    /**
     * 按身份类型登记的驱动
     */
    private final Map<IdentityType, OAuthLoginDriver> drivers;

    /**
     * 密钥配置解密
     */
    private final SecretCipher secretCipher;

    /**
     * 已创建的客户端及创建时的配置
     */
    private final Map<ClientKey, CachedClient> clients = new ConcurrentHashMap<>();

    /**
     * 登记插件提供的驱动
     *
     * @param drivers      已启用插件的驱动
     * @param secretCipher 密钥配置解密
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public OAuthLoginRegistry(List<OAuthLoginDriver> drivers, SecretCipher secretCipher) {
        Map<IdentityType, OAuthLoginDriver> registered = new EnumMap<>(IdentityType.class);
        for (OAuthLoginDriver driver : drivers) {
            IdentityType identityType = IdentityType.ofOAuthProvider(driver.provider());
            if (identityType == null) {
                log.warn("扫码登录驱动没有对应的登录身份类型，已忽略, provider={}", driver.provider());
                continue;
            }
            if (registered.putIfAbsent(identityType, driver) != null) {
                throw new IllegalStateException("扫码登录驱动标识重复: %s".formatted(driver.provider()));
            }
        }
        this.drivers = Map.copyOf(registered);
        this.secretCipher = secretCipher;
    }

    /**
     * 取得驱动
     *
     * @param identityType 扫码平台身份类型
     * @return {@link OAuthLoginDriver} 驱动；插件未启用时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public OAuthLoginDriver findDriver(IdentityType identityType) {
        return identityType == null ? null : drivers.get(identityType);
    }

    /**
     * 取得驱动，插件未启用时拒绝
     *
     * @param identityType 扫码平台身份类型
     * @return {@link OAuthLoginDriver} 驱动
     * @throws BizException 插件未启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public OAuthLoginDriver requireDriver(IdentityType identityType) {
        OAuthLoginDriver driver = findDriver(identityType);
        if (driver == null) {
            throw BizException.i18n("system.oauth.provider.unavailable", SysIdentityService.typeName(identityType));
        }
        return driver;
    }

    /**
     * 按平台配置创建新客户端，不进入缓存；用于保存设置前检查配置是否完整
     * 配置错误中的字段名按请求语言翻译，与设置页的字段名称保持一致
     *
     * @param identityType 扫码平台身份类型
     * @param loginDevice  登录端类型
     * @param setting      平台配置，应用密钥为密文
     * @return {@link OAuthLoginClient} 新的客户端
     * @throws BizException 插件未启用、密钥无法解密或配置不完整
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public OAuthLoginClient open(IdentityType identityType, OAuthLoginSetting setting, LoginDevice loginDevice) {
        OAuthLoginDriver driver = requireDriver(identityType);
        String appSecret = setting.appSecret() == null ? null
            : secretCipher.decryptValues(Map.of(OAuthLoginConfigDTO.APP_SECRET, setting.appSecret()))
            .get(OAuthLoginConfigDTO.APP_SECRET);
        try {
            return driver.create(new OAuthLoginConfigDTO(setting.appId(), setting.agentId(), appSecret, loginDevice.name()));
        } catch (BizException ex) {
            // 驱动的配置错误只带配置键，换成按平台区分的字段名消息，与设置页显示一致
            Object[] args = ex.getMessageArgs();
            if (ex.getMessageKey() != null && ex.getMessageKey().startsWith(CONFIG_MESSAGE_PREFIX)
                && args.length == 1 && args[0] instanceof String key) {
                var fieldName = new DefaultMessageSourceResolvable(
                    new String[]{"system.oauth.field.%s.%s".formatted(driver.provider(), key)}, key);
                throw BizException.i18n(ex.getResultCode(), ex.getMessageKey(), ex, fieldName);
            }
            throw ex;
        }
    }

    /**
     * 取得平台配置对应的客户端；缓存的配置与传入配置相同时直接使用，否则按传入配置重建
     * 并发重建时只是多创建一次，后放入的覆盖先放入的，客户端没有需要释放的资源
     *
     * @param identityType 扫码平台身份类型
     * @param loginDevice  登录端类型
     * @param setting      刚读出的平台配置，应用密钥为密文
     * @return {@link OAuthLoginClient} 客户端
     * @throws BizException 插件未启用、密钥无法解密或配置不完整
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public OAuthLoginClient client(IdentityType identityType, OAuthLoginSetting setting, LoginDevice loginDevice) {
        ClientKey key = new ClientKey(identityType, loginDevice);
        CachedClient cached = clients.get(key);
        if (cached != null && cached.setting().equals(setting)) {
            return cached.client();
        }
        OAuthLoginClient created = open(identityType, setting, loginDevice);
        clients.put(key, new CachedClient(setting, created));
        return created;
    }


    /**
     * 客户端缓存键
     *
     * @param identityType 身份类型
     * @param loginDevice  登录端类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    private record ClientKey(IdentityType identityType, LoginDevice loginDevice) {
    }

    /**
     * 缓存的客户端及创建时的配置
     *
     * @param setting 创建时的平台配置
     * @param client  客户端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    private record CachedClient(OAuthLoginSetting setting, OAuthLoginClient client) {
    }
}
