#!/usr/bin/env bash
# 重新生成项目使用的本地 NexioUI 补丁产物（0.1.14-pexiov4）到 mavenLocal。
# 补丁见 docs/nexioui-0.1.14-pexiov4.patch，内容：
#   1) 无拖选状态时二级菜单锚点改用一级内容层相对坐标（保留 NexioUI 原有动画）；
#   2) BottomBar 支持 horizontalItems 横排页签（手机横屏底栏图标在左、文字在右）；
#   3) NexioNavStack / MainLayerTransition 支持 instantRoute 与 morphBackdropProgress（一镜到底自绘转场与下层形变背景）；
#   4) NavigationBack 读取 LocalNexioPredictiveBackEnabled，关闭预测性返回时退回普通 BackHandler。
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
patch="$root/docs/nexioui-0.1.14-pexiov4.patch"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

git clone --depth 1 --branch 0.1.14 https://github.com/HaoZai000/NexioUI.git "$work/NexioUI"
git -C "$work/NexioUI" apply --whitespace=nowarn "$patch"

cd "$work/NexioUI"
./gradlew :nexioui:publishToMavenLocal -Pnexioui.ios=false -Pnexioui.wasm=false --console=plain
echo "已发布 com.github.HaoZai000.NexioUI:nexioui:0.1.14-pexiov4 到 mavenLocal"
