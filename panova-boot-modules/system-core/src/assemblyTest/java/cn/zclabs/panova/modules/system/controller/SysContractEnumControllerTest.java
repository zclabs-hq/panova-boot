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

package cn.zclabs.panova.modules.system.controller;

import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.web.mvc.WebMvcInterceptorConfiguration;
import cn.zclabs.panova.modules.system.controller.vo.contract.SysContractEnumVO;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 枚举契约接口默认不注册，打开配置后按枚举键排序返回，数字字段输出数字、其余输出字符串，路径免登录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
class SysContractEnumControllerTest {

    /**
     * 只装配接口
     */
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withUserConfiguration(SysContractEnumController.class, CapabilityRegistry.class);

    @Test
    void controllerIsAbsentByDefault() {
        runner.run(context -> assertThat(context).doesNotHaveBean(SysContractEnumController.class));
        runner.withPropertyValues("panova.contract-enum.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(SysContractEnumController.class));
    }

    @Test
    void contractListsEnumsInStableShape() {
        runner.withPropertyValues("panova.contract-enum.enabled=true").run(context -> {
            List<SysContractEnumVO> contract = context.getBean(SysContractEnumController.class).list().data();

            assertThat(contract).extracting(SysContractEnumVO::getKey).isSorted();
            // 仅装配宿主时，即使测试类路径包含调度与销售实现，也不应导出它们的专用枚举
            assertThat(contract).extracting(SysContractEnumVO::getKey)
                .doesNotContain("job_route_strategy", "sales_order_status");
            SysContractEnumVO menuType = contract.stream()
                .filter(item -> item.getKey().equals("menu_type")).findFirst().orElseThrow();
            assertThat(JsonUtils.toJson(menuType)).isEqualTo("""
                {"dict":true,"items":[{"name":"DIRECTORY","value":0},{"name":"MENU","value":1},\
                {"name":"BUTTON","value":2}],"javaName":"MenuType","key":"menu_type","module":"system"}""");
            SysContractEnumVO scope = contract.stream()
                .filter(item -> item.getKey().equals("platform_role_filter")).findFirst().orElseThrow();
            assertThat(JsonUtils.toJson(scope.getItems())).isEqualTo(
                "[{\"name\":\"PLATFORM_USER\",\"value\":\"PLATFORM_USER\"},{\"name\":\"TENANT_USER\",\"value\":\"TENANT_USER\"}]");
        });
    }

    @Test
    void contractPathIsPublic() {
        String path = SysContractEnumController.class.getAnnotation(RequestMapping.class).value()[0];

        assertThat(WebMvcInterceptorConfiguration.CONTRACT_ENUM_PUBLIC_PATH_PATTERNS).containsExactly(path);
    }
}
