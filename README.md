# App Limiter

指定したアプリを、指定した時刻以降は起動できないようにする自分用の Android アプリです（Pixel 10a / Android 16 を想定、Android 8.0 以上で動作）。

## 機能

- インストール済みアプリ（ランチャーに出るもの）から制限対象を複数選択
- アプリごとに「何時以降は使用不可」を設定（初期値 22:00）
- 制限は **翌朝の終了時刻（全アプリ共通・初期値 5:00）** まで続く
  - 例: 22:00 以降・終了 5:00 → 22:00〜翌 4:59 は使用不可
  - 開始時刻 = 終了時刻にすると終日使用不可
- 制限時間中に対象アプリが前面に来ると、ホームに戻してブロック画面を表示
- アプリを開いたまま制限時刻になった場合も、15 秒以内にブロック
- 設定は端末内（SharedPreferences）に保存。再起動後も有効（ユーザー補助サービスはシステムが自動で再起動します）

## 制限中の解除について

設定画面の「制限中の解除」で選べます。

| モード | ブロック画面 | 制限時間中の設定変更 |
|---|---|---|
| **解除なし**（初期値） | 「ホームに戻る」のみ | アプリの**追加だけ**可能。時刻変更・削除・モード変更はできない |
| **パスコード** | パスコード入力で N 分だけ一時解除（5/10/15/30/60 分から選択、初期値 15 分） | パスコード入力で変更可能 |

- 制限時間外は、どちらのモードでも自由に設定を変えられます。
- パスコードは 4 桁以上の数字で、ハッシュ化して保存します。
- **抜け道について**: 端末の設定アプリからユーザー補助サービスをオフにする、App Limiter をアンインストールする、といった操作は防げません。自分を律するためのツールという前提です。

## インストール手順

1. GitHub の **Actions** タブ → 最新の「Build APK」実行 → **Artifacts** の `AppLimiter-apk` をダウンロードし、zip を展開
2. APK を Pixel に転送して開き、インストール（「提供元不明のアプリ」の許可が必要）
3. Android 13 以降は、サイドロードしたアプリのユーザー補助が既定で制限されています。
   **設定 → アプリ → App Limiter → 右上の︙ → 「制限付き設定を許可」** を先に行ってください
4. App Limiter を開き、「ユーザー補助設定を開く」→ **ダウンロードしたアプリ → App Limiter（アプリ制限）** をオン
5. 「アプリを追加」から対象を選び、各アプリをタップして時刻を設定

## 署名鍵の設定（推奨）

Secrets を設定しない場合、ビルドのたびに異なるデバッグ鍵で署名されるため、**新しい APK を上書きインストールできません**（いったんアンインストールが必要＝設定が消える）。
固定の鍵で署名するには、一度だけ以下を行います。

```sh
keytool -genkeypair -v -keystore applimiter.jks -alias applimiter \
  -keyalg RSA -keysize 2048 -validity 36500
base64 -w0 applimiter.jks > applimiter.jks.b64   # macOS は: base64 -i applimiter.jks
```

リポジトリの **Settings → Secrets and variables → Actions** に登録:

| 名前 | 値 |
|---|---|
| `KEYSTORE_BASE64` | `applimiter.jks.b64` の中身 |
| `SIGNING_STORE_PASSWORD` | キーストアのパスワード |
| `SIGNING_KEY_ALIAS` | `applimiter` |
| `SIGNING_KEY_PASSWORD` | 鍵のパスワード（未指定ならストアと同じ） |

`applimiter.jks` はリポジトリにコミットせず、手元に保管してください。

## ビルド（ローカル）

Android SDK と JDK 17 があれば:

```sh
./gradlew testDebugUnitTest assembleRelease
# → app/build/outputs/apk/release/app-release.apk
```

## 構成

| ファイル | 役割 |
|---|---|
| `LimiterAccessibilityService.kt` | 前面アプリの検知（`TYPE_WINDOW_STATE_CHANGED` + 15 秒ごとの確認）とブロック |
| `BlockActivity.kt` | ブロック画面・パスコードによる一時解除 |
| `LimiterStore.kt` | 設定の保存と判定 |
| `Schedule.kt` | 時間帯判定（ユニットテストあり） |
| `ui/` | Jetpack Compose の画面 |
