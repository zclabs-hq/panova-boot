rootProject.name = "panova-boot"

include("panova-boot-bootstrap")
include("panova-boot-common")
include("panova-boot-infrastructure")

// 客户直接放入源码目录。本机联调可另指定一个同构的扩展仓。
val roots = listOfNotNull(rootDir, providers.gradleProperty("panovaExtensions").orNull?.trim()?.takeIf { it.isNotEmpty() }?.let { file(it) })
for (root in roots) {
    require(root.isDirectory) { "扩展目录不存在 $root" }
    for (group in listOf("panova-boot-modules", "panova-boot-plugins", "panova-boot-demo")) {
        val groupDir = root.resolve(group)
        val dirs = groupDir.listFiles().orEmpty()
            .filter { it.isDirectory && it.resolve("build.gradle.kts").isFile }
            .sortedBy { it.name }
        if (dirs.isEmpty()) continue
        val groupPath = ":$group"
        if (findProject(groupPath) == null) {
            include(groupPath)
            if (!rootDir.resolve(group).isDirectory) {
                project(groupPath).projectDir = groupDir.canonicalFile
            }
        }
        dirs.forEach { dir ->
            val path = "$groupPath:${dir.name}"
            require(findProject(path) == null) { "重复模块 $path" }
            include(path)
            project(path).projectDir = dir.canonicalFile
        }
    }
}
