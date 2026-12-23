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

package cn.zclabs.panova;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Panova Boot 启动类
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@SpringBootApplication
@MapperScan(basePackages = "cn.zclabs.panova.modules.*.infrastructure.persistence.mapper", annotationClass = Mapper.class)
public class PanovaBootApplication {

    /**
     * 使用外部配置启动应用装配
     *
     * @param args 命令行启动参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    static void main(String[] args) {
        SpringApplication.run(PanovaBootApplication.class, args);
    }
}
