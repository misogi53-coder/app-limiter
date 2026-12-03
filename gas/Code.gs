/**
 * 読書メモキャプチャ 中継（Google Apps Script ウェブアプリ）
 *
 * APIキーはすべてスクリプトプロパティに置き、PWAには持たせない。
 * 入口は doPost の1つだけ。リクエストは text/plain の JSON 文字列で受け取る。
 *
 * スクリプトプロパティ：
 *   APP_TOKEN       PWAと共有する合言葉（必須）
 *   GEMINI_API_KEY  Google AI Studio のAPIキー（必須）
 *   GEMINI_MODEL    使うモデル名（省略時 gemini-flash-latest）
 */

var DEFAULT_MODEL = 'gemini-flash-latest';
var MAX_IMAGES = 4;

function doPost(e) {
  try {
    var req = JSON.parse((e && e.postData && e.postData.contents) || '{}');
    var props = PropertiesService.getScriptProperties();
    var appToken = props.getProperty('APP_TOKEN');
    if (!appToken) return reply_({ ok: false, error: 'GAS側に APP_TOKEN が設定されていません' });
    if (req.token !== appToken) return reply_({ ok: false, error: '合言葉が一致しません' });

    switch (req.action) {
      case 'ping':
        return reply_({ ok: true, model: props.getProperty('GEMINI_MODEL') || DEFAULT_MODEL });
      case 'ocr':
        return reply_(ocr_(req.images, props));
      default:
        return reply_({ ok: false, error: '不明な action です: ' + req.action });
    }
  } catch (err) {
    return reply_({ ok: false, error: String(err && err.message || err) });
  }
}

function doGet() {
  return reply_({ ok: true, message: '読書メモキャプチャの中継は動いています' });
}

function reply_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

// ---------------------------------------------------------------- OCR

var OCR_PROMPT = [
  'あなたは書籍ページの文字起こし係です。添付した画像は本のページを撮影したもので、撮った順に並んでいます。',
  '次のルールを厳守して、本文を書き起こしてください。',
  '',
  '1. 本文を一字一句そのまま書き起こす。言い換え、要約、誤字の修正、句読点の追加はしない。',
  '2. 縦書き・横書きの両方に対応し、人が読む順に並べる。縦書きは右の行から左の行へ読む。画像が複数ある場合は撮った順につなげる。',
  '3. 柱（ページ上部や欄外の章タイトル）、ノンブル以外の欄外の文字、ルビ（ふりがな）は除く。',
  '4. ページ番号（ノンブル）は page に入れる。複数ページ写っていれば「308-309」のように最初と最後をハイフンでつなぐ。読めなければ空文字にする。',
  '5. 段落の区切りは保ち、paragraphs の1要素を1段落にする。行末の改行は詰めて1行にする。',
  '6. ページをまたいで途中で切れた段落は、次の画像の続きとつなげて1段落にする。',
  '7. 写っていない・読めない文字は推測せず「〓」にする。',
  '',
  '出力は JSON のみ：{"page": "52", "paragraphs": ["…", "…"]}'
].join('\n');

function ocr_(images, props) {
  if (!images || !images.length) return { ok: false, error: '画像がありません' };
  if (images.length > MAX_IMAGES) return { ok: false, error: '画像は最大' + MAX_IMAGES + '枚までです' };

  var apiKey = props.getProperty('GEMINI_API_KEY');
  if (!apiKey) return { ok: false, error: 'GAS側に GEMINI_API_KEY が設定されていません' };
  var model = props.getProperty('GEMINI_MODEL') || DEFAULT_MODEL;

  var parts = images.map(function (b64) {
    return { inline_data: { mime_type: 'image/jpeg', data: b64 } };
  });
  parts.push({ text: OCR_PROMPT });

  var body = {
    contents: [{ role: 'user', parts: parts }],
    generationConfig: {
      temperature: 0,
      responseMimeType: 'application/json',
      responseSchema: {
        type: 'OBJECT',
        properties: {
          page: { type: 'STRING' },
          paragraphs: { type: 'ARRAY', items: { type: 'STRING' } }
        },
        required: ['page', 'paragraphs']
      }
    }
  };

  var res = UrlFetchApp.fetch(
    'https://generativelanguage.googleapis.com/v1beta/models/' + encodeURIComponent(model) + ':generateContent',
    {
      method: 'post',
      contentType: 'application/json',
      headers: { 'x-goog-api-key': apiKey },
      payload: JSON.stringify(body),
      muteHttpExceptions: true
    }
  );

  var code = res.getResponseCode();
  var data;
  try { data = JSON.parse(res.getContentText()); } catch (_) { data = null; }
  if (code !== 200) {
    var msg = data && data.error && data.error.message || res.getContentText().slice(0, 300);
    return { ok: false, error: 'Gemini API エラー（' + code + '）：' + msg };
  }

  if (data.promptFeedback && data.promptFeedback.blockReason) {
    return { ok: false, error: 'Geminiが処理を断りました（' + data.promptFeedback.blockReason + '）' };
  }
  var cand = data.candidates && data.candidates[0];
  if (!cand) return { ok: false, error: 'Geminiから結果が返りませんでした' };
  if (cand.finishReason === 'RECITATION') {
    return { ok: false, error: 'Geminiが著作物の引用制限で出力を止めました（RECITATION）。範囲を狭めて撮り直してください' };
  }

  var text = (cand.content && cand.content.parts || [])
    .filter(function (p) { return p.text && !p.thought; })
    .map(function (p) { return p.text; })
    .join('');
  var parsed;
  try { parsed = JSON.parse(text); } catch (_) {
    return { ok: false, error: '結果を読み取れませんでした（finishReason: ' + cand.finishReason + '）' };
  }

  return {
    ok: true,
    page: String(parsed.page || ''),
    paragraphs: (parsed.paragraphs || []).map(String).filter(function (s) { return s.trim() !== ''; })
  };
}

// ---------------------------------------------------------------- 設定確認用

/**
 * エディタから実行して、設定とGeminiへの接続を確かめる。
 * 初回はここで外部サービスへの接続の許可を求められる。
 */
function testSetup() {
  var props = PropertiesService.getScriptProperties();
  ['APP_TOKEN', 'GEMINI_API_KEY'].forEach(function (k) {
    Logger.log(k + '：' + (props.getProperty(k) ? '設定あり' : '★未設定★'));
  });
  var model = props.getProperty('GEMINI_MODEL') || DEFAULT_MODEL;
  Logger.log('GEMINI_MODEL：' + model);

  var res = UrlFetchApp.fetch(
    'https://generativelanguage.googleapis.com/v1beta/models/' + encodeURIComponent(model) + ':generateContent',
    {
      method: 'post',
      contentType: 'application/json',
      headers: { 'x-goog-api-key': props.getProperty('GEMINI_API_KEY') || '' },
      payload: JSON.stringify({ contents: [{ parts: [{ text: '「接続できました」とだけ返してください' }] }] }),
      muteHttpExceptions: true
    }
  );
  Logger.log('Gemini 応答（' + res.getResponseCode() + '）：' + res.getContentText().slice(0, 300));
}
