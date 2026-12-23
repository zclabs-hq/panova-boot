import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency

@Suppress("unused")
class VerifyModuleConventionsPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        project.tasks.register("verifyModuleConventions") {
            description = "校验测试集中位置、测试依赖隔离及业务核心模块间不直接依赖"
            group = "verification"

            doLast {
                if (project.path != ":panova-boot-bootstrap") {
                    val testDir = project.file("src/test")
                    if (testDir.exists() && testDir.walkTopDown().any { it.isFile }) {
                        throw GradleException(
                            "模块 ${project.path} 存在 src/test 文件，全仓测试统一集中在 :panova-boot-bootstrap"
                        )
                    }
                    for (configName in listOf("testImplementation", "testRuntimeOnly", "testCompileOnly")) {
                        val config = project.configurations.findByName(configName) ?: continue
                        if (config.dependencies.isNotEmpty()) {
                            throw GradleException(
                                "模块 ${project.path} 在 $configName 声明了测试依赖，测试依赖统一集中在 :panova-boot-bootstrap"
                            )
                        }
                    }
                }

                if (project.path.startsWith(":panova-boot-modules:") && project.name.endsWith("-core")) {
                    for (configName in listOf("api", "implementation", "compileOnly", "runtimeOnly", "provided")) {
                        val config = project.configurations.findByName(configName) ?: continue
                        for (dep in config.dependencies) {
                            if (dep is ProjectDependency && dep.path.startsWith(":panova-boot-modules:")
                                && dep.path.endsWith("-core") && dep.path != project.path
                            ) {
                                throw GradleException(
                                    "业务核心模块 ${project.path} 在 $configName 中直接依赖 ${dep.path}，跨模块只允许依赖 *-api"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
