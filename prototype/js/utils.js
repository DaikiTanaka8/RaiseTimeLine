'use strict';

/**
 * API のエラーを表す（機能要件 4章「エラー応答の共通形式」を模したもの）。
 * status: HTTP ステータス相当（0 は通信失敗）
 */
class ApiError extends Error {
  constructor(status, message, fieldErrors = []) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

const U = (() => {
  const ESC = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };

  /** XSS 対策：ユーザー入力は必ずこれを通してから HTML に埋め込む */
  const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ESC[c]);

  /** 改行コードを \n に揃える（R01: 改行は 1 文字） */
  const normalizeNewlines = (s) => String(s ?? '').replace(/\r\n?/g, '\n');

  /** 前後の空白をトリムした本文 */
  const cleanText = (s) => normalizeNewlines(s).trim();

  /** 文字数（サロゲートペアの絵文字も 1 文字として数える） */
  const countChars = (s) => Array.from(cleanText(s)).length;

  const pad = (n) => String(n).padStart(2, '0');

  /** R13: 画面ではブラウザのタイムゾーンで表示 */
  function formatAbsolute(iso, withSeconds = false) {
    const d = new Date(iso);
    const base = `${d.getFullYear()}/${pad(d.getMonth() + 1)}/${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
    return withSeconds ? `${base}:${pad(d.getSeconds())}` : base;
  }

  function formatRelative(iso) {
    const d = new Date(iso);
    const sec = (Date.now() - d.getTime()) / 1000;
    if (sec < 60) return 'たった今';
    if (sec < 3600) return `${Math.floor(sec / 60)}分前`;
    if (sec < 86400) return `${Math.floor(sec / 3600)}時間前`;
    if (sec < 86400 * 7) return `${Math.floor(sec / 86400)}日前`;
    const now = new Date();
    return d.getFullYear() === now.getFullYear()
      ? `${d.getMonth() + 1}月${d.getDate()}日`
      : `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日`;
  }

  function formatDate(iso) {
    const d = new Date(iso);
    return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日`;
  }

  function debounce(fn, ms) {
    let t;
    return (...args) => {
      clearTimeout(t);
      t = setTimeout(() => fn(...args), ms);
    };
  }

  function truncate(s, n) {
    const chars = Array.from(String(s ?? ''));
    return chars.length > n ? chars.slice(0, n).join('') + '…' : chars.join('');
  }

  /** file:// でも使えるよう crypto.randomUUID に頼らない UUID 生成 */
  function uuid() {
    const b = new Uint8Array(16);
    crypto.getRandomValues(b);
    b[6] = (b[6] & 0x0f) | 0x40;
    b[8] = (b[8] & 0x3f) | 0x80;
    const h = Array.from(b, (x) => x.toString(16).padStart(2, '0')).join('');
    return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
  }

  /* ---------------- 画像（F12） ---------------- */

  const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
  const ACCEPT = 'image/jpeg,image/png,image/gif,image/webp';

  /**
   * 拡張子ではなく先頭バイト（マジックナンバー）で形式を判定する。
   * 拡張子だけ .jpg にした pdf などは null になる。
   */
  async function detectImageType(file) {
    const b = new Uint8Array(await file.slice(0, 12).arrayBuffer());
    const ascii = (from, to) => String.fromCharCode(...b.slice(from, to));
    if (b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff) return 'image/jpeg';
    if (b[0] === 0x89 && ascii(1, 4) === 'PNG' && b[4] === 0x0d && b[5] === 0x0a && b[6] === 0x1a && b[7] === 0x0a) return 'image/png';
    if (ascii(0, 6) === 'GIF87a' || ascii(0, 6) === 'GIF89a') return 'image/gif';
    if (ascii(0, 4) === 'RIFF' && ascii(8, 12) === 'WEBP') return 'image/webp';
    return null;
  }

  function loadImage(src) {
    return new Promise((resolve, reject) => {
      const img = new Image();
      img.onload = () => resolve(img);
      img.onerror = () => reject(new Error('画像を読み込めませんでした'));
      img.src = src;
    });
  }

  /**
   * localStorage の容量に収めるため、長辺 maxSide px の JPEG data URL に縮小する。
   * （本番では元画像を S3 に保存する。ここはモック専用の都合）
   */
  async function resizeToDataUrl(file, maxSide) {
    const url = URL.createObjectURL(file);
    try {
      const img = await loadImage(url);
      const scale = Math.min(1, maxSide / Math.max(img.naturalWidth, img.naturalHeight));
      const w = Math.max(1, Math.round(img.naturalWidth * scale));
      const h = Math.max(1, Math.round(img.naturalHeight * scale));
      const canvas = document.createElement('canvas');
      canvas.width = w;
      canvas.height = h;
      const ctx = canvas.getContext('2d');
      ctx.fillStyle = '#ffffff';
      ctx.fillRect(0, 0, w, h);
      ctx.drawImage(img, 0, 0, w, h);
      return canvas.toDataURL('image/jpeg', 0.85);
    } finally {
      URL.revokeObjectURL(url);
    }
  }

  /* ---------------- 既定アイコン・シード画像（SVG） ---------------- */

  const PALETTE = [
    ['#5b7cfa', '#7f5af0'], ['#f2994a', '#eb5757'], ['#27ae60', '#2d9cdb'],
    ['#e056a0', '#f2994a'], ['#0fb9b1', '#3867d6'], ['#8854d0', '#eb3b5a'],
    ['#20bf6b', '#0fb9b1'], ['#fa8231', '#f7b731'],
  ];

  const svgUrl = (svg) => 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svg);

  /** アイコン未設定ユーザーの既定アイコン（表示名の頭文字） */
  function defaultAvatar(displayName, id) {
    const [c1, c2] = PALETTE[(id || 0) % PALETTE.length];
    const ch = esc(Array.from(String(displayName || '?').trim())[0] || '?');
    return svgUrl(
      `<svg xmlns="http://www.w3.org/2000/svg" width="96" height="96" viewBox="0 0 96 96">` +
      `<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="${c1}"/><stop offset="1" stop-color="${c2}"/></linearGradient></defs>` +
      `<rect width="96" height="96" fill="url(#g)"/>` +
      `<text x="48" y="50" font-family="'Hiragino Sans','Noto Sans JP',sans-serif" font-size="42" font-weight="700" fill="#fff" text-anchor="middle" dominant-baseline="central">${ch}</text></svg>`
    );
  }

  /** シード投稿用のイラスト画像 */
  function sceneImage(label, variant) {
    const [c1, c2] = PALETTE[variant % PALETTE.length];
    const shapes = [
      `<circle cx="640" cy="130" r="70" fill="#fff" opacity=".85"/><path d="M0 420 L220 230 L380 360 L520 250 L800 430 L800 500 L0 500Z" fill="#fff" opacity=".35"/>`,
      `<rect x="90" y="110" width="250" height="170" rx="18" fill="#fff" opacity=".85"/><rect x="380" y="160" width="330" height="200" rx="18" fill="#fff" opacity=".45"/>`,
      `<circle cx="200" cy="260" r="120" fill="#fff" opacity=".35"/><circle cx="520" cy="200" r="90" fill="#fff" opacity=".6"/><circle cx="640" cy="360" r="60" fill="#fff" opacity=".8"/>`,
      `<path d="M80 380 Q 260 120 400 300 T 720 160" stroke="#fff" stroke-width="22" fill="none" opacity=".8" stroke-linecap="round"/>`,
    ][variant % 4];
    return svgUrl(
      `<svg xmlns="http://www.w3.org/2000/svg" width="800" height="500" viewBox="0 0 800 500">` +
      `<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="${c1}"/><stop offset="1" stop-color="${c2}"/></linearGradient></defs>` +
      `<rect width="800" height="500" fill="url(#g)"/>${shapes}` +
      `<text x="40" y="465" font-family="'Hiragino Sans','Noto Sans JP',sans-serif" font-size="34" font-weight="700" fill="#fff">${esc(label)}</text></svg>`
    );
  }

  return {
    esc, normalizeNewlines, cleanText, countChars,
    formatAbsolute, formatRelative, formatDate,
    debounce, truncate, uuid,
    MAX_IMAGE_BYTES, ACCEPT, detectImageType, resizeToDataUrl,
    defaultAvatar, sceneImage,
  };
})();
