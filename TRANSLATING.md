# 翻译（i18n）说明 / Translating

界面文案全部在 `app/src/main/res/values*/strings.xml`（Android string resource），译文通过 **Weblate 托管版**（hosted.weblate.org）协作维护。

## 目录

| 文件 | 语言 |
| --- | --- |
| `app/src/main/res/values/strings.xml` | 英文（源语言） |
| `app/src/main/res/values-b+zh+Hans/strings.xml` | 简体中文 |
| `app/src/main/res/values-b+zh+Hant/strings.xml` | 繁体中文 |
| `app/src/main/res/values-ja/strings.xml` | 日语 |

`values*/changelog.xml`（应用内更新日志）暂时只随版本手写，不交给 Weblate。

## 在 hosted.weblate.org 新建组件

1. 用 GitHub 账号登录 <https://hosted.weblate.org/>，新建项目（开源 / AGPL 许可可选择免费托管方案）。
2. 新建组件，选 **From version control**：
   - Repository URL：`https://github.com/Rinrroy/Pexiov.git`
   - Branch：`main`
   - File format：**Android String Resource**
   - File mask：`app/src/main/res/values-*/strings.xml`
   - Monolingual base language file：`app/src/main/res/values/strings.xml`
   - Source language：**English**
3. 在 Weblate → 项目 → Settings 里配置 GitHub 集成（Weblate GitHub App 或只读/推送 token），并把「Translation commit style」设为 `Push` 或 `Pull request`（PR 模式会让每次翻译通过 PR 回到 main，CI 会跑约定检查、ktlint 与单测）。
4. 在 Weblate 里把要参与翻译的同事加进项目 ``Translate`` / ``Review`` 团队即可；他们不需要 GitHub 权限。

## 约定

- 新增文案时先写英文（`values/strings.xml`），再补其余三语；Weblate 同步后新 key 会作为未翻译条目出现。
- 这些 key 有意不翻译（各语言保持与英文一致即可）：`app_name`、`language_english`、`language_japanese`、`language_simplified_chinese`、`language_traditional_chinese`、`million_unit`。
- 文案里保留 `%1$s` / `%d` 这类格式占位符顺序，必要时在译文里调整 `%1$s` 的编号；字符串文案里用 `’` 或转义 `\'`，不要直接写裸单引号。
- 合并翻译 PR 前跑一次：`bash tools/check_rules.sh`、`./gradlew :app:ktlintCheck :app:testDebugUnitTest`。

## 已建好的 Weblate 项目

- 项目：<https://hosted.weblate.org/projects/pexiov/>（许可 AGPL-3.0-only）
- 组件「界面文案」：<https://hosted.weblate.org/projects/pexiov/strings/>，已识别英文（源）、简体中文、繁体中文、日语，文件掩码 `app/src/main/res/values-*/strings.xml`
- 仓库访问走 **Weblate GitHub App**（只授权了 `Rinrroy/Pexiov`），Weblate 的译文改动会自动开 PR 回 main
- 已完成：创建项目/组件、GitHub App 授权与迁移、请求 Libre 免费托管（审核中，试用期到 2027-01-11）
- 待办：协作者在 hosted.weblate.org 用 GitHub 登录后，由主人邀请进项目团队（Translate / Review），URL 里找 *Manage users* 或在项目「操作 → 用户」添加
