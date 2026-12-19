#!/usr/bin/env bash
# 重新生成项目使用的本地 NexioUI 补丁产物（0.1.11-pexiov2）到 mavenLocal。
# 补丁内容：下拉二级菜单展开不再下移 8dp、一级不再缩到 0.96、无拖选状态也按一级内容层坐标取锚点。
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
patch="$root/docs/nexioui-0.1.11-submenu-align.patch"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

git clone --depth 1 --branch 0.1.11 https://github.com/HaoZai000/NexioUI.git "$work/NexioUI"
git -C "$work/NexioUI" apply --whitespace=nowarn "$patch"

cd "$work/NexioUI"
./gradlew :nexioui:publishToMavenLocal -Pnexioui.ios=false -Pnexioui.wasm=false --console=plain
echo "已发布 com.github.HaoZai000.NexioUI:nexioui:0.1.11-pexiov2 到 mavenLocal"
