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

package cn.zclabs.panova.bootstrap;

import java.io.File;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Gradle 提供本次装配的实际源码目录，IDE 单独运行时读取本仓模块
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-19
 */
public final class ModuleSources {

    private ModuleSources() {
    }

    /**
     * 列出参与当前构建的目录
     *
     * @param extra 需要一起扫描的目录
     * @return {@link List} 当前装配的源码目录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    public static List<Path> roots(Path... extra) {
        String projects = System.getProperty("panova.test.projects",
            "../panova-boot-modules" + File.pathSeparator + "../panova-boot-plugins");
        return Stream.concat(Arrays.stream(projects.split(Pattern.quote(File.pathSeparator))).map(Path::of),
            Arrays.stream(extra)).toList();
    }
}
