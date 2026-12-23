import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project

@Suppress("unused")
class VerifyNoDirectHutoolPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        project.tasks.register("verifyNoDirectHutoolDependency") {
            description = "校验子模块未直接声明 cn.hutool 依赖"
            group = "verification"

            doLast {
                val targetConfigurations = listOf(
                    "api", "implementation", "compileOnly", "runtimeOnly",
                    "testImplementation", "testRuntimeOnly", "annotationProcessor"
                )
                for (configurationName in targetConfigurations) {
                    val configuration = project.configurations.findByName(configurationName) ?: continue
                    for (dependency in configuration.dependencies) {
                        if (dependency.group == "cn.hutool") {
                            throw GradleException(
                                "模块 ${project.path} 在配置 ${configuration.name} 中声明了禁止依赖 " +
                                    "${dependency.group}:${dependency.name}. " +
                                    "Hutool 仅允许作为 Sa-Token JWT 传递依赖存在，禁止业务模块直接声明。"
                            )
                        }
                    }
                }
            }
        }
    }
}
