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

package cn.zclabs.panova.modules.system.infrastructure.template;

import cn.zclabs.panova.common.exception.BizException;
import com.google.common.base.Splitter;
import org.apache.commons.lang3.StringUtils;

import java.util.regex.Pattern;

/**
 * 单据正文的排版规则，仅允许不加载外部资源的样式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
public final class TemplateStylesheet {

    /**
     * 单份模板的样式大小上限
     */
    private static final int MAX_LENGTH = 16384;

    /**
     * 注释不参与规则解析，也不写入 HTML 的 style 元素
     */
    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);

    /**
     * 逐条读取选择器和声明，禁止嵌套规则或 at 规则
     */
    private static final Pattern RULE = Pattern.compile("\\G([\\w\\s.#,:()&*+>~-]+)\\{([^{}]*)}");

    /**
     * 正文支持间距、字体、对齐、尺寸与表格边框，属性值不能引用外部资源
     */
    private static final Pattern DECLARATION = Pattern.compile(
        "(?i)(?:margin(?:-[a-z-]+)?|padding(?:-[a-z-]+)?|line-height|letter-spacing|word-spacing|"
            + "font-(?:size|weight|style|family)|color|background-color|text-(?:align|indent|decoration|transform)|"
            + "vertical-align|white-space|width|height|(?:min|max)-(?:width|height)|table-layout|"
            + "border(?:-(?:top|right|bottom|left))?(?:-(?:width|color|style|radius))?|border-(?:collapse|spacing)|break-(?:inside|after|before))"
            + "\\s*:[a-z0-9#.,%+*/()\\s-]+(?:!\\s*important)?");

    private TemplateStylesheet() {
    }

    /**
     * 校验用户填写的 CSS，返回可放入正文作用域的样式
     *
     * @param source 模板保存的原始样式，旧模板可为空
     * @return {@link String} 去掉注释后的样式
     * @throws BizException 声明不属于正文排版或规则不完整时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    static String validate(String source) {
        if (StringUtils.length(source) > MAX_LENGTH) {
            throw BizException.i18n("file.template.css.invalid");
        }
        String css = COMMENT.matcher(StringUtils.defaultString(source)).replaceAll(" ").strip();
        var rules = RULE.matcher(css);
        int end = 0;
        while (rules.find()) {
            if (rules.group(1).isBlank() || Splitter.on(';').trimResults().omitEmptyStrings()
                .splitToStream(rules.group(2)).anyMatch(part -> !DECLARATION.matcher(part).matches())) {
                throw BizException.i18n("file.template.css.invalid");
            }
            end = rules.end();
        }
        if (end != css.length()) {
            throw BizException.i18n("file.template.css.invalid");
        }
        return css;
    }
}
