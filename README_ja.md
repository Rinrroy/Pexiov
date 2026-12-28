<p align="center">
  <img src="docs/logo.png" width="128" alt="Pexiov logo">
</p>

<h1 align="center">Pexiov</h1>

<p align="center"><b>非公式 Android 用 pixiv クライアント · リキッドグラス UI · イラスト・漫画・小説をひとつに</b></p>

<p align="center">
  <a href="https://github.com/Rinrroy/Pexiov/releases/latest"><img src="https://img.shields.io/github/v/release/Rinrroy/Pexiov?label=version&color=blue&cacheSeconds=60" alt="version"></a>
  <a href="https://github.com/Rinrroy/Pexiov"><img src="https://img.shields.io/badge/platform-Android%2013%2B-3DDC84" alt="platform"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blue" alt="license"></a>
  <a href="https://github.com/Rinrroy/Pexiov/releases/latest"><img src="https://img.shields.io/github/release-date/Rinrroy/Pexiov?label=updated&cacheSeconds=60" alt="updated"></a>
  <a href="https://github.com/Rinrroy/Pexiov/releases"><img src="https://img.shields.io/github/downloads/Rinrroy/Pexiov/total?cacheSeconds=60" alt="downloads"></a>
  <a href="https://github.com/Rinrroy/Pexiov/stargazers"><img src="https://img.shields.io/github/stars/Rinrroy/Pexiov?cacheSeconds=60" alt="stars"></a>
</p>

<p align="center">
  <a href="https://github.com/Rinrroy/Pexiov/releases/download/v1.6.137/Pexiov-1.6.137.apk"><b>⬇️ ダウンロード Pexiov-1.6.137.apk</b></a>
  &nbsp;·&nbsp; Android 13+
  &nbsp;·&nbsp; <a href="https://github.com/Rinrroy/Pexiov/releases/tag/v1.6.137">更新内容と SHA-256</a>
</p>

<p align="center">
  <a href="README.md">简体中文</a> ｜ <a href="README_en.md">English</a> ｜ <a href="README_zh-TW.md">繁體中文</a> ｜ <b>日本語</b>
</p>

---

Pexiov は非公式の Android 用 pixiv クライアントです。Kotlin + Jetpack Compose で書かれており、UI は [NexioUI](https://github.com/HaoZai000/NexioUI) と [SoftGlass](https://github.com/HaoZai000/SoftGlass) のリキッドグラスで構成しています。イラストの閲覧、うごイラの再生、漫画・小説シリーズの新着確認に対応しています。

### ハイライト

- **リキッドグラス UI**：ガラス調のナビゲーションバー、段階的なぼかしの上部バー、モーフ遷移と予測型戻る操作、4 種類の質感と壁紙の色、4 つのホームタブそれぞれが上部バーの状態を保持します。
- **おすすめ・ランキング・検索**：個人向けのおすすめと pixivision の特集、日間 / 週間 / 月間 / オリジナルのランキングと PixShaft スペシャルランキング、作品・作者・小説の検索、タグの組み合わせ、入力補完、並び替えと絞り込み。
- **お気に入りとブックマーク**：星をタップすると端末に保存して pixiv にも同期、長押しで公開範囲とタグを変更でき、ブックマークボタンのタップ動作もカスタマイズできます。
- **読書体験**：ピンチ拡大、うごイラの元のフレーム再生、漫画の横読み／縦読み、1〜5 列のウォーターフォールと行間調整。
- **新着チェックとコメント**：シリーズの新着確認、pixiv クラウドの小説追跡、フォロー中の「イラスト / 漫画 / 小説」切り替え。詳細ページでコメントを閲覧でき、コメント・返信・スタンプ送信や自分のコメント削除も可能です。
- **AI 翻訳**：小説の対訳表示と中断再開；漫画のセリフを認識して吹き出しへ元の位置に組み込み、横書き・縦書き・つながった吹き出し・変形した吹き出しに対応。
- **FANBOX ネイティブページ**：アプリ内で FANBOX のおすすめとフォロー中フィード、検索、クリエイターのプランと投稿詳細を閲覧し、本文を翻訳できます。
- **ネットワークとプライバシー**：プロキシ不要の直結（ECH）はシステムの VPN / プロキシ使用時に自動で回避；匿名の利用統計は個別にオフ可能；API キーとトークンは端末で暗号化して保存します。

### コミュニティ移植

- iOS：[Akina114/Pexiov-iOS](https://github.com/Akina114/Pexiov-iOS)（SwiftUI で書き直し、別リポジトリ、未署名 IPA を配布）
- HarmonyOS NEXT：[trusts3596-create/Pexiov-ohos](https://github.com/trusts3596-create/Pexiov-ohos)（ArkTS / ArkUI でネイティブ再構築、デバッグ署名 HAP）
- Windows：[Linglu233/Pexiov-Windows](https://github.com/Linglu233/Pexiov-Windows)（Electron デスクトップ移植、ポータブル版）

> 本プロジェクトは pixiv 公式とは無関係です。データは pixiv の公開 Web API と app-api から取得します。pixiv の利用規約を守り、リクエスト頻度は控えめにしてください。

## ログイン

Web 認証にはシステムの WebView を使用します。ページが開かない場合は「マイページ」から「リフレッシュトークンでログイン」を選べます。自分のトークンだけを使い、他人に渡さないでください。ログインページは読み込み完了までテーマに合わせた背景と進行表示になり、開くときも戻るときも白くちらつきません。ログインページの読み込みに失敗またはタイムアウトした場合はメッセージを表示し、再試行または Refresh Token でのログインを選べます。

## スクリーンショット（一部は旧バージョン）

<table>
  <tr>
    <td><img src="docs/screenshots/detail-live.webp" width="200" alt="作品詳細"></td>
    <td><img src="docs/screenshots/feed.webp" width="200" alt="新着 · フォロー中"></td>
    <td><img src="docs/screenshots/novel-reader.webp" width="200" alt="小説リーダー"></td>
    <td><img src="docs/screenshots/manga-a.webp" width="200" alt="漫画翻訳"></td>
    <td><img src="docs/screenshots/home.webp" width="200" alt="おすすめ"></td>
  </tr>
  <tr>
    <td align="center">作品詳細</td>
    <td align="center">新着 · フォロー中</td>
    <td align="center">小説リーダー</td>
    <td align="center">漫画のセリフ翻訳</td>
    <td align="center">おすすめ</td>
  </tr>
</table>

<table>
  <tr>
    <td><img src="docs/screenshots/recommend.webp" width="200" alt="おすすめ"></td>
    <td><img src="docs/screenshots/ranking.webp" width="200" alt="ランキング"></td>
    <td><img src="docs/screenshots/favorites.webp" width="200" alt="ブックマーク"></td>
    <td><img src="docs/screenshots/profile.webp" width="200" alt="マイページ"></td>
    <td><img src="docs/screenshots/collections.webp" width="200" alt="コレクション"></td>
  </tr>
  <tr>
    <td align="center">おすすめ · pixivision</td>
    <td align="center">ランキング</td>
    <td align="center">ブックマーク</td>
    <td align="center">マイページ</td>
    <td align="center">コレクション</td>
  </tr>
</table>

<table>
  <tr>
    <td><img src="docs/screenshots/ranking-special.webp" width="200" alt="スペシャルランキング"></td>
    <td><img src="docs/screenshots/search-topic-artists.webp" width="200" alt="ジャンル別絵師"></td>
  </tr>
  <tr>
    <td align="center">スペシャルランキング · 無廃作絵師</td>
    <td align="center">検索 · ジャンル別絵師</td>
  </tr>
</table>

## 機能

### 初回設定

初回起動時に言語を選び、利用条件とプライバシーの説明を確認して、起動ページ、列数、質感、ネットワークを設定できます。練習用の星をタップしたり長押ししたりしても、実際のブックマークは変わりません。更新時にガイドは表示されません。「マイページ → 設定 → 起動と操作 → 初期設定ガイド」から再度開けます。

「マイページ → 設定 → 起動と操作 → 起動時のページ」で、**おすすめ、ランキング、新着、マイページ**から選べます。次回の起動から反映されます。ログインすると「新着」でフォロー中の作者の投稿を時系列で確認できます。「マイページ → フォロー中」では公開・非公開別に作者と作品のプレビューを表示します。

### アプリの更新

起動時とバックグラウンドから戻ったときに、GitHub の最新の正式版を確認します。「マイページ → バージョン更新 → その他 → 更新設定」で自動確認・ポップアップ・バックグラウンド通知を切り替えられます。手動で確認する場合は「マイページ → バージョン更新」を開きます。更新ページでは各バージョンの更新履歴も確認できます。

「マイページ → キャッシュ管理」では、画像キャッシュ、小説・漫画の翻訳、タグ翻訳、インストールパッケージごとの使用量を確認し、一括または個別に削除できます。

v1.6.85 からは GitHub のリリースページを優先し、必要なときだけ API を使います。「ダウンロードしてインストール」をタップするとダウンロードが始まり、検証後に Android の確認画面が表示されます。旧版でリクエスト上限に達した場合は、このページ上部の APK で上書き更新できます。

### フィードバック

「マイページ → フィードバック」に連絡先、GitHub Issues、アプリ内フィードバック、開発進捗があります。アプリ内フィードバックではバグ報告や機能提案を送れて、番号が発行され「自分のフィードバック」で進捗を確認できます。開発進捗ページでは新機能と修正の状況を公開しています。

### 端末のお気に入りと pixiv のブックマーク

| 操作 | 結果 |
| --- | --- |
| 作品の星をタップ | まず端末に保存します。ログイン中は pixiv にも保存し、**新規のブックマークはデフォルトで公開**になります。既存の公開範囲とタグは変更しません。 |
| 点灯した星を再度タップ | 端末のお気に入りからだけ外します。pixiv のブックマークは残ります。 |
| 星を長押し | ログイン中は公開・非公開の選択、タグ編集、確認後のブックマーク削除ができます。 |
| マイページ → お気に入り | 端末・公開・非公開を切り替えます。タグや未分類で絞り込み、同期を確認できなかった作品は端末の一覧から再試行できます。 |
| マイページ → アカウント管理 → 公開ブックマークを同期 | 現在のアカウントの公開分を端末に取り込みます。端末のお気に入りを一括送信することはありません。 |

作品詳細の右上にあるブックマークボタンは、タップで保存、長押しで編集に対応し、ガラス調の押下ハイライトとドラッグ時の弾む動きも備えています。

### 閲覧・検索・ミュート

- ログイン後は好みに合わせたおすすめを表示します。日間・週間・月間・オリジナルのランキングはカレンダーから日付を選べます。画像の縦横比を保ち、1〜5 列と行間を設定できます。ランキングには PixShaft の「スペシャルランキング」も追加：一目惚れ・無廃作絵師・壁紙・単図・複数枚の 5 つで、それぞれ絞り込み（隠れた佳作、達成率、スマホ / デスクトップなど）と追加読み込みに対応します。
- 作品・作者・小説の検索や PID による直接表示に対応。作品検索は既定でキーワード検索です。タグを検索するときは語の前に `#` を付け、`#猫 #女の子` のように複数のタグを同時に指定できます。作品検索は人気順・日付順・期間指定に対応し、閲覧数とブックマーク数で絞り込めます。小説検索も人気順・日付順と期間指定に対応します。ログイン中は入力に合わせてタグ候補を取得し、未ログイン時や通信失敗時は端末の候補を表示します。検索の並び順と期間は前回の選択を記憶します。1 列表示・ウォーターフォール・小説の検索結果は末尾に近づくと自動で続きを読み込み、失敗時は再試行できます。人気順では、ログイン中は 1 ページ目で会員状態を更新します。会員は応答のカーソルをたどって人気順の結果を読み進められます。非会員は pixshaft.com から共有セッションを借りて続きを読み込み、借りられない場合は人気プレビューの先頭 30 件に切り替わります。「ユーザー」タブで検索すると、PixShaft のジャンル別代表絵師も表示します（各最大 3 作品、絵師ページへ移動可能）。
- 人気タグは長押しで保存し、保存済みタグをタップして組み合わせ検索ができます。検索履歴は長押しで一件ずつ削除できます。
- 作品詳細や作者ページで作者・タグ・作品をミュートし、「マイページ → ミュート管理」で解除できます。設定はこの端末の全アカウントで共通です。R-18、R-18G、AI 生成作品の表示も制御でき、成人向けランキングにはログインと設定が必要です。R-18 / R-18G の切り替えは pixiv アカウントの Web 閲覧設定にも同期されます（アプリ内 Web ログインが必要）。
- pixivision の特集はアプリ内で読めます。特集の上部バーから元のリンクを共有できます。「この記事のタグ」にある漫画関連のタグは強調され「漫画特集」と表示され、タップすると検索できます。コレクションはタグ絞り込み、引いて更新、ページ送りに対応。コレクション内のイラストはアプリ、小説はブラウザで開きます。

### 読書・シリーズ・翻訳

- 画像はピンチで拡大できます。漫画は横読みと縦読みに対応し、サムネイルでページ移動できます。うごイラは作品詳細でタップすると一時停止・再生できます。アニメーション GIF または表紙の静止画として保存できます。
- 小説は TXT に書き出せます。「マイページ → 閲覧履歴」から前回の段落に戻れます。**履歴を消去すると小説の読書位置も消えます。**
- ログイン後、漫画・小説の詳細で「シリーズの目次と新着チェック」を開きます。登録情報はアカウント別に端末に保存します。「マイページ → シリーズの新着」を開くと更新を確認し、手動でも再確認できます。作者の新作通知は別途設定します。
- 「新着」にはフォロー中の「イラスト / 漫画 / 小説」の切り替えがあり、シリーズの新着には pixiv アカウントで追っている小説シリーズを読む「pixiv クラウド追跡」も表示されます（アプリ内 Web ログインが必要）。
- イラスト・小説の詳細ページにコメント欄を組み込みました。コメントの閲覧、返信の展開、コメントページ全体の表示に対応し、アプリ内 Web で pixiv にログインしていればコメント・返信・スタンプ（4 種 40 個）の投稿と自分のコメントの削除もできます。
- 「マイページ → FANBOX」または fanbox.cc のリンクからネイティブの FANBOX ページを開けます。おすすめとフォロー中フィード、検索とタグ、クリエイターのプランと投稿一覧、投稿詳細（会員限定は加入案内を表示）、投稿本文の翻訳に対応します。
- OpenAI 互換サービスを 2 件と Ollama を設定でき、`prompt-inject.md` と dsh-purge の `/override` JSON を読み込めます。中断した翻訳の再開、翻訳拒否の検出、段落ごとの再試行に対応。翻訳時は原文を選択したサービスへ送信し、API キーは端末で暗号化して保存します。
- 漫画と判定された作品は、全画面ビューアーでページごとに対白を AI 翻訳し、訳文を吹き出しの元の位置へ組み込めます。横書き・縦書き、つながった吹き出しや変形した吹き出し、暗い吹き出しの白抜き文字にも対応。原文と訳文の切り替え、現在のページの再翻訳、全ページ翻訳、抜けの補訳、ページごとの進捗保存ができます。特集本文は翻訳せず、漫画ページ内の対白だけを対象にします。

### ダウンロードと設定

- 作品詳細から現在のページまたは全ページを保存できます。全画面表示ではページ指定も可能です。「マイページ → ダウンロードキュー」では一時停止、再開、個別・一括再試行ができます。アプリを開き直すと待機中の処理を再開します。完了履歴を消しても画像は残ります。
- 画像は `Pictures/NexioPixiv`、小説は `Download/NexioPixiv` に保存します。種類別のフォルダーや作者・タイトル・ページ番号を使ったファイル名も選べます。 「設定 → 保存設定 → ギャラリー保存時の順序」で、新しく保存する画像のページ順を選べます。既定の「正順」はアプリのページ順と同じで、「逆順」は最後のページが先頭になります。設定後に追加する保存だけに適用され、既存のキューや GIF は変わりません。最新の保存を上に表示するギャラリーでこの順序になり、実際の並びはギャラリーの並べ替え設定に従います。
- pixiv リンクや選択したテキストをアプリで開けます。簡体字中国語、繁体字中国語、英語、日本語に対応。ガラス調のナビゲーション、段階的なぼかし、4 種類の質感、壁紙の色を使った配色を選べます。4 つのホームタブはそれぞれ上部バーの状態を保持し、切り替え・更新・スワイプ後も段階的なぼかしが安定します。ナビゲーションの選択状態も左右スワイプと同期します。プロキシ不要の直結（ECH）は「設定 → ネットワーク」でオンにでき、システムの VPN やプロキシを検出すると自動で回避し、切断後に元に戻ります。

## ビルド

```bash
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug

export PEXIOV_KEYSTORE=/path/to/pexiov.jks
read -rsp "Keystore password: " PEXIOV_STOREPASS
export PEXIOV_STOREPASS
./gradlew :app:assembleRelease
unset PEXIOV_STOREPASS
```

リリース署名には自分のキーストアを使用し、エイリアスを `pexiov` に、鍵とキーストアのパスワードを同じ値に設定してください。署名が異なる APK では上書き更新できません。

本プロジェクトは NexioUI `0.2.2-pexiov1` に依存します：公式 NexioUI 0.2.2 にローカルパッチ `docs/nexioui-0.2.2-pexiov1.patch`（サブメニューのアンカー位置ずれを修正）を当てた版です。**このバージョンは JitPack にはありません**。ビルド前に一度 `bash tools/build-nexioui-patch.sh` を実行し、パッチ版を `mavenLocal` に公開してください（上流 0.2.2 を clone してローカルでビルドします）。SoftGlass `0.1.12` は `includeBuild("renderer")` により本リポジトリの `renderer/` モジュールからビルドし、JitPack は使いません。`BottomBar.horizontalItems` などのライブラリ機能は 0.2.2 に含まれています。詳細ページのモーフ遷移はライブラリ公式の形変 API（`rememberMorphTransition` / `MorphOverlayPage` / `LiveMirroredMorphBackdrop` と `morphSourceExclusion`）、予測戻るは `rememberNavigationBack` / `NexioNavStack.predictiveBackEnabled` / `LocalNexioPredictiveBackEnabled` に統一しています。

- AGP 9.5.3 · Kotlin 2.5 · Compose BOM 2026.12.00 · minSdk 33 · compileSdk 37.2
- NexioUI 0.2.2-pexiov1（mavenLocal、上記参照）、SoftGlass 0.1.12（本リポジトリ `renderer/`）、OkHttp、Gson、Coil、Palette、Miuix、pixiv-premium-session

借用と PixShaft データ API はどちらも上流に直接接続します（借用は pixshaft.com、データは open.pixshaft.com）。開発者用の認証情報はビルド時に `local.properties` / 環境変数 `PIXSHAFT_CLIENT_ID` / `PIXSHAFT_CLIENT_SECRET` から注入されアプリに埋め込まれます（作者と確認済み）。認証情報のないビルドでは借用せず、非会員の人気順検索は人気プレビュー先頭 30 件に直接フォールバックします（上流の制限は 1 端末あたり 5 時間に 5 回）。注意：共有セッションを借りると pixiv アカウントの UID と検索キーワードが pixshaft.com に送信されます（匿名統計ではありません）。詳しくはアプリ内プライバシーポリシー第 5 節をご覧ください。

## チェックとテスト

```bash
bash tools/check_rules.sh
./gradlew :app:ktlintCheck :app:testDebugUnitTest :app:assembleDebug
```

[`build.yml`](.github/workflows/build.yml) は、任意のブランチへの push、PR の作成・再オープン・コミットの追加時に Debug APK をビルドします。規約チェック、ktlint、単体テストは別のジョブでビルドと並行して実行します。

**Actions → Build → Run workflow** で `debug` または `release` を選択し、必要に応じてコミット SHA をフルで指定できます。空欄の場合は選択したブランチまたはタグをビルドします。ブランチ、PR、手動ビルドの APK 名には、ビルドの種類とコミット SHA の先頭 8 文字を使います（例：`Pexiov-debug-197a803f.apk`、`Pexiov-release-197a803f.apk`）。

手動またはタグで実行した Release ビルドでは、`apksigner` で署名と検証を行います。Actions には署名済み APK 1 個と R8 マッピングファイル（例：`Pexiov-release-197a803f-mapping.txt`）を個別にアップロードします。リポジトリの Secrets に `KEYSTORE_BASE64` と `KEYSTORE_PASSWORD` を設定してください。`KEY_ALIAS` の既定値は `pexiov`、`KEY_PASSWORD` の既定値はキーストアのパスワードです。

`v` または `V` で始まるタグを push すると、Release APK をビルドし、自動生成したリリースノートと APK を GitHub Releases で公開します。例えば `v1.6.135` の場合は `Pexiov-1.6.135.apk` と `Pexiov-1.6.135-mapping.txt` になります。

## クレジット

| 項目 | 作者 |
| --- | --- |
| 旧アプリアイコン | [Alittlejelly](https://github.com/Alittlejelly) |
| 機能・データ層の参考 | [Silorny / Hikari-Pixiv](https://github.com/silorny/Hikari-Pixiv) |
| UI 調整・横画面対応 | [Sennagi](https://github.com/Sennagi) |
| コミュニティ貢献 | [suiren0219](https://github.com/suiren0219) / [tanxue0118](https://github.com/tanxue0118) / [SystemTemp](https://github.com/SystemTemp) |
| 初期設定ガイドのデザイン参考 | [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) |
| NexioUI / SoftGlass | [HaoZai000](https://github.com/HaoZai000) |
| Miuix | [Yukonga](https://github.com/compose-miuix-ui/miuix) |
| OkHttp / Gson | [Square](https://github.com/square/okhttp) / Google |
| Coil | [Coil-kt](https://github.com/coil-kt/coil) |

## ライセンス

AGPL-3.0（[LICENSE](LICENSE) 参照）。NexioUI / SoftGlass などの上流ライブラリは各リポジトリのライセンスに従います。
