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

package cn.zclabs.panova.infrastructure.security.secret;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.SecurityProperties;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;

/**
 * 使用 AES-256-GCM 加解密数据库密钥配置，每次加密生成随机 IV
 * 主密钥取自 {@code panova.security.secret-key}，其 SHA-256 摘要作为 AES 密钥；未配置时加解密抛业务异常
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Slf4j
@Component
public class SecretCipher {

    /**
     * 密文格式版本，更换算法时据此区分旧数据
     */
    private static final String VERSION_PREFIX = "v1:";

    /**
     * GCM 推荐的 IV 长度
     */
    private static final int IV_BYTES = 12;

    /**
     * 认证标签长度
     */
    private static final int TAG_BITS = 128;

    /**
     * 主密钥最短长度，避免使用易猜测的短口令
     */
    private static final int MIN_SECRET_KEY_LENGTH = 32;

    /**
     * 加密算法
     */
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    /**
     * 用主密钥的 SHA-256 摘要生成的 AES 密钥，未配置主密钥时为空
     */
    private final SecretKeySpec key;

    /**
     * IV 随机源
     */
    private final SecureRandom random = new SecureRandom();

    /**
     * 读取主密钥；未配置时不可用，配置了但长度不足时启动失败
     *
     * @param securityProperties 应用安全配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public SecretCipher(SecurityProperties securityProperties) {
        this.key = deriveKey(securityProperties.getSecretKey());
    }

    /**
     * 对主密钥计算 SHA-256 摘要，作为 AES 加解密使用的密钥
     *
     * @param secretKey 主密钥，可为空
     * @return {@link SecretKeySpec} AES 密钥；未配置主密钥时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static SecretKeySpec deriveKey(String secretKey) {
        if (StringUtils.isBlank(secretKey)) {
            return null;
        }
        if (secretKey.length() < MIN_SECRET_KEY_LENGTH) {
            throw new IllegalStateException("panova.security.secret-key 至少需要 %d 个字符".formatted(MIN_SECRET_KEY_LENGTH));
        }

        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(secretKey.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(digest, "AES");
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("密钥派生失败", ex);
        }
    }

    /**
     * 是否已配置主密钥
     *
     * @return {@code boolean} 可以加解密时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public boolean available() {
        return key != null;
    }

    /**
     * 加密明文
     *
     * @param plainText 明文
     * @return {@link String} 带版本前缀的 Base64 密文
     * @throws BizException          未配置主密钥
     * @throws IllegalStateException 加密失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public String encrypt(String plainText) {
        // 1. 确认主密钥已配置，并为本次加密生成随机 IV
        SecretKeySpec secretKey = requireKey();
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);

        // 2. 加密后依次保存 IV 和密文，添加版本前缀供解密时识别
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] payload = ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
            return VERSION_PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("密钥加密失败", ex);
        }
    }

    /**
     * 解密密文；主密钥变更或密文被篡改时认证失败
     *
     * @param cipherText {@link #encrypt(String)} 生成的密文
     * @return {@link String} 明文
     * @throws BizException          未配置主密钥
     * @throws IllegalStateException 格式不正确或认证失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public String decrypt(String cipherText) {
        // 1. 确认主密钥已配置，只接受当前版本格式的密文
        SecretKeySpec secretKey = requireKey();
        if (cipherText == null || !cipherText.startsWith(VERSION_PREFIX)) {
            throw new IllegalStateException("密文格式不正确");
        }

        // 2. 解码并检查长度，IV 后必须还有密文
        try {
            byte[] payload = Base64.getDecoder().decode(cipherText.substring(VERSION_PREFIX.length()));
            if (payload.length <= IV_BYTES) {
                throw new IllegalStateException("密文格式不正确");
            }

            // 3. 用前段 IV 解密并校验认证标签，主密钥不匹配或数据被篡改时失败
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, payload, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(payload, IV_BYTES, payload.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException | GeneralSecurityException ex) {
            throw new IllegalStateException("密钥解密失败，请检查主密钥是否变更", ex);
        }
    }

    /**
     * 逐项解密键值形式的密钥配置；任一项无法解密时整体失败，不返回部分明文
     *
     * @param encrypted 键为配置项、值为 {@link #encrypt(String)} 密文的键值，可为空映射
     * @return {@link Map} 保持原键顺序的明文键值
     * @throws BizException 未配置主密钥，或主密钥变更导致无法解密
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public Map<String, String> decryptValues(Map<String, String> encrypted) {
        if (encrypted.isEmpty()) {
            return Map.of();
        }
        Map<String, String> values = new LinkedHashMap<>();
        try {
            encrypted.forEach((name, value) -> values.put(name, decrypt(value)));
        } catch (IllegalStateException ex) {
            log.warn("密钥配置解密失败，请检查 PANOVA_SECRET_KEY 是否变更", ex);
            throw BizException.i18n("common.secret.invalid");
        }
        return values;
    }

    /**
     * 合并表单提交值与已保存的密文：非密钥字段直接使用提交值；密钥字段填写时使用新值，
     * 留空时沿用已保存的密文，列入清除时删除；表单不回显密钥，留空即表示不修改
     *
     * @param fieldKeys      全部字段，按此顺序输出
     * @param secretKeys     其中需要加密的字段
     * @param submitted      提交的值，可为 null
     * @param storedSecrets  已保存的密文，可为空映射
     * @param clearedSecrets 需要清除的密钥字段，可为 null
     * @param encrypt        是否加密新填写的密钥；仅测试连接、不保存时传 false
     * @return {@link SecretFormValues} 待保存的明文和密文，以及全部字段的明文
     * @throws BizException 沿用的密文无法解密，或需要加密但未配置主密钥
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public SecretFormValues merge(List<String> fieldKeys, Set<String> secretKeys, Map<String, String> submitted,
                                  Map<String, String> storedSecrets, Collection<String> clearedSecrets,
                                  boolean encrypt) {
        Map<String, String> input = Objects.requireNonNullElse(submitted, Map.of());
        Collection<String> cleared = Objects.requireNonNullElse(clearedSecrets, List.of());

        // 1. 找出留空且未清除的密钥字段，解密已保存的值，任一项无法解密则整体失败
        Map<String, String> retained = new LinkedHashMap<>();
        for (String key : fieldKeys) {
            if (secretKeys.contains(key) && StringUtils.isBlank(input.get(key)) && !cleared.contains(key)
                && storedSecrets.containsKey(key)) {
                retained.put(key, storedSecrets.get(key));
            }
        }
        Map<String, String> retainedValues = decryptValues(retained);

        // 2. 按字段顺序分别写入明文、密文和完整明文；没有值的字段不输出
        Map<String, String> plain = new LinkedHashMap<>();
        Map<String, String> encrypted = new LinkedHashMap<>();
        Map<String, String> values = new LinkedHashMap<>();
        for (String key : fieldKeys) {
            String value = StringUtils.trimToNull(input.get(key));
            if (!secretKeys.contains(key)) {
                if (value != null) {
                    plain.put(key, value);
                    values.put(key, value);
                }
            } else if (value != null) {
                values.put(key, value);
                if (encrypt) {
                    encrypted.put(key, encrypt(value));
                }
            } else if (retained.containsKey(key)) {
                values.put(key, retainedValues.get(key));
                encrypted.put(key, retained.get(key));
            }
        }
        return new SecretFormValues(plain, encrypted, values);
    }

    /**
     * 取得已生成的 AES 密钥
     *
     * @return {@link SecretKeySpec} 加解密密钥
     * @throws BizException 未配置主密钥
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private SecretKeySpec requireKey() {
        if (key == null) {
            throw BizException.i18n("common.secret.unavailable");
        }
        return key;
    }
}
