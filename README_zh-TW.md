# Pexiov

非官方 Android pixiv 用戶端，支援免代理直連（ECH）、排行、搜尋、收藏與珍藏冊。
Kotlin + Jetpack Compose，介面基於 [NexioUI](https://github.com/HaoZai000/NexioUI) 與 [SoftGlass](https://github.com/HaoZai000/SoftGlass) 液態玻璃。

**[English](README_en.md)** ｜ **[简体中文](README.md)** ｜ **繁體中文** ｜ **[日本語](README_ja.md)**

> 徽章為動態產生，版本 / 更新時間 / 下載數 / 星標會隨倉庫變化；GitHub 圖片代理會暫存一段時間，屬正常現象。

[![version](https://img.shields.io/github/v/release/Rinrroy/Pexiov?label=version&color=blue&cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases/latest)
[![platform](https://img.shields.io/badge/platform-Android%2013%2B-3DDC84)](https://github.com/Rinrroy/Pexiov)
[![license](https://img.shields.io/badge/license-AGPL--3.0-blue)](LICENSE)
[![updated](https://img.shields.io/github/release-date/Rinrroy/Pexiov?label=updated&cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases/latest)
[![downloads](https://img.shields.io/github/downloads/Rinrroy/Pexiov/total?cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases)
[![stars](https://img.shields.io/github/stars/Rinrroy/Pexiov?cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/stargazers)

> 本專案與 pixiv 官方無關。資料取自 pixiv 公開網頁介面與 app-api。請遵守 pixiv 服務條款並控制請求頻率。

## 免代理直連（ECH）

**Android 17 以上**可在「我的 → 設定 → 網路」開啟「免代理直連（ECH）」。此功能預設關閉，開啟後，新發出的 pixiv 介面和圖片請求會使用加密交握。能否直連取決於目前的網路。Android 13–16 仍可使用一般連線。

- **檢查目前網路**會依目前設定測試作品詳情、排行、搜尋和圖片下載。登入後也會檢查個人推薦。
- **僅使用 Wi-Fi 比對**會略過系統 VPN，透過 Wi-Fi 匿名測試一次 ECH，不會變更開關。
- 網頁授權仍使用系統 WebView。若登入頁面無法開啟，可在「我的」選擇「使用 Refresh Token 登入」。請只使用自己的權杖，切勿分享。

<p align="center">
  <img src="docs/screenshots/network-ech.jpg" width="280" alt="網路設定與 ECH 直連自我檢查">
</p>

<table>
  <tr>
    <td><img src="docs/screenshots/recommend.png" width="200" alt="推薦"></td>
    <td><img src="docs/screenshots/ranking.png" width="200" alt="排行"></td>
    <td><img src="docs/screenshots/favorites.png" width="200" alt="星標"></td>
    <td><img src="docs/screenshots/profile.png" width="200" alt="我的"></td>
    <td><img src="docs/screenshots/collections.png" width="200" alt="珍藏冊"></td>
  </tr>
  <tr>
    <td align="center">推薦 · pixivision</td>
    <td align="center">排行</td>
    <td align="center">星標</td>
    <td align="center">我的</td>
    <td align="center">珍藏冊</td>
  </tr>
</table>

## 功能

### 首頁與首次使用

- 登入後開啟「動態」，依時間瀏覽追蹤作者的插畫、漫畫和動圖。支援下拉重新整理、翻頁、前往作者頁與加星標。系統通知由新作提醒單獨控制。
- 在「我的 → 設定 → 外觀 → 預設啟動頁」選擇推薦、排行、動態、星標或我的，下次啟動時生效。
- 首次使用時選擇語言、閱讀使用聲明和隱私權說明，再設定啟動頁、作品欄數、材質與 ECH。可在「設定 → 外觀 → 使用引導」重新查看。

### 瀏覽與閱讀

- 首頁推薦：依帳號口味取 `v1/illust/recommended`，上滑觸底依 `next_url` 續接並去除重複
- 推薦頁頂部 pixivision 輪播：無限循環、甩動跟手，點開進入特輯
- 特輯內文原生呈現：抓取原文 HTML 後依標籤語意轉為標題 / 段落 / 引用 / 清單 / 圖片 / 連結，網站改版仍能取得內容；文中 pixiv 連結回到 App 內
- 日 / 週 / 月 / 原創排行，可依日曆選期
- 排版可調：1~5 欄（單欄大卡 / 非對稱瀑布流，高度依原始比例），行高緊湊 / 標準 / 寬鬆
- 卡片：完整封面 + 底部倒影玻璃模糊帶（標題 / 作者 / 收藏數 / 名次）
- 作品詳情 + 全螢幕看圖（雙擊 / 捏合縮放）+ 相關推薦多層返回
- 漫畫多頁閱讀：縮圖列切頁、左右翻頁或縱向連續閱讀、頁碼角標、儲存當前 / 全部
- 繪師頁面：資料卡 + 作品流，可追蹤 / 取消追蹤
- 搜尋：作品 / 繪師 / 小說，最低收藏數與瀏覽量篩選、排序與時間範圍、PID 直開詳情、搜尋紀錄單筆刪除
- 小說：搜尋 / 閱讀 / 儲存 txt，支援 AI 整篇翻譯（OpenAI 相容介面，金鑰僅存本機並以 Keystore 加密）

### 珍藏冊與歷史

- 珍藏冊（網頁版 collections）：依官方推薦標籤篩選、下拉重新整理、翻頁；點入查看冊內作品，插畫進詳情，小說開瀏覽器
- 結構化資料取不到時，一鍵退回原網頁，不會白屏
- 全域瀏覽歷史：作品與繪師依時間倒序，可一鍵清空（二次確認）

### 收藏與下載

- 星標本地收藏，登入後與帳號公開收藏雙向同步；列表卡片可就地加星
- 原圖儲存：反推 `img-original`，依序嘗試 jpg / png / gif，命中即停
- 依類型分目錄：插畫 / 漫畫 / 動圖存入 `Pictures/NexioPixiv/<類型>`，小說存入 `Download/NexioPixiv/小说`
- 檔名可選「繪師 - 標題 - id_p頁」

### 提醒與跳轉

- 追蹤新作提醒：背景定時查詢追蹤時間軸，本地比對作品 id，有新作才發系統通知（可關閉，需通知權限）
- 站內連結接管：`pixiv.net`、`touch.pixiv.net`、`pixivision.net`、`pixiv.me`，支援選字選單「用 Pexiov 開啟」，也可設為系統預設開啟方式
- 多語系：简体中文 / 繁體中文 / English / 日本語，切換即時生效，不打斷當前頁面
- R-18 / R-18G / AI 三態過濾；R-18 排行需登入並手動開啟

### 視覺

- 液態玻璃底欄（SoftGlass 客製參數，拖曳帶果凍回彈）、折疊大標題、漸進模糊頂欄、頁面轉場
- 材質四檔：液態玻璃 / 柔光玻璃 / 清透磨砂 / 無材質；暖色莫內取色（Android 12+）

## 建置

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleDebug

export PEXIOV_KEYSTORE=/path/to/pexiov.jks
export PEXIOV_STOREPASS=yourpass
./gradlew :app:assembleRelease
```

- AGP 9.5.3 · Kotlin 2.5 · Compose BOM 2026.12.00 · minSdk 33 · compileSdk 37.2
- NexioUI 0.1.11、SoftGlass 0.1.9（JitPack）、OkHttp、Gson、Coil、Palette、Miuix

## 致謝

| 項目 | 作者 |
| --- | --- |
| 圖示設計 | [Alittlejelly](https://github.com/Alittlejelly) |
| 功能與資料層參考 | [Silorny / Hikari-Pixiv](https://github.com/silorny/Hikari-Pixiv) |
| UI 調整與橫向適配 | [Sennagi](https://github.com/Sennagi) |
| 首次引導設計參考 | [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) |
| NexioUI / SoftGlass | [HaoZai000](https://github.com/HaoZai000) |
| Miuix | [Yukonga](https://github.com/compose-miuix-ui/miuix) |
| OkHttp / Gson | [Square](https://github.com/square/okhttp) / Google |
| Coil | [Coil-kt](https://github.com/coil-kt/coil) |

## 授權

AGPL-3.0，見 [LICENSE](LICENSE)。NexioUI / SoftGlass 等上游函式庫各自的授權見其倉庫。
