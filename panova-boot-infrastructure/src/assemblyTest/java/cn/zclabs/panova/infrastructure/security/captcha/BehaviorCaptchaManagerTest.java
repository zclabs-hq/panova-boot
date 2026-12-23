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
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.GenericApplicationContext;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

/**
 * 行为验证码生成与校验测试：使用真实的 tianai 生成图片，Redis 用内存 Map 代替
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@ExtendWith(MockitoExtension.class)
class BehaviorCaptchaManagerTest {

    /**
     * 模拟前端渲染的背景图宽度，是原图宽度的一半
     */
    private static final int RENDER_WIDTH = 300;

    /**
     * 模拟前端渲染的背景图高度
     */
    private static final int RENDER_HEIGHT = 180;

    @Mock
    private RedisClient redisClient;

    /**
     * 代替 Redis 的内存存储
     */
    private final Map<String, String> store = new HashMap<>();

    /**
     * 被测对象
     */
    private BehaviorCaptchaManager manager;

    @BeforeEach
    void setUp() {
        lenient().doAnswer(invocation -> store.put(invocation.getArgument(0), invocation.getArgument(1)))
            .when(redisClient).set(anyString(), anyString(), any(Duration.class));
        lenient().when(redisClient.getAndDelete(anyString())).thenAnswer(invocation -> store.remove(invocation.<String>getArgument(0)));
        manager = new BehaviorCaptchaManager(redisClient, new GenericApplicationContext());
    }

    @Test
    void generatedSliderReturnsImagesAndKeepsAnswerInRedis() {
        BehaviorCaptcha captcha = manager.generate("SLIDER");

        assertTrue(captcha.id().startsWith("SLIDER_"));
        assertTrue(captcha.backgroundImage().startsWith("data:image/jpeg;base64,"));
        assertTrue(captcha.templateImage().startsWith("data:image/png;base64,"));
        assertEquals(600, captcha.backgroundImageWidth());
        assertEquals(360, captcha.templateImageHeight());
        assertNull(captcha.concatTopHeight());
        assertNull(captcha.clickCount());
        assertTrue(store.containsKey("panova:auth:captcha:" + captcha.id()));
    }

    @Test
    void generatedConcatReturnsTopHeightWithinBackground() {
        BehaviorCaptcha captcha = manager.generate("CONCAT");

        assertNotNull(captcha.concatTopHeight());
        assertTrue(captcha.concatTopHeight() > 0 && captcha.concatTopHeight() < captcha.backgroundImageHeight());
        assertNull(captcha.clickCount());
    }

    @Test
    void generatedWordClickReturnsTipImageAndClickCount() {
        BehaviorCaptcha captcha = manager.generate("WORD_IMAGE_CLICK");

        assertTrue(captcha.templateImage().startsWith("data:image/png;base64,"));
        assertEquals(4, captcha.clickCount());
        assertEquals(4, answerPoints(captcha).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"SLIDER", "ROTATE", "CONCAT"})
    void humanLikeDragToCorrectPositionPassesOnlyOnce(String type) {
        BehaviorCaptcha captcha = manager.generate(type);
        BehaviorCaptchaTrack track = humanTrack(answerOffset(captcha));

        assertEquals(BehaviorCaptchaVerifyResult.PASSED, manager.verify(captcha.id(), track));
        assertEquals(BehaviorCaptchaVerifyResult.EXPIRED, manager.verify(captcha.id(), track));
    }

    @Test
    void wrongPositionFailsAndConsumesCaptcha() {
        BehaviorCaptcha captcha = manager.generate("SLIDER");
        float offset = answerOffset(captcha);
        float wrongOffset = offset > RENDER_WIDTH / 2f ? 20f : RENDER_WIDTH - 20f;

        assertEquals(BehaviorCaptchaVerifyResult.FAILED, manager.verify(captcha.id(), humanTrack(wrongOffset)));
        assertEquals(BehaviorCaptchaVerifyResult.EXPIRED, manager.verify(captcha.id(), humanTrack(offset)));
    }

    @Test
    void scriptedTrackFailsEvenAtCorrectPosition() {
        BehaviorCaptcha captcha = manager.generate("SLIDER");
        float offset = answerOffset(captcha);
        BehaviorCaptchaTrack scripted = new BehaviorCaptchaTrack(RENDER_WIDTH, RENDER_HEIGHT, 1000L, 1100L,
            List.of(new BehaviorCaptchaTrack.Point(0, 0, 0, "DOWN"), new BehaviorCaptchaTrack.Point(offset, 0, 100, "UP")));

        assertEquals(BehaviorCaptchaVerifyResult.FAILED, manager.verify(captcha.id(), scripted));
    }

    @Test
    void clickingWordsInOrderPassesOnlyOnce() {
        BehaviorCaptcha captcha = manager.generate("WORD_IMAGE_CLICK");
        BehaviorCaptchaTrack track = clickTrack(answerPoints(captcha));

        assertEquals(BehaviorCaptchaVerifyResult.PASSED, manager.verify(captcha.id(), track));
        assertEquals(BehaviorCaptchaVerifyResult.EXPIRED, manager.verify(captcha.id(), track));
    }

    @Test
    void clickingWordsOutOfOrderFails() {
        BehaviorCaptcha captcha = manager.generate("WORD_IMAGE_CLICK");
        List<float[]> reversed = new ArrayList<>(answerPoints(captcha)).reversed();

        assertEquals(BehaviorCaptchaVerifyResult.FAILED, manager.verify(captcha.id(), clickTrack(reversed)));
    }

    @Test
    void unknownCaptchaIdIsExpired() {
        assertEquals(BehaviorCaptchaVerifyResult.EXPIRED, manager.verify("SLIDER_missing", humanTrack(100f)));
    }

    /**
     * 读出 Redis 中保存的正确比例；拖动类是一个横向比例，点选是按顺序排列的多组 {@code x,y} 比例
     *
     * @param captcha 已生成的验证码
     * @return {@code String} tianai 保存的比例原文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private String answerPercentage(BehaviorCaptcha captcha) {
        Map<String, String> validData = JsonUtils.toStringMap(store.get("panova:auth:captcha:" + captcha.id()));
        return validData.get("percentage");
    }

    /**
     * 从 Redis 中保存的正确比例算出渲染尺寸下应拖动的距离
     *
     * @param captcha 已生成的拖动类验证码
     * @return {@code float} 应拖动的横向距离（像素）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private float answerOffset(BehaviorCaptcha captcha) {
        return Float.parseFloat(answerPercentage(captcha)) * RENDER_WIDTH;
    }

    /**
     * 从 Redis 中保存的正确比例算出渲染尺寸下每个字的中心点，顺序与提示一致
     *
     * @param captcha 已生成的文字点选验证码
     * @return {@link List} 每个字的中心点 {@code [x, y]}（像素）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private List<float[]> answerPoints(BehaviorCaptcha captcha) {
        return Arrays.stream(answerPercentage(captcha).split(Chars.SEMICOLON))
            .map(pair -> pair.split(Chars.COMMA))
            .map(xy -> new float[]{Float.parseFloat(xy[0]) * RENDER_WIDTH, Float.parseFloat(xy[1]) * RENDER_HEIGHT})
            .toList();
    }

    /**
     * 构造一条像真人的轨迹：先快后慢，纵向有轻微抖动，总耗时约 1.2 秒
     *
     * @param offset 最终的横向位移
     * @return {@link BehaviorCaptchaTrack} 拖动轨迹
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static BehaviorCaptchaTrack humanTrack(float offset) {
        int steps = 40;
        List<BehaviorCaptchaTrack.Point> points = new ArrayList<>(steps + 1);
        points.add(new BehaviorCaptchaTrack.Point(0, 0, 0, "DOWN"));
        for (int i = 1; i <= steps; i++) {
            double progress = 1 - Math.pow(1 - (double) i / steps, 3);
            String type = i == steps ? "UP" : "MOVE";
            points.add(new BehaviorCaptchaTrack.Point((float) (offset * progress), i % 3 == 0 ? 1 : 0, i * 30f, type));
        }
        return new BehaviorCaptchaTrack(RENDER_WIDTH, RENDER_HEIGHT, 1000L, 1000L + steps * 30L, points);
    }

    /**
     * 按给定顺序依次点击，每次间隔 600 毫秒
     *
     * @param targets 依次点击的位置 {@code [x, y]}（像素）
     * @return {@link BehaviorCaptchaTrack} 点击记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static BehaviorCaptchaTrack clickTrack(List<float[]> targets) {
        List<BehaviorCaptchaTrack.Point> points = new ArrayList<>(targets.size());
        for (int i = 0; i < targets.size(); i++) {
            points.add(new BehaviorCaptchaTrack.Point(targets.get(i)[0], targets.get(i)[1], i * 600f, "CLICK"));
        }
        return new BehaviorCaptchaTrack(RENDER_WIDTH, RENDER_HEIGHT, 1000L, 1000L + (targets.size() - 1) * 600L, points);
    }
}
