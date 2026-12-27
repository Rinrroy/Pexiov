# Pexiov 的 Android 渲染模块

上游为 [SoftGlass 0.1.12](https://github.com/HaoZai000/SoftGlass/tree/6253dbca4ad9c1f1386711a8800e35ab0d35b912)，固定提交 `6253dbca4ad9c1f1386711a8800e35ab0d35b912`，许可证见 [LICENSE](LICENSE)。宿主通过 Gradle composite build 将直接和间接依赖统一到此模块，无需另行发布。

[pexiov1 补丁](../docs/softglass-0.1.12-pexiov1.patch) 是相对于上述提交的本地差异，已包含在此目录中：

- 仅构建 Android 目标，保留宿主的 SDK、依赖和构建配置。
- `DrawBackdrop.kt` 保留 `LocalGlassInTransit`。同页整体平移期间，背景和控件的相对位置及尺寸不变时跳过重复采样更新；退出转场后恢复窗口坐标跟踪。
- `Blur.kt` 直接使用原始模糊半径，`SoftGlassLiveShader.kt` 保留着色器初始化与坐标适配。没有启用运动降采样，上游兼容属性 `downsampleScale` 固定为 `1f`。

## 重放验证

从 Pexiov 仓库根目录运行以下 Git Bash 命令。验证只使用临时裸仓库的索引，不执行上游构建脚本，也不修改当前工作树。最后一条命令应无输出并返回 0。

```bash
set -e
tmp=$(mktemp -d)
git clone --bare --depth=1 --branch 0.1.12 https://github.com/HaoZai000/SoftGlass.git "$tmp/upstream.git"
base=6253dbca4ad9c1f1386711a8800e35ab0d35b912
upstream() { git -c core.autocrlf=false --git-dir="$tmp/upstream.git" --work-tree="$PWD/renderer" "$@"; }
test "$(upstream rev-parse HEAD)" = "$base"
upstream read-tree "$base"
upstream apply --cached --check docs/softglass-0.1.12-pexiov1.patch
upstream apply --cached docs/softglass-0.1.12-pexiov1.patch
upstream diff --exit-code -- .gitignore LICENSE build.gradle.kts settings.gradle.kts gradle.properties src/commonMain src/androidMain
```
