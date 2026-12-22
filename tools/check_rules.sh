#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────
# 工程约定自检脚本
#
# 依据：App制作规范要点 01-工程规范_开发者优化思维.md
# 「显式约定要能被验证，否则只是更正式的口头约定」。
#
# 只报告违规并给退出码，不做自动修复。本地与 CI 共用。
# 用法：  bash tools/check_rules.sh
# 退出码：0 = 全部通过；1 = 有违规
# ─────────────────────────────────────────────────────────────
set -uo pipefail

cd "$(dirname "$0")/.." || exit 1

SRC="app/src/main/java"
FAIL=0

red()  { printf '\033[31m%s\033[0m\n' "$1"; }
grn()  { printf '\033[32m%s\033[0m\n' "$1"; }
dim()  { printf '\033[2m%s\033[0m\n' "$1"; }

section() { printf '\n── %s ──\n' "$1"; }

# ── 规则 1：prefs 文件名与键名只能出现在 PrefsKeys.kt 里 ────────────────
section "规则 1 · prefs 文件名与键名唯一出处（PrefsKeys）"
HITS=$(grep -rnE '(getSharedPreferences|getString|getBoolean|getInt|getLong|putString|putBoolean|putInt|putLong)\(\s*"' "$SRC" --include=*.kt 2>/dev/null \
    | grep -v "data/PrefsKeys\.kt:" \
    | grep -vE ':[0-9]+:[[:space:]]*(//|\*)' || true)
if [ -n "$HITS" ]; then
    red "  ✗ 发现直接写死的 prefs 文件名 / 键名（应改用 PrefsKeys.*）："
    echo "$HITS" | sed 's/^/      /'
    FAIL=1
else
    grn "  ✓ 没有直接写死的 prefs 文件名 / 键名"
fi

# ── 规则 2：OkHttpClient 只能由 AppHttp 统一提供 ──────────────────────
# 多实例会各自维护独立连接池与 Dispatcher 线程池，丢掉 HTTP/2 与 TLS 复用。
section "规则 2 · OkHttpClient 唯一出处（AppHttp）"
HTTP_HITS=$(grep -rnE "OkHttpClient(\.Builder)?\(\)" "$SRC" --include=*.kt 2>/dev/null \
    | grep -v "data/AppHttp\.kt:" \
    | grep -vE ':[0-9]+:[[:space:]]*(//|\*)' || true)
if [ -n "$HTTP_HITS" ]; then
    red "  ✗ 发现直接新建 OkHttpClient（应改用 AppHttp.client / AppHttp.newBuilder()）："
    echo "$HTTP_HITS" | sed 's/^/      /'
    FAIL=1
else
    grn "  ✓ 所有网络客户端均复用 AppHttp"
fi

# ── 规则 3：Gson 只能由 AppJson 统一提供 ────────────────────────────────
# Gson 线程安全且内部缓存反射 TypeAdapter，重复构造会丢失缓存并增加 GC。
section "规则 3 · Gson 唯一出处（AppJson）"
GSON_HITS=$(grep -rnE "\bGson\(\)|\bGsonBuilder\(\)" "$SRC" --include=*.kt 2>/dev/null \
    | grep -v "data/AppJson\.kt:" \
    | grep -vE ':[0-9]+:[[:space:]]*(//|\*)' || true)
if [ -n "$GSON_HITS" ]; then
    red "  ✗ 发现直接新建 Gson（应改用 AppJson.gson）："
    echo "$GSON_HITS" | sed 's/^/      /'
    FAIL=1
else
    grn "  ✓ 所有序列化均复用 AppJson"
fi

# ── 规则 4：格式约定文件存在且未被清空 ─────────────────────────────────
# .editorconfig 管编辑器与 ktlint 规则集；.gitattributes 管 Git 检出行为 ——
# 本机 core.autocrlf = true，缺了 .gitattributes，shell 脚本会被检出成 CRLF，
# CI 上直接报 $'\r': command not found。
section "规则 4 · 格式约定文件存在（.editorconfig / .gitattributes / ktlint 配置）"
if [ -s .editorconfig ] && grep -q 'ktlint_code_style' .editorconfig; then
    grn "  ✓ .editorconfig 存在且带 ktlint 规则集（$(wc -l < .editorconfig) 行）"
else
    red "  ✗ .editorconfig 缺失、为空或缺少 ktlint_code_style"
    FAIL=1
fi
if [ -s .gitattributes ]; then
    grn "  ✓ .gitattributes 存在（$(wc -l < .gitattributes) 行）"
else
    red "  ✗ .gitattributes 缺失或为空（shell 脚本会被检出成 CRLF）"
    FAIL=1
fi
if grep -q 'alias(libs.plugins.ktlint)' app/build.gradle.kts 2>/dev/null; then
    grn "  ✓ app 模块已启用 ktlint 插件"
else
    red "  ✗ app/build.gradle.kts 没有启用 ktlint 插件（L1-3 被撤销了）"
    FAIL=1
fi

# ── 规则 5：玻璃控件不得写进采样子树 ──────────────────────────────────
# DetailPageBackdrop 的 content 会被 layerBackdrop 录进采样层；在里面放 NexioUI
# 玻璃控件会让它采到自己，RenderThread prepareTreeImpl 递归到栈溢出 SIGSEGV。
# 检查逻辑见 tools/check_glass_in_backdrop.py（小说页复制按钮踩过这个坑）。
section "规则 5 · 玻璃控件不得写进采样子树（DetailPageBackdrop content）"
if GLASS_HITS=$(python3 tools/check_glass_in_backdrop.py); then
    grn "  ✓ 采样层内容区没有玻璃控件"
else
    red "  ✗ 采样层内容区里出现了玻璃控件（会 RenderThread 递归崩溃）："
    echo "$GLASS_HITS" | sed 's/^/      /'
    FAIL=1
fi

# ── 规则 6：玻璃弹窗必须挂在页面自己的 popupHost 上 ────────────────────
# NexioNavStack 里的页面不在主页 Scaffold 的子树里，没有 popupHost 时 OverlayDialog 会就地画进
# DetailPageBackdrop 的采样子树，玻璃采到自己 → RenderThread 递归崩溃（SIGSEGV）。
section "规则 6 · NexioSubPage 页里的弹窗要有 popupHost"
POPUP_HITS=""
for f in "$SRC"/com/nexio/pixiv/ui/screens/*.kt; do
    if grep -q "NexioSubPage(" "$f" && grep -q "OverlayDialog(" "$f" && ! grep -q "popupHost" "$f"; then
        POPUP_HITS="$POPUP_HITS      ${f#"$SRC"/}: 用了 NexioSubPage + OverlayDialog 却没有 popupHost"$'\n'
    fi
done
if [ -n "$POPUP_HITS" ]; then
    red "  ✗ 找到就地绘制在采样层里的玻璃弹窗（应套 Scaffold(popupHost = { NexioPopupHost() }) 并设 renderInRootScaffold = false）："
    printf '%s' "$POPUP_HITS"
    FAIL=1
else
    grn "  ✓ 二级页弹窗都挂在页面自己的 popupHost 上"
fi

# ── 规则 7：凭据不入库（local.properties 必须被忽略，受控文件里不得出现凭据值）──
# PixShaft 开发者平台凭据只放在被 .gitignore 的 local.properties 或环境变量里；
# release APK 会公开上传到 GitHub Releases，所以 release buildType 也不能内嵌它。
section "规则 7 · 凭据不入库（local.properties 与 PIXSHAFT 凭据）"
CRED_FAIL=0
if grep -qx 'local.properties' .gitignore; then
    grn "  ✓ local.properties 已在 .gitignore"
else
    red "  ✗ .gitignore 缺少 local.properties"
    CRED_FAIL=1
fi
if git ls-files --error-unmatch local.properties >\/dev\/null 2>&1; then
    red "  ✗ local.properties 被 Git 跟踪了，请立刻 git rm --cached 并轮换凭据"
    CRED_FAIL=1
fi
if [ -f local.properties ]; then
    while IFS='=' read -r key value; do
        case "$key" in
            PIXSHAFT_CLIENT_ID|PIXSHAFT_CLIENT_SECRET)
                value="${value%%$'\r'}"
                if [ -n "$value" ] && git grep -qF -- "$value" -- . ':!local.properties' 2>\/dev\/null; then
                    red "  ✗ 受控文件里出现了 $key 的值（凭据泄露）"
                    CRED_FAIL=1
                fi
                ;;
        esac
    done < local.properties
fi
if [ "$CRED_FAIL" -eq 0 ]; then
    grn "  ✓ 受控文件里没有 PixShaft 凭据值"
else
    FAIL=1
fi

printf '\n'
if [ "$FAIL" -eq 0 ]; then
    grn "全部规则通过。"
else
    red "存在违规，见上方 ✗ 项。"
fi
exit "$FAIL"
