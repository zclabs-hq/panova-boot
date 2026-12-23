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

import cloud.tianai.captcha.application.ImageCaptchaApplication;
import cloud.tianai.captcha.application.TACBuilder;
import cloud.tianai.captcha.application.vo.ImageCaptchaVO;
import cloud.tianai.captcha.common.constant.CaptchaTypeConstant;
import cloud.tianai.captcha.common.response.ApiResponse;
import cloud.tianai.captcha.common.response.ApiResponseStatusConstant;
import cloud.tianai.captcha.generator.common.model.dto.GenerateParam;
import cloud.tianai.captcha.generator.common.model.dto.ParamKeyEnum;
import cloud.tianai.captcha.generator.impl.MultiImageCaptchaGenerator;
import cloud.tianai.captcha.generator.impl.StandardSliderImageCaptchaGenerator;
import cloud.tianai.captcha.resource.FontCache;
import cloud.tianai.captcha.resource.ImageCaptchaResourceManager;
import cloud.tianai.captcha.resource.ResourceProviders;
import cloud.tianai.captcha.resource.common.model.dto.Resource;
import cloud.tianai.captcha.resource.common.model.dto.ResourceMap;
import cloud.tianai.captcha.resource.impl.DefaultImageCaptchaResourceManager;
import cloud.tianai.captcha.resource.impl.LocalMemoryResourceStore;
import cloud.tianai.captcha.resource.impl.provider.ClassPathResourceProvider;
import cloud.tianai.captcha.resource.impl.provider.FileResourceProvider;
import cloud.tianai.captcha.resource.impl.provider.URLResourceProvider;
import cloud.tianai.captcha.validator.common.model.dto.MatchParam;
import cloud.tianai.captcha.validator.impl.BasicCaptchaTrackValidator;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.security.AuthRedisKeys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 生成并校验滑块、旋转、拼接和文字点选验证码，封装 tianai-captcha
 * 验证码在 Redis 中保存两分钟并一次性使用，资源仅从 classpath 读取
 * 拖动类校验位置及行为轨迹，文字点选仅校验点击顺序和位置，不启用本地预生成线程
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@Slf4j
@Component
public class BehaviorCaptchaManager {

    /**
     * 验证码数据的 Redis 键前缀，tianai 会在后面拼接 {@code :{captchaId}}
     */
    private static final String KEY_PREFIX = AuthRedisKeys.PREFIX + "captcha";

    /**
     * 验证码有效期，超时后提交返回 {@link BehaviorCaptchaVerifyResult#EXPIRED}
     */
    private static final Duration CAPTCHA_TTL = Duration.ofMinutes(2);

    /**
     * tianai 按类型配置有效期时，对所有类型生效的键名
     */
    private static final String DEFAULT_EXPIRE_KEY = "default";

    /**
     * 注册了资源、可以生成的验证码类型
     */
    private static final List<String> SUPPORTED_TYPES = List.of(
        // 滑块
        CaptchaTypeConstant.SLIDER,
        // 旋转
        CaptchaTypeConstant.ROTATE,
        // 拼接
        CaptchaTypeConstant.CONCAT,
        // 文字点选
        CaptchaTypeConstant.WORD_IMAGE_CLICK
    );

    /**
     * 背景图在 classpath 中的目录，图片放在启动模块的资源目录下；图片为 600×360 的 JPEG，启动时加载目录下全部 {@code .jpg}，增删图片不用改代码
     */
    private static final String BACKGROUND_DIR = "captcha/background/";

    /**
     * 扫描背景图的资源匹配模式
     */
    private static final String BACKGROUND_PATTERN = "classpath*:" + BACKGROUND_DIR + "*.jpg";

    /**
     * tianai 包内模板和字体的目录
     */
    private static final String TEMPLATE_DIR = "META-INF/cut-image/template/";

    /**
     * 滑块拼图模板，每个模板目录下有 {@code active.png}（拖动块）和 {@code fixed.png}（缺口）
     */
    private static final List<String> SLIDER_TEMPLATES = List.of("slider_1", "slider_2");

    /**
     * 旋转模板，目录结构与滑块模板相同：{@code active.png} 是圆形遮罩，{@code fixed.png} 是背景上的圆形缺口
     */
    private static final List<String> ROTATE_TEMPLATES = List.of("rotate_1");

    /**
     * 文字点选绘制汉字用的字体，tianai 包内自带的宋体
     */
    private static final String CLICK_FONT_PATH = TEMPLATE_DIR + "fonts/SIMSUN.TTC";

    /**
     * 模板图片路径：{@code {模板目录}{模板名}/{图片文件名}}
     */
    private static final String TEMPLATE_IMAGE_PATH = TEMPLATE_DIR + "%s/%s";

    /**
     * 模板中的活动图（拖动块或圆形遮罩）文件名
     */
    private static final String TEMPLATE_ACTIVE_FILE = "active.png";

    /**
     * 模板中的固定图（背景上的缺口）文件名
     */
    private static final String TEMPLATE_FIXED_FILE = "fixed.png";

    /**
     * 文字点选需要按顺序点击的字数，前端按这个数量收集点击
     */
    private static final int CLICK_CHECK_COUNT = 4;

    /**
     * 文字点选混在背景图里、不需要点击的干扰字数
     */
    private static final int CLICK_INTERFERENCE_COUNT = 2;

    /**
     * tianai 在拼接验证码的展示数据中记录错位线位置的键，值为错位线到背景图底边的距离（像素）
     */
    private static final String CONCAT_SPLIT_KEY = "randomY";

    /**
     * 装配好的 tianai 验证码应用
     */
    private final ImageCaptchaApplication captchaApplication;

    /**
     * 装配 tianai 验证码应用；找不到背景图、模板或字体时启动失败
     *
     * @param redisClient        Redis 操作工具，保存验证码数据
     * @param applicationContext 应用上下文，用于按通配符查找背景图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public BehaviorCaptchaManager(RedisClient redisClient, ApplicationContext applicationContext) {
        this.captchaApplication = TACBuilder.builder()
            .setCacheStore(new TianaiRedisCacheStore(redisClient))
            .setGenerator(new MultiImageCaptchaGenerator(createResourceManager(applicationContext)))
            .setValidator(new BasicCaptchaTrackValidator())
            .prefix(KEY_PREFIX)
            .expire(DEFAULT_EXPIRE_KEY, CAPTCHA_TTL.toMillis())
            .build();
    }

    /**
     * 生成一个验证码，正确位置保存在 Redis，返回给前端的只有图片和渲染参数
     *
     * @param captchaType 验证码类型，取值同 tianai 的 {@link CaptchaTypeConstant}，只支持 {@link #SUPPORTED_TYPES} 中的四种
     * @return {@link BehaviorCaptcha} 验证码图片和 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public BehaviorCaptcha generate(String captchaType) {
        // 1. 文字点选显式指定点击字数和干扰字数，前端按返回的字数收集点击
        GenerateParam param = new GenerateParam();
        param.setType(captchaType);
        boolean wordClick = CaptchaTypeConstant.WORD_IMAGE_CLICK.equals(captchaType);
        if (wordClick) {
            param.addParam(ParamKeyEnum.CLICK_CHECK_CLICK_COUNT, CLICK_CHECK_COUNT);
            param.addParam(ParamKeyEnum.CLICK_INTERFERENCE_COUNT, CLICK_INTERFERENCE_COUNT);
        }

        // 2. 按类型生成图片，tianai 同时把正确位置写入 Redis
        ApiResponse<ImageCaptchaVO> response = captchaApplication.generateCaptcha(param);
        ImageCaptchaVO captcha = response.getData();
        if (!response.isSuccess() || captcha == null) {
            throw new IllegalStateException("生成验证码失败: type=%s, code=%s".formatted(captchaType, response.getCode()));
        }

        // 3. 只返回图片、尺寸、ID 和前端渲染要用的参数，正确位置留在服务端
        Integer concatTopHeight = CaptchaTypeConstant.CONCAT.equals(captchaType) ? concatTopHeight(captcha) : null;
        Integer clickCount = wordClick ? CLICK_CHECK_COUNT : null;
        return CaptchaAssembler.INSTANCE.toBehaviorCaptcha(captcha, concatTopHeight, clickCount);
    }

    /**
     * 校验用户提交的轨迹；无论结果如何，该验证码都已作废
     *
     * @param captchaId 生成时返回的验证码 ID
     * @param track     拖动轨迹或点击记录
     * @return {@link BehaviorCaptchaVerifyResult} 校验结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public BehaviorCaptchaVerifyResult verify(String captchaId, BehaviorCaptchaTrack track) {
        // 1. tianai 先从 Redis 取出并删除正确位置，再按类型比对松开位置或点击位置，拖动类还要检查轨迹的行为特征
        MatchParam matchParam = new MatchParam(CaptchaAssembler.INSTANCE.toImageCaptchaTrack(track));
        ApiResponse<?> response;
        try {
            response = captchaApplication.matching(captchaId, matchParam);
        } catch (IllegalArgumentException ex) {
            // tianai 在轨迹参数不完整时直接抛异常，此时验证码已被取出删除，按未通过处理
            log.debug("验证码轨迹参数不完整", ex);
            return BehaviorCaptchaVerifyResult.FAILED;
        }

        // 2. 把 tianai 的响应码归为通过、过期（Redis 中已没有该验证码）和未通过三种结果
        if (response.isSuccess()) {
            return BehaviorCaptchaVerifyResult.PASSED;
        }
        if (Objects.equals(ApiResponseStatusConstant.EXPIRED.getCode(), response.getCode())) {
            return BehaviorCaptchaVerifyResult.EXPIRED;
        }
        log.debug("行为验证码未通过: code={}", response.getCode());
        return BehaviorCaptchaVerifyResult.FAILED;
    }

    /**
     * 算出拼接验证码被错开的上半部分高度
     * <p>
     * tianai 只在展示数据中给出错位线到底边的距离，前端要的是上半部分的高度，这里换算一次
     *
     * @param captcha tianai 生成的拼接验证码
     * @return {@code Integer} 上半部分高度（原图像素）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static Integer concatTopHeight(ImageCaptchaVO captcha) {
        if (!(captcha.getData() instanceof Map<?, ?> viewData) || !(viewData.get(CONCAT_SPLIT_KEY) instanceof Number splitY)) {
            throw new IllegalStateException("拼接验证码缺少错位线位置: id=%s".formatted(captcha.getId()));
        }
        return captcha.getBackgroundImageHeight() - splitY.intValue();
    }

    /**
     * 组装只读 classpath 的资源管理器，注册背景图、滑块和旋转模板以及点选字体
     *
     * @param applicationContext 应用上下文，用于按通配符查找背景图
     * @return {@link ImageCaptchaResourceManager} 资源管理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static ImageCaptchaResourceManager createResourceManager(ApplicationContext applicationContext) {
        // 1. 启动时扫描背景图目录，一张都没有时直接启动失败，不等到用户请求验证码才报错；四种类型共用同一组背景图
        LocalMemoryResourceStore resourceStore = new LocalMemoryResourceStore();
        List<String> backgrounds = listBackgroundPaths(applicationContext);
        for (String type : SUPPORTED_TYPES) {
            backgrounds.forEach(path -> resourceStore.addResource(type, new Resource(ClassPathResourceProvider.NAME, path)));
        }

        // 2. 滑块和旋转的模板都由活动图和固定图两张组成，拼接直接切分背景图，不需要模板
        SLIDER_TEMPLATES.forEach(template -> resourceStore.addTemplate(CaptchaTypeConstant.SLIDER, templateImages(template)));
        ROTATE_TEMPLATES.forEach(template -> resourceStore.addTemplate(CaptchaTypeConstant.ROTATE, templateImages(template)));

        // 3. 文字点选的字体在首次生成点选验证码时由 tianai 加载并缓存
        requireClassPathResource(CLICK_FONT_PATH);
        resourceStore.addResource(FontCache.FONT_TYPE, new Resource(ClassPathResourceProvider.NAME, CLICK_FONT_PATH));

        // 4. 资源提供者只保留 classpath，去掉 URL 和本地文件
        ResourceProviders resourceProviders = new ResourceProviders();
        resourceProviders.deleteResourceProviderByName(URLResourceProvider.NAME);
        resourceProviders.deleteResourceProviderByName(FileResourceProvider.NAME);
        log.info("行为验证码已加载背景图 {} 张、滑块模板 {} 个、旋转模板 {} 个", backgrounds.size(), SLIDER_TEMPLATES.size(),
            ROTATE_TEMPLATES.size());
        return new DefaultImageCaptchaResourceManager(resourceStore, resourceProviders);
    }

    /**
     * 扫描 classpath 中的背景图，按文件名排序后返回 tianai 使用的 classpath 路径
     *
     * @param applicationContext 应用上下文
     * @return {@link List} 背景图路径，如 {@code captcha/background/01.jpg}
     * @throws IllegalStateException 扫描失败或目录下没有背景图时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static List<String> listBackgroundPaths(ApplicationContext applicationContext) {
        org.springframework.core.io.Resource[] found;
        try {
            found = applicationContext.getResources(BACKGROUND_PATTERN);
        } catch (IOException ex) {
            throw new IllegalStateException("扫描行为验证码背景图失败: %s".formatted(BACKGROUND_PATTERN), ex);
        }

        List<String> paths = Arrays.stream(found)
            .map(org.springframework.core.io.Resource::getFilename)
            .filter(Objects::nonNull)
            .sorted()
            .map(BACKGROUND_DIR::concat)
            .toList();
        if (paths.isEmpty()) {
            throw new IllegalStateException("未找到行为验证码背景图: %s".formatted(BACKGROUND_PATTERN));
        }
        return paths;
    }

    /**
     * 组装 tianai 包内一个模板目录下的活动图和固定图
     *
     * @param template 模板目录名，如 {@code slider_1}
     * @return {@link ResourceMap} 模板图片
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static ResourceMap templateImages(String template) {
        String activePath = TEMPLATE_IMAGE_PATH.formatted(template, TEMPLATE_ACTIVE_FILE);
        String fixedPath = TEMPLATE_IMAGE_PATH.formatted(template, TEMPLATE_FIXED_FILE);
        requireClassPathResource(activePath);
        requireClassPathResource(fixedPath);
        ResourceMap templateImages = new ResourceMap(2);
        templateImages.put(StandardSliderImageCaptchaGenerator.TEMPLATE_ACTIVE_IMAGE_NAME,
            new Resource(ClassPathResourceProvider.NAME, activePath));
        templateImages.put(StandardSliderImageCaptchaGenerator.TEMPLATE_FIXED_IMAGE_NAME,
            new Resource(ClassPathResourceProvider.NAME, fixedPath));
        return templateImages;
    }

    /**
     * 确认 classpath 中存在该资源，缺失时启动失败
     *
     * @param path classpath 路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static void requireClassPathResource(String path) {
        if (BehaviorCaptchaManager.class.getClassLoader().getResource(path) == null) {
            throw new IllegalStateException("未找到行为验证码资源: %s".formatted(path));
        }
    }
}
