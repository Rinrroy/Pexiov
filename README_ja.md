# Pexiov

非公式の pixiv クライアント（ランキング・検索・ブックマーク・コレクション）。
Kotlin + Jetpack Compose、UI は [NexioUI](https://github.com/HaoZai000/NexioUI) と [SoftGlass](https://github.com/HaoZai000/SoftGlass) のリキッドグラスで構成しています。

**[English](README_en.md)** ｜ **[简体中文](README.md)** ｜ **[繁體中文](README_zh-TW.md)** ｜ **日本語**

> バッジは動的生成です。GitHub の画像プロキシがしばらくキャッシュするため、反映が数分〜数時間遅れることがあります。

[![version](https://img.shields.io/github/v/release/Rinrroy/Pexiov?label=version&color=blue&cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases/latest)
[![platform](https://img.shields.io/badge/platform-Android%2013%2B-3DDC84)](https://github.com/Rinrroy/Pexiov)
[![license](https://img.shields.io/badge/license-AGPL--3.0-blue)](LICENSE)
[![updated](https://img.shields.io/github/release-date/Rinrroy/Pexiov?label=updated&cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases/latest)
[![downloads](https://img.shields.io/github/downloads/Rinrroy/Pexiov/total?cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases)
[![stars](https://img.shields.io/github/stars/Rinrroy/Pexiov?cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/stargazers)

> pixiv 公式とは無関係です。データは pixiv の公開 Web API と app-api から取得し、ログインは公式の WebView PKCE を使用します（第三者サーバーは経由しません）。pixiv の利用規約を守り、リクエスト頻度は控えめにしてください。

<table>
  <tr>
    <td><img src="docs/screenshots/recommend.png" width="200" alt="おすすめ"></td>
    <td><img src="docs/screenshots/ranking.png" width="200" alt="ランキング"></td>
    <td><img src="docs/screenshots/favorites.png" width="200" alt="ブックマーク"></td>
    <td><img src="docs/screenshots/profile.png" width="200" alt="マイページ"></td>
    <td><img src="docs/screenshots/collections.png" width="200" alt="コレクション"></td>
  </tr>
  <tr>
    <td align="center">おすすめ · pixivision</td>
    <td align="center">ランキング</td>
    <td align="center">ブックマーク</td>
    <td align="center">マイページ</td>
    <td align="center">コレクション</td>
  </tr>
</table>

## 機能

### 閲覧・読書

- **おすすめ**：アカウントに合わせた `v1/illust/recommended` を取得し、末尾で `next_url` により自動読み込み（重複除去）
- **pixivision カルーセル**：おすすめ上部で無限ループ、タップで特集へ
- **特集ビューア**：元の HTML を解析し、見出し／段落／引用／リスト／画像／リンクとして表示。サイト改修後も内容を取得でき、pixiv リンクはアプリ内で開きます
- **ランキング**：日間／週間／月間／オリジナル、カレンダーで日付指定
- **レイアウト**：1〜5 列の非対称ウォーターフォール、行高はコンパクト／標準／ゆったり
- **カード**：全面カバー＋下部の反射グラス帯（タイトル・絵師・ブックマーク数・順位）
- **詳細・ビューア**：ダブルタップ／ピンチ拡大、関連作品、漫画のページ送り／縦読み、現在または全ページ保存
- **絵師ページ**：プロフィールカード＋作品一覧、フォロー／解除
- **検索**：作品／絵師／小説、最低ブックマーク数・閲覧数フィルタ、並び順と期間、PID 直接オープン、履歴の個別削除
- **小説**：閲覧・txt 保存、OpenAI 互換 API による全文 AI 翻訳（キーは端末内の Keystore で暗号化）

### コレクション・履歴

- **コレクション**（Web 版 collections）：公式おすすめタグ、引いて更新、ページ送り、冊子内の作品表示（イラストはアプリ内、小説はブラウザ）
- 構造化データを取得できないときは元の Web ページへ退避（白画面になりません）
- **閲覧履歴**：作品と絵師を新しい順に、まとめて削除可（確認あり）

### ブックマーク・ダウンロード

- ローカルブックマーク、ログイン後は公開ブックマークと双方向同期。グリッド上でそのままスター
- 原寸保存：`img-original` を推定し、jpg / png / gif を順に試行
- 種類ごとに保存先を分割：イラスト／漫画／うごイラは `Pictures/NexioPixiv/<種類>`、小説は `Download/NexioPixiv/小说`
- ファイル名は「絵師 - タイトル - id_pN」も選択可

### 通知・リンク

- **フォロー中の新作通知**：バックグラウンドでフォロータイムラインを定期取得し、作品 id をローカル比較。新着時のみシステム通知（オフ可、通知権限が必要）。公式プッシュは使用しません
- **リンク処理**：`pixiv.net`、`touch.pixiv.net`、`pixivision.net`、`pixiv.me`、「Pexiov で開く」にも対応し、既定のアプリにも設定可
- **多言語**：简体中文 / 繁體中文 / English / 日本語、切り替えは即時反映（現在のページを維持）
- R-18 / R-18G / AI の三段階フィルタ。R-18 ランキングはログインとスイッチが必要

### 見た目

- リキッドグラスのボトムバー（SoftGlass 調整済み、ドラッグでゼリー状に伸縮）、折りたたみ大見出し、漸進ブラー上部バー、スタック遷移
- マテリアル 4 段階：リキッド／フロスト／クリア／なし。暖色モネ取り込み（Android 12+）

## ビルド

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleDebug

export PEXIOV_KEYSTORE=/path/to/pexiov.jks
export PEXIOV_STOREPASS=yourpass
./gradlew :app:assembleRelease
```

- AGP 9.5.3 · Kotlin 2.5 · Compose BOM 2026.12.00 · minSdk 33 · compileSdk 37.2
- NexioUI 0.1.11、SoftGlass 0.1.9（JitPack）、OkHttp、Gson、Coil、Palette、Miuix

## クレジット

| 項目 | 作者 |
| --- | --- |
| アプリアイコン | [Alittlejelly](https://github.com/Alittlejelly) |
| 機能・データ層の参考 | [Silorny / Hikari-Pixiv](https://github.com/silorny/Hikari-Pixiv) |
| UI 調整・横画面対応 | [Sennagi](https://github.com/Sennagi) |
| NexioUI / SoftGlass | [HaoZai000](https://github.com/HaoZai000) |
| Miuix | [Yukonga](https://github.com/compose-miuix-ui/miuix) |
| OkHttp / Gson | [Square](https://github.com/square/okhttp) / Google |
| Coil | [Coil-kt](https://github.com/coil-kt/coil) |

## ライセンス

AGPL-3.0（[LICENSE](LICENSE) 参照）。NexioUI / SoftGlass などの上流ライブラリは各リポジトリのライセンスに従います。
