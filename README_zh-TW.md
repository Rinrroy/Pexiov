<p align="center">
  <img src="docs/logo.png" width="128" alt="Pexiov logo">
</p>

<h1 align="center">Pexiov</h1>

<p align="center"><b>非官方 Android pixiv 用戶端 · 液態玻璃介面 · 插畫、漫畫與小說一站式閱讀</b></p>

<p align="center">
  <a href="https://github.com/Rinrroy/Pexiov/releases/latest"><img src="https://img.shields.io/github/v/release/Rinrroy/Pexiov?label=version&color=blue&cacheSeconds=60" alt="version"></a>
  <a href="https://github.com/Rinrroy/Pexiov"><img src="https://img.shields.io/badge/platform-Android%2013%2B-3DDC84" alt="platform"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blue" alt="license"></a>
  <a href="https://github.com/Rinrroy/Pexiov/releases/latest"><img src="https://img.shields.io/github/release-date/Rinrroy/Pexiov?label=updated&cacheSeconds=60" alt="updated"></a>
  <a href="https://github.com/Rinrroy/Pexiov/releases"><img src="https://img.shields.io/github/downloads/Rinrroy/Pexiov/total?cacheSeconds=60" alt="downloads"></a>
  <a href="https://github.com/Rinrroy/Pexiov/stargazers"><img src="https://img.shields.io/github/stars/Rinrroy/Pexiov?cacheSeconds=60" alt="stars"></a>
</p>

<p align="center">
  <a href="https://github.com/Rinrroy/Pexiov/releases/download/v1.6.137/Pexiov-1.6.137.apk"><b>⬇️ 下載 Pexiov-1.6.137.apk</b></a>
  &nbsp;·&nbsp; Android 13+
  &nbsp;·&nbsp; <a href="https://github.com/Rinrroy/Pexiov/releases/tag/v1.6.137">更新說明與 SHA-256</a>
</p>

<p align="center">
  <a href="README.md">简体中文</a> ｜ <a href="README_en.md">English</a> ｜ <b>繁體中文</b> ｜ <a href="README_ja.md">日本語</a>
</p>

---

Pexiov 是非官方 Android pixiv 用戶端，以 Kotlin + Jetpack Compose 編寫，介面基於 [NexioUI](https://github.com/HaoZai000/NexioUI) 與 [SoftGlass](https://github.com/HaoZai000/SoftGlass) 液態玻璃，支援瀏覽插畫、播放動圖、追蹤漫畫與小說系列。

### 亮點

- **液態玻璃介面**：液態玻璃底欄、漸進模糊頂欄、一鏡到底轉場與預測性返回，四檔材質與桌布取色，五個主頁各自保存頂欄狀態。
- **推薦、排行與搜尋**：個人化推薦與 pixivision 原生特輯，日 / 週 / 月 / 原創排行與 PixShaft 特色榜，作品、繪師、小說搜尋，標籤組合、線上聯想與排序篩選。
- **星標與收藏**：輕點星標先存本機並同步 pixiv 收藏，長按改公開 / 私密與標籤，點按收藏按鈕的動作也能自訂。
- **閱讀體驗**：大圖縮放、動圖原幀播放、漫畫左右翻頁或連續直讀、1–5 欄瀑布流與行距調整。
- **追蹤與留言區**：系列追蹤、pixiv 雲端追蹤、關注者「插畫·漫畫 / 小說」分段；詳情頁直接看留言，還能發留言、回覆、表情貼圖並刪自己的留言。
- **AI 翻譯**：小說雙語對照與中斷續譯；漫畫對白辨識後原位嵌字回氣泡，支援橫排、直排、連體與異形氣泡。
- **FANBOX 原生頁面**：App 內瀏覽 FANBOX 推薦與關注流、搜尋、創作者方案與投稿詳情，並翻譯投稿正文。
- **網路與隱私**：免代理直連（ECH）在系統 VPN / 代理下自動讓路；匿名使用統計可單獨關閉；API 金鑰與權杖於本機加密保存。

### 社群移植

- iOS：[Akina114/Pexiov-iOS](https://github.com/Akina114/Pexiov-iOS)（SwiftUI 重寫，獨立倉庫，提供未簽署 IPA）
- HarmonyOS NEXT：[trusts3596-create/Pexiov-ohos](https://github.com/trusts3596-create/Pexiov-ohos)（ArkTS / ArkUI 原生重構，HAP 偵錯包）
- Windows：[Linglu233/Pexiov-Windows](https://github.com/Linglu233/Pexiov-Windows)（Electron 桌面復刻，可攜版）

> 本專案與 pixiv 官方無關。資料取自 pixiv 公開網頁介面與 app-api。請遵守 pixiv 服務條款並控制請求頻率。

## 登入

網頁授權仍使用系統 WebView。若登入頁面無法開啟，可在「我的」選擇「使用 Refresh Token 登入」。請只使用自己的權杖，切勿分享。登入頁載入完成前會顯示與主題一致的底色與進度指示，進入或返回時不會閃白。登入頁載入失敗或逾時會顯示提示，可直接重試，或改用 Refresh Token 登入。

## 介面預覽（部分截圖來自舊版）

<table>
  <tr>
    <td><img src="docs/screenshots/detail-live.webp" width="200" alt="作品詳情"></td>
    <td><img src="docs/screenshots/feed.webp" width="200" alt="動態 · 關注"></td>
    <td><img src="docs/screenshots/novel-reader.webp" width="200" alt="小說閱讀器"></td>
    <td><img src="docs/screenshots/manga-a.webp" width="200" alt="漫畫翻譯"></td>
    <td><img src="docs/screenshots/home.webp" width="200" alt="推薦"></td>
  </tr>
  <tr>
    <td align="center">作品詳情</td>
    <td align="center">動態 · 關注</td>
    <td align="center">小說閱讀器</td>
    <td align="center">漫畫對白翻譯</td>
    <td align="center">推薦</td>
  </tr>
</table>

<table>
  <tr>
    <td><img src="docs/screenshots/recommend.webp" width="200" alt="推薦"></td>
    <td><img src="docs/screenshots/ranking.webp" width="200" alt="排行"></td>
    <td><img src="docs/screenshots/favorites.webp" width="200" alt="星標"></td>
    <td><img src="docs/screenshots/profile.webp" width="200" alt="我的"></td>
    <td><img src="docs/screenshots/collections.webp" width="200" alt="珍藏冊"></td>
  </tr>
  <tr>
    <td align="center">推薦 · pixivision</td>
    <td align="center">排行</td>
    <td align="center">星標</td>
    <td align="center">我的</td>
    <td align="center">珍藏冊</td>
  </tr>
</table>

<table>
  <tr>
    <td><img src="docs/screenshots/ranking-special.webp" width="200" alt="特色榜"></td>
    <td><img src="docs/screenshots/search-topic-artists.webp" width="200" alt="題材繪師"></td>
  </tr>
  <tr>
    <td align="center">特色榜 · 無廢片繪師</td>
    <td align="center">搜尋 · 題材繪師</td>
  </tr>
</table>

## 功能

### 首次使用

首次啟動時可選擇語言、閱讀使用聲明、設定啟動頁、作品欄數、材質與網路。教學頁的星標可練習輕點和長按，不會變更實際收藏。升級後可從「我的 → 設定 → 外觀 → 使用引導」重新查看。

「我的 → 設定 → 外觀 → 預設啟動頁」提供**推薦、排行、動態、星標、我的**五個選項，下次啟動時生效。登入後可在「動態」依時間查看追蹤繪師的新作，或在「我的 → 追蹤的作者」依公開、非公開分組瀏覽作者與作品預覽。

### 檢查更新

開啟應用程式或從背景返回時，Pexiov 預設會檢查 GitHub 最新正式版。可在「我的 → 設定 → 更新設定」關閉自動檢查更新或更新提醒，也能從「我的 → 關於 Pexiov → 檢查更新」手動檢查，更新頁裡可查看各版本的更新日誌。

「我的 → 設定 → 儲存與快取 → 快取管理」依圖片快取、小說譯文、漫畫譯文、標籤譯文與安裝包分類顯示佔用，可一鍵清理或單獨清理。

自 v1.6.85 起，優先讀取 GitHub 發行頁，資訊不足時再呼叫 API。點「下載並安裝」後才會下載，驗證通過後由 Android 確認安裝。若舊版遇到請求限制，可用本頁上方的 APK 覆蓋安裝。

### 問題回饋

「我的 → 問題回饋」裡有聯絡我們、GitHub Issues、應用內回饋與開發進度。應用內回饋可選 Bug 回報或功能建議，送出後會拿到單號，可在「我的回饋」查看進度；開發進度頁公開新功能與修正的進展。

### 星標與收藏

| 操作 | 結果 |
| --- | --- |
| 輕點作品星標 | 先存到本機。已登入時同步該作品至 pixiv，**新收藏預設為公開**。既有收藏的公開範圍與標籤不變。 |
| 再點亮起的星標 | 只移除本機星標，保留 pixiv 收藏。 |
| 長按星標 | 登入後可選擇公開或私人、編輯標籤，或確認刪除帳號收藏。 |
| 開啟「星標」 | 切換本機、公開和私人清單。帳號收藏可依標籤或未分類篩選。未能確認同步時可在本機清單重試。 |
| 我的 → 同步公開收藏 | 只更新目前帳號的公開收藏副本，不會批次上傳本機星標。 |

作品詳情右上角的收藏圓鈕支援輕點收藏、長按編輯，並保留玻璃按壓高光與拖曳回彈。

### 瀏覽、搜尋與封鎖

- 登入後可查看個人化推薦。排行支援日、週、月及原創榜，可用日曆選日期。清單保留原圖比例，可選 1–5 欄和不同行距。排行頁的「特色榜」收錄 PixShaft 的一眼淪陷、無廢片繪師、壁紙、單圖、多圖五張榜，各帶篩選（小眾佳作、達標率、手機 / 桌面等），上滑續頁。
- 搜尋作品、繪師、小說或輸入作品 PID。作品搜尋預設以關鍵詞查找；要搜標籤就在詞前加 `#`，可同時寫多個標籤（如 `#猫 #女の子`）。插畫搜尋支援排序、日期與人氣篩選，小說搜尋同樣支援熱門、日期遞減、日期遞增與時間範圍。輸入標籤時，已登入可使用線上聯想，未登入或連線失敗時顯示本機候選。搜尋會記住上次的排序與時間範圍；單欄、瀑布流結果和小說搜尋接近底部時會自動載入更多，失敗時可點擊重試。依人氣排序時，登入後會在第一頁重新整理會員狀態：會員可跟隨回應游標載入全部人氣結果；非會員會向 pixshaft.com 借用共享工作階段繼續翻頁，借用失敗時退回熱門預覽前 30 筆。切到「使用者」分類搜尋時，還會依題材標籤列出 PixShaft 的題材代表繪師（每人最多三件代表作），點進繪師主頁。
- 長按熱門標籤即可收藏，輕點「我的標籤」中的項目可組合搜尋。長按搜尋紀錄可單筆刪除。
- 在作品詳情或繪師頁面封鎖作品、標籤或繪師，從「我的 → 封鎖管理」解除。本機所有帳號共用規則。另有 R-18、R-18G 和 AI 內容篩選，成人排行需登入並手動開啟；R-18 / R-18G 開關會同步到 pixiv 帳號的網頁瀏覽設定（需應用內網頁登入）。
- 推薦頁可閱讀原生排版的 pixivision 特輯。特輯頂欄可分享原文連結；「本文標籤」裡的漫畫相關標籤會醒目顯示並標示「漫畫特輯」，輕點即可搜尋。「我的 → 珍藏冊」支援依標籤篩選、重新整理和翻頁，冊內插畫在應用程式內開啟，小說則以瀏覽器開啟。

### 閱讀、追更與翻譯

- 大圖支援雙指縮放。漫畫可左右翻頁或直向連續閱讀，點縮圖跳頁。動圖依原始影格時間播放，輕點可暫停或繼續，下載時可選擇動態 GIF 或靜態封面。
- 小說支援匯出 TXT，從「我的 → 瀏覽紀錄」回到上次閱讀的段落。**清空瀏覽紀錄也會清除小說閱讀進度。**
- 登入後從漫畫或小說詳情開啟「系列目錄與追更」。追更紀錄依帳號保存在本機，開啟「我的 → 系列追更」時會檢查更新，也可手動重新整理。繪師新作通知可另外開啟。
- 「關注者」有「插畫·漫畫 / 小說」二級切換；追更清單還包含「pixiv 雲端追更」，讀取 pixiv 帳號裡追更的小說系列（需應用內網頁登入）。
- 插畫 / 小說詳情頁內嵌留言區，可看留言、展開回覆、進入完整留言頁；在應用內網頁登入過 pixiv 後還能寫留言、回覆、發表情貼圖（4 套 40 個）並刪除自己的留言。
- 「我的 → FANBOX」或開啟 fanbox.cc 連結會進入原生 FANBOX 頁面：推薦與關注流、搜尋與標籤、創作者方案與投稿列表、投稿詳情（會員限定內容會提示加入會員）以及投稿正文翻譯。
- 翻譯支援兩組 OpenAI 相容服務與 Ollama，可匯入 `prompt-inject.md` 或 dsh-purge 的 `/override` JSON 規則。支援接續翻譯、辨識拒譯與單段重試。原文會傳送至所選服務，API 金鑰在本機加密儲存。
- 辨識為漫畫的作品可在全螢幕閱讀頁逐頁以 AI 翻譯對白，並把譯文原位嵌回氣泡：支援橫排、直排、連體與異形氣泡，深色氣泡上的反白字會依對比度處理；可切換原文與譯文、重譯目前頁、翻譯全部頁，漏字可補譯，進度依頁快取。特輯正文不做翻譯，翻譯對象是漫畫頁內的對白。

### 下載與其他設定

- 在作品詳情儲存目前頁或全部原圖，全螢幕檢視時可指定頁碼。「我的 → 下載佇列」支援暫停、繼續、單筆或批次重試。重新開啟應用程式可接續等待中的工作，清除已完成紀錄會保留相簿圖片。
- 圖片存至 `Pictures/NexioPixiv`，小說存至 `Download/NexioPixiv`。可依類型分資料夾，圖片可用「繪師 - 標題 - id_p頁」命名。 「設定 → 儲存與快取 → 儲存至相簿的順序」可選擇新儲存圖片的頁序：預設「正序」依軟體頁序排列，「倒序」從最後一頁排到第一頁；只影響之後加入佇列的儲存，已在佇列的任務和 GIF 不變。相簿按最新儲存在最前顯示時就能看到所選頁序，實際排列仍取決於相簿的排序方式。
- 支援站內連結、選取文字後開啟、簡體中文、繁體中文、英文及日文切換、液態玻璃底欄、漸進模糊頂欄、四種材質及桌布取色。五個主頁分別保存頂欄狀態，切換、重新整理或滑動後漸進模糊更穩定，底欄選中狀態與左右滑動保持同步。免代理直連（ECH）可在「設定 → 資料 → 網路」開啟，偵測到系統 VPN 或代理時會自動讓路，斷開後自動恢復。

## 建置

```bash
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug

export PEXIOV_KEYSTORE=/path/to/pexiov.jks
read -rsp "Keystore password: " PEXIOV_STOREPASS
export PEXIOV_STOREPASS
./gradlew :app:assembleRelease
unset PEXIOV_STOREPASS
```

請使用自己的金鑰庫簽署發行版，別名為 `pexiov`，金鑰與金鑰庫使用相同密碼。不同簽章的安裝檔無法直接覆蓋安裝。

專案依賴 NexioUI `0.2.2-pexiov1`：基於官方 NexioUI 0.2.2 打了本機補丁 `docs/nexioui-0.2.2-pexiov1.patch`（修正二級選單錨點錯位），**JitPack 上沒有這個版本**，建置前需要先執行一次 `bash tools/build-nexioui-patch.sh` 把補丁版發佈到 `mavenLocal`（會 clone 上游 0.2.2 並在本機建置）。SoftGlass `0.1.12` 透過 `includeBuild("renderer")` 從本倉庫的 `renderer/` 模組建置，不走 JitPack。底欄橫排 `horizontalItems` 等函式庫特性在 0.2.2 已內建；詳情頁形變改用函式庫官方形變 API（`rememberMorphTransition` / `MorphOverlayPage` / `LiveMirroredMorphBackdrop` 與 `morphSourceExclusion`），預測性返回統一走 `rememberNavigationBack` / `NexioNavStack.predictiveBackEnabled` / `LocalNexioPredictiveBackEnabled`。

- AGP 9.5.3 · Kotlin 2.5 · Compose BOM 2026.12.00 · minSdk 33 · compileSdk 37.2
- NexioUI 0.2.2-pexiov1（mavenLocal，見上）、SoftGlass 0.1.12（本倉庫 `renderer/`）、OkHttp、Gson、Coil、Palette、Miuix、pixiv-premium-session

借號與 PixShaft 資料介面都直連上游（借號 pixshaft.com、資料 open.pixshaft.com）；開發者憑證建置時從 `local.properties` / 環境變數 `PIXSHAFT_CLIENT_ID` / `PIXSHAFT_CLIENT_SECRET` 注入、隨包內嵌，已與作者確認；沒有憑證的建置不借號，非會員熱度搜尋直接退回熱門預覽前 30 筆（上游按裝置 5 小時 5 次借號限流）。注意：借用共享工作階段會向 pixshaft.com 傳送你的 pixiv 帳號 UID 和搜尋關鍵詞（不屬於匿名統計），詳見應用程式內隱私權政策第五節。

## 檢查與測試

```bash
bash tools/check_rules.sh
./gradlew :app:ktlintCheck :app:testDebugUnitTest :app:assembleDebug
```

[`build.yml`](.github/workflows/build.yml) 在推送至任一分支，或建立、重新開啟 PR 及更新提交時建置 Debug APK。專案規範檢查、ktlint 和單元測試會在獨立的工作中與建置並行。

在 **Actions → Build → Run workflow** 中可選擇 `debug` 或 `release`，並填入完整的 commit SHA（留空使用所選分支或標籤）。分支、PR 和手動建置的 APK 檔名包含建置類型與提交雜湊值的前 8 碼，例如 `Pexiov-debug-197a803f.apk` 或 `Pexiov-release-197a803f.apk`。

手動與標籤觸發的 Release 建置都會使用 `apksigner` 簽署 APK 並驗證簽章，再將一個已簽署的 APK 和對應的 R8 對應檔（例如 `Pexiov-release-197a803f-mapping.txt`）分別上傳至 Actions。請在儲存庫的 Secrets 中設定 `KEYSTORE_BASE64` 和 `KEYSTORE_PASSWORD`。`KEY_ALIAS` 預設為 `pexiov`，`KEY_PASSWORD` 預設使用金鑰庫密碼。

推送以 `v` 或 `V` 開頭的標籤會建置 Release APK，自動產生 GitHub Release 說明並附上安裝檔。例如，`v1.6.135` 對應 `Pexiov-1.6.135.apk` 和 `Pexiov-1.6.135-mapping.txt`。

## 致謝

| 項目 | 作者 |
| --- | --- |
| 圖示設計 | [Alittlejelly](https://github.com/Alittlejelly) |
| 功能與資料層參考 | [Silorny / Hikari-Pixiv](https://github.com/silorny/Hikari-Pixiv) |
| UI 調整與橫向適配 | [Sennagi](https://github.com/Sennagi) |
| 社群貢獻 | [suiren0219](https://github.com/suiren0219) / [tanxue0118](https://github.com/tanxue0118) / [SystemTemp](https://github.com/SystemTemp) |
| 首次引導設計參考 | [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) |
| NexioUI / SoftGlass | [HaoZai000](https://github.com/HaoZai000) |
| Miuix | [Yukonga](https://github.com/compose-miuix-ui/miuix) |
| OkHttp / Gson | [Square](https://github.com/square/okhttp) / Google |
| Coil | [Coil-kt](https://github.com/coil-kt/coil) |

## 授權

AGPL-3.0，見 [LICENSE](LICENSE)。NexioUI / SoftGlass 等上游函式庫各自的授權見其倉庫。
