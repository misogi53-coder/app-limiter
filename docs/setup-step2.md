# ステップ2 準備手順：文字起こし（Gemini + GAS）

所要時間：15分ほど。スマホだけでできます。

## 1. Gemini の APIキーを発行する

1. https://aistudio.google.com/apikey を開き、Googleアカウントでログインする
2. 「APIキーを作成」を押す（プロジェクトを聞かれたら新規作成でよい）
3. 表示されたキー（`AIza…` で始まる文字列）をコピーして控える
   - このキーは他人に見せない。チャットにも貼らない

## 2. 合言葉を作る

1. Pixel で `https://misogi53-coder.github.io/app-limiter/` を開く
2. 右上の ⚙ →「合言葉を作る」→「コピー」
3. 自分宛てのメモなどに貼って、パソコンでも使えるようにする
   - まだ「保存」は押さなくてよい（URLは手順4で入れる）

## 3. GAS のプロジェクトを作る

スマホのエディタは、長いコードを貼ると字下げや括弧が崩れて保存できません。
そこで GAS には **1行だけ** 貼り、本体のコードは GitHub Pages の [`gas/Code.gs`](../gas/Code.gs) から毎回読み込みます。
コードを直すときも GitHub 側を直すだけで済み、GAS をさわり直す必要がありません。

1. ブラウザで `https://misogi53-coder.github.io/app-limiter/gas/Code.gs` を開き、コードの文字が表示されることを確かめる
2. https://script.google.com で「新しいプロジェクト」を作り、名前を「読書メモキャプチャ」などにする
3. エディタの中身をすべて消す（長押し →「すべて選択」→ 削除）
4. 次の1行をコピーして貼り付ける（[`gas/loader.gs`](../gas/loader.gs) と同じ内容）

   ```
   var SRC='https://misogi53-coder.github.io/app-limiter/gas/Code.gs';function load_(){return eval(UrlFetchApp.fetch(SRC).getContentText()+';({doPost:doPost,doGet:doGet,testSetup:testSetup})')}function doPost(e){return load_().doPost(e)}function doGet(e){return load_().doGet(e)}function testSetup(){load_().testSetup()}
   ```

5. ツールバーのフロッピーディスクのアイコンで保存する。「変更が保存されていません」の表示が消えればOK
   - 保存できないときは、行の最後が `testSetup()}` で終わっているか、余分な `)` や `}` が増えていないか確かめる
6. 左の歯車「プロジェクトの設定」→ 一番下「スクリプト プロパティ」→「スクリプト プロパティを追加」で次の値を入れて「保存」

   | プロパティ | 値 |
   | --- | --- |
   | `APP_TOKEN` | 手順2の合言葉 |
   | `GEMINI_API_KEY` | 手順1のAPIキー |
   | `GEMINI_MODEL` | 省略可。入れなければ `gemini-flash-latest`（最新のFlash系） |

7. エディタに戻り、上の関数選択で `testSetup` を選んで「実行」
   - 初回は「承認が必要です」→ 自分のアカウントを選ぶ →「このアプリは Google で確認されていません」と出たら
     「詳細」→「（安全ではないページ）に移動」→「許可」。自分で書いたスクリプトなので問題ない
   - 「実行ログ」に `Gemini 応答（200）` と出れば成功

注意：この方式では、GitHub リポジトリの `gas/Code.gs` がそのまま実行されます。リポジトリに書き込めるのは自分だけにしておいてください。

## 4. ウェブアプリとして公開する

1. 右上「デプロイ」→「新しいデプロイ」
2. 「種類の選択」の歯車 →「ウェブアプリ」
3. 次のように設定して「デプロイ」
   - 次のユーザーとして実行：**自分**
   - アクセスできるユーザー：**全員**
4. 表示された「ウェブアプリ」のURL（`https://script.google.com/macros/s/…/exec`）をコピー

「全員」にしても、合言葉が合わないリクエストには何も返さないので、キーが使われることはありません。

## 5. PWA に設定する

1. Pixel でアプリを開き、右上 ⚙
2. 「中継（GAS）のURL」に手順4のURL、「合言葉」に手順2の合言葉（作ったままなら入っている）
3. 「接続テスト」→「つながりました」と出たら「保存」
4. 本のページを撮って「文字起こしへ」

## うまくいかないとき

| 表示 | 対処 |
| --- | --- |
| 合言葉が一致しません | PWAの合言葉とGASの `APP_TOKEN` を見比べる（前後の空白に注意） |
| 中継の応答を読めませんでした | URLが `/exec` で終わっているか、アクセスが「全員」か確認 |
| Gemini API エラー（400/403） | `GEMINI_API_KEY` を確認。`testSetup` のログも見る |
| Geminiが混み合っています（503） | Gemini側の一時的な混雑。自動で2回再試行し、予備モデル `gemini-flash-lite-latest` にも切り替えるが、それでも駄目なら少し待って再送 |
| Gemini API エラー（404） | `GEMINI_MODEL` のモデル名が間違っている。消して既定値に戻す |
| 引用制限で出力を止めました（RECITATION） | Geminiが著作物の長い再現を止めた。撮る範囲を狭めて試す |

## GASのコードを直したとき

本体は GitHub の `gas/Code.gs` から毎回読み込むので、GAS 側の作業はいらない（GitHub Pages への反映に数分かかる）。
GAS に貼った1行を変えたときだけ、「デプロイ」→「デプロイを管理」→ 鉛筆アイコン →「バージョン：新バージョン」→「デプロイ」。
