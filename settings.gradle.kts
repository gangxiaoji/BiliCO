pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // COUI 17：优先本机 ../coui/build/repository/local（兼容 git worktree 的 ../../coui/build/repository/local），
        // 外部环境或指定 -Pcoui.useRemote=true 时自动回退到 Costben/coui17 的 maven-repo 孤儿分支。
        val localCouiRepo = listOfNotNull(
            rootDir.parentFile?.resolve("coui/build/repository/local"),
            rootDir.parentFile?.parentFile?.resolve("coui/build/repository/local"),
        ).firstOrNull { it.isDirectory }
        val forceRemoteCoui = providers.gradleProperty("coui.useRemote").orNull.equals("true", ignoreCase = true)
        exclusiveContent {
            forRepository {
                maven {
                    if (localCouiRepo != null && !forceRemoteCoui) {
                        name = "localCouiRepo"
                        url = uri(localCouiRepo)
                    } else {
                        name = "coui17MavenRepo"
                        url = uri("https://raw.githubusercontent.com/Costben/coui17/maven-repo/coui-repo")
                    }
                }
            }
            filter {
                includeGroup("io.github.costben.coui17")
            }
        }
    }
}

rootProject.name = "BiliCO"
include(":shared")
include(":app")
