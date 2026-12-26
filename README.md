# Mimi — Android ローカルLLMアプリ

Android 上で **Qwen3.5-4B (Q4_K_M)** と **Qwen3.5-2B (Q6_K / Q8_0) + mmproj-F16.gguf** を組み合わせて動かすローカルLLMチャットアプリです。

## 主な機能

- **2モデル自動切り替え構成**
  - メイン推論・会話・RAG・自己検証: `bartowski/Qwen_Qwen3.5-4B-GGUF` (`Q4_K_M`)
  - 画像読み込み (Vision / OCR): `Qwen3.5-2B` (`Q6_K` または `Q8_0`) + `mmproj-F16.gguf`
  - 画像添付時は自動で 2B+mmproj に切り替え → 解析後に 4B へ戻って回答します
- **Thinking（思考プロセス）表示**
  - `<think>...</think>` をリアルタイムに分離し、折りたたみパネルで表示
  - ON/OFF 切り替え・完了後の自動折りたたみ設定に対応
- **Web検索**
  - チャット画面のチップからワンタップで ON/OFF
  - DuckDuckGo 検索＋本文抽出を行い、出典チップ付きで回答
- **ローカル RAG**
  - 「ナレッジ」タブから `.txt` / `.md` ファイルやメモを追加
  - SQLite にチャンク保存し、BM25 風のスコアで関連箇所を自動取得
- **自己反省・検証ループ**
  - `Draft → Verify → Revise` のループで回答をチェック・改善
  - 最大検証回数（1〜3回）を設定可能
- **固定署名による APK ビルド**
  - 開発用の固定 Keystore (`app/signing/mimi-dev.p12`) を同梱しているため、上書きインストールが可能
  - 公開時は環境変数 (`ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`) で本番用キーへ差し替え可能

## APK のビルド・取得（GitHub Actions + GitHub CLI）

```bash
# ワークフローを手動実行（UI/スタブ高速ビルド）
gh workflow run build-apk.yml

# llama.cpp を組み込んだフルビルドを実行
gh workflow run build-apk.yml -f include_llama_cpp=true

# 実行状況を確認
gh run list --workflow=build-apk.yml

# 成果物の APK をダウンロード
gh run download --name mimi-release-apk
```
