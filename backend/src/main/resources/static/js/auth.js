// 仮画面（React 実装時に static/ ごと削除する）で共通に使う API 呼び出し
'use strict';

/**
 * API を呼ぶ。Cookie は同一オリジンなので自動で送られる。
 * @returns {Promise<{status: number, body: any}>}
 */
async function callApi(method, path, data) {
  const options = { method, credentials: 'same-origin', headers: {} };
  if (data !== undefined) {
    options.headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(data);
  }
  const res = await fetch('/api' + path, options);
  const text = await res.text();
  return { status: res.status, body: text ? JSON.parse(text) : null };
}

/** 項目ごとのエラー表示（<p data-error-for="email"> など）をすべて消す。 */
function clearErrors(form) {
  form.querySelectorAll('[data-error-for]').forEach((el) => { el.textContent = ''; });
}

/** API のエラー応答を画面に表示する。項目に紐づかないものは data-error-for="_" に出す。 */
function showErrors(form, body) {
  const fieldErrors = (body && body.fieldErrors) || [];
  fieldErrors.forEach((e) => {
    const el = form.querySelector(`[data-error-for="${e.field}"]`);
    if (el) el.textContent = e.message;
  });
  if (fieldErrors.length === 0) {
    form.querySelector('[data-error-for="_"]').textContent =
      (body && body.message) || 'エラーが発生しました';
  }
}

/** フォームの入力値をオブジェクトにする。 */
function formValues(form) {
  return Object.fromEntries(new FormData(form).entries());
}
