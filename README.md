# 読書メモキャプチャ

本のページを無音で撮影し、選んだ部分を Notion の読書メモに追記する PWA（Pixel 向け）。

## 進み具合

- [x] ステップ1：無音撮影の確認（Pixelで確認済み）
- [ ] ステップ2：文字起こし（準備手順：[docs/setup-step2.md](docs/setup-step2.md)）

## ファイル

- `index.html`：PWA本体（GitHub Pagesで公開）
- `gas/Code.gs`：中継（Google Apps Script）の本体。GASからGitHub Pages経由で読み込まれる
- `gas/loader.gs`：GASのエディタに貼る1行。APIキーはGASのスクリプトプロパティにだけ置く

## ステップ1「無音撮影の確認」（完了）

`index.html` は、カメラ映像（getUserMedia）から1コマを canvas に切り出すだけのテストページです。
カメラアプリや `<input capture>` を使わないので、シャッター音は出ない想定です。

### 公開方法（GitHub Pages）

カメラは https でないと動かないため、GitHub Pages で開きます。

1. リポジトリの Settings → Pages
2. Source を「Deploy from a branch」、Branch をこのページがあるブランチ・`/ (root)` にする
3. 表示された `https://<ユーザー名>.github.io/<リポジトリ名>/` を Pixel の Chrome で開く

### Pixel で確かめること

- [ ] 「カメラを起動」で背面カメラが映る（初回はカメラの許可を求められる）
- [ ] 白い丸ボタンで撮影したとき、**音が鳴らない**（マナーモード以外でも確認）
- [ ] 画面下の表示で取り込み解像度を確認（例：3840×2160 など）
- [ ] 「等倍で見る」で、OCR に送る想定のサイズ（長辺1600px）でも文字が読める
- [ ] 映像をタップするとピントが合う（端末が対応している場合のみ）

音が鳴る、または文字が読めない場合は、ここで方針を見直します。
