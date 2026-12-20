#!/usr/bin/env bash
# 重新生成项目使用的本地 NexioUI 补丁产物（0.1.11-pexiov4）到 mavenLocal。
# 补丁内容：
#   1) nexioui-0.1.11-submenu-align.patch：无拖选状态时二级菜单锚点改用一级内容层相对坐标（保留 NexioUI 原有动画）。
#   2) nexioui-0.1.11-searchbar.patch：移植 0.1.12 的 SearchBar / InputField（水滴取消键动效）与配套的
#      InteractiveHighlight / DragTransform 重载，SoftGlass 升到 0.1.10；并去掉收起时自动清空输入。
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
submenu_patch="$root/docs/nexioui-0.1.11-submenu-align.patch"
searchbar_patch="$root/docs/nexioui-0.1.11-searchbar.patch"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

git clone --depth 1 --branch 0.1.11 https://github.com/HaoZai000/NexioUI.git "$work/NexioUI"
git -C "$work/NexioUI" apply --whitespace=nowarn "$submenu_patch"
git -C "$work/NexioUI" apply --whitespace=nowarn "$searchbar_patch"

cd "$work/NexioUI"
./gradlew :nexioui:publishToMavenLocal -Pnexioui.ios=false -Pnexioui.wasm=false --console=plain
echo "已发布 com.github.HaoZai000.NexioUI:nexioui:0.1.11-pexiov4 到 mavenLocal"
