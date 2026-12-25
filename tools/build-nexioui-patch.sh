#!/usr/bin/env bash
# 重新生成项目使用的本地 NexioUI 补丁产物（0.2.2-pexiov1）到 mavenLocal。
# 补丁见 docs/nexioui-0.2.2-pexiov1.patch，内容：
#   无拖选状态时二级菜单锚点改用一级内容层相对坐标（保留 NexioUI 原有动画）。
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
patch="$root/docs/nexioui-0.2.2-pexiov1.patch"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

git clone --depth 1 --branch 0.2.2 https://github.com/HaoZai000/NexioUI.git "$work/NexioUI"
git -C "$work/NexioUI" apply --whitespace=nowarn "$patch"

cd "$work/NexioUI"
unset http_proxy https_proxy HTTP_PROXY HTTPS_PROXY all_proxy ALL_PROXY
./gradlew :nexioui:publishToMavenLocal -Pnexioui.ios=false -Pnexioui.wasm=false --console=plain
echo "已发布 com.github.HaoZai000.NexioUI:nexioui:0.2.2-pexiov1 到 mavenLocal"
