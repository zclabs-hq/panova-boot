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

package cn.zclabs.panova.infrastructure.security.captcha;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.security.SecurityProperties;
import org.altcha.altcha.v2.Altcha;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 登录前安全校验测试，使用 ALTCHA 库按服务端生成的参数计算验证结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@ExtendWith(MockitoExtension.class)
class PowChallengeManagerTest {

    /**
     * 测试使用的签名密钥
     */
    private static final String HMAC_KEY = "0123456789abcdef0123456789abcdef";

    /**
     * 测试使用的计数器上限，保证计算足够快
     */
    private static final int MAX_NUMBER = 1000;

    @Mock
    private RedisClient redisClient;

    /**
     * 被测对象
     */
    private PowChallengeManager manager;

    @BeforeEach
    void setUp() {
        lenient().when(redisClient.setIfAbsent(anyString(), eq(Chars.ONE), any(Duration.class))).thenReturn(true);
        manager = new PowChallengeManager(properties(HMAC_KEY), redisClient);
    }

    @Test
    void createdChallengeUsesSha256AndKeepsCounterInUpperHalf() throws Exception {
        PowChallenge challenge = manager.createChallenge(MAX_NUMBER, Duration.ofMinutes(5));
        Altcha.Solution solution = solve(challenge);

        assertEquals("SHA-256", challenge.parameters().algorithm());
        assertTrue(solution.counter() >= MAX_NUMBER / 2 && solution.counter() < MAX_NUMBER);
    }

    @Test
    void solvedChallengePassesOnceAndIsMarkedUsedBySaltDigest() throws Exception {
        PowChallenge challenge = manager.createChallenge(MAX_NUMBER, Duration.ofMinutes(5));

        assertTrue(manager.verify(payload(challenge, solve(challenge))));
        verify(redisClient).setIfAbsent(
            eq("panova:auth:pow-used:%s".formatted(HashUtils.sha256Hex(challenge.parameters().salt()))), eq(Chars.ONE), any(Duration.class));
    }

    @Test
    void replayedChallengeIsRejected() throws Exception {
        PowChallenge challenge = manager.createChallenge(MAX_NUMBER, Duration.ofMinutes(5));
        String payload = payload(challenge, solve(challenge));
        lenient().when(redisClient.setIfAbsent(anyString(), eq(Chars.ONE), any(Duration.class))).thenReturn(false);

        assertFalse(manager.verify(payload));
    }

    @Test
    void tamperedParametersAreRejected() throws Exception {
        PowChallenge challenge = manager.createChallenge(MAX_NUMBER, Duration.ofMinutes(5));
        Altcha.Solution solution = solve(challenge);
        PowChallenge.Parameters params = challenge.parameters();
        PowChallenge tampered = new PowChallenge(new PowChallenge.Parameters(params.algorithm(), params.nonce(), params.salt(),
            params.cost(), params.keyLength(), params.keyPrefix(), params.keySignature(), params.expiresAt() + 3600), challenge.signature());

        assertFalse(manager.verify(payload(tampered, solution)));
        verify(redisClient, never()).setIfAbsent(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void challengeSignedWithAnotherKeyIsRejected() throws Exception {
        PowChallengeManager other = new PowChallengeManager(properties("fedcba9876543210fedcba9876543210"), redisClient);
        PowChallenge challenge = other.createChallenge(MAX_NUMBER, Duration.ofMinutes(5));

        assertFalse(manager.verify(payload(challenge, solve(challenge))));
    }

    @Test
    void expiredChallengeIsRejected() throws Exception {
        PowChallenge challenge = manager.createChallenge(MAX_NUMBER, Duration.ofSeconds(-10));

        assertFalse(manager.verify(payload(challenge, solve(challenge))));
    }

    @Test
    void wrongAnswerIsRejected() throws Exception {
        PowChallenge challenge = manager.createChallenge(MAX_NUMBER, Duration.ofMinutes(5));
        Altcha.Solution solution = solve(challenge);
        String wrongKey = "00".repeat(solution.derivedKey().length() / 2);

        assertFalse(manager.verify(payload(challenge, new Altcha.Solution(solution.counter(), wrongKey, null))));
    }

    @Test
    void malformedOrOversizedPayloadIsRejected() {
        assertFalse(manager.verify(null));
        assertFalse(manager.verify("not-base64!"));
        assertFalse(manager.verify(Base64.getEncoder().encodeToString("{}".getBytes(StandardCharsets.UTF_8))));
        assertFalse(manager.verify("A".repeat(PowChallengeManager.MAX_PAYLOAD_LENGTH + 1)));
    }

    @Test
    void shortHmacKeyFailsFast() {
        SecurityProperties properties = properties("too-short");

        assertThrows(IllegalStateException.class, () -> new PowChallengeManager(properties, redisClient));
    }

    private static SecurityProperties properties(String hmacKey) {
        SecurityProperties properties = new SecurityProperties();
        properties.setCaptchaHmacKey(hmacKey);
        return properties;
    }

    private static Altcha.Challenge toAltcha(PowChallenge challenge) {
        PowChallenge.Parameters params = challenge.parameters();
        return new Altcha.Challenge(new Altcha.ChallengeParameters(params.algorithm(), params.nonce(), params.salt(),
            params.cost(), params.keyLength(), params.keyPrefix(), params.keySignature(), null, null, params.expiresAt(), null),
            challenge.signature());
    }

    private static Altcha.Solution solve(PowChallenge challenge) throws Exception {
        Altcha.Challenge altcha = toAltcha(challenge);
        return Altcha.solveChallenge(altcha, Altcha.kdf(altcha.parameters().algorithm()));
    }

    private static String payload(PowChallenge challenge, Altcha.Solution solution) {
        String json = "{\"challenge\":%s,\"solution\":{\"counter\":%d,\"derivedKey\":\"%s\"}}"
            .formatted(toAltcha(challenge).toJson(), solution.counter(), solution.derivedKey());
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
