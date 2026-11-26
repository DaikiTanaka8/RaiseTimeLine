'use strict';

/** アプリ全体（ルーティング・レイアウト・画面をまたぐ操作） */
const App = {
  me: null,
  routeToken: 0,
  routeCount: 0,
  homeTab: 'all',
  lastSearch: '',
  cleanups: [],

  onCleanup(fn) { this.cleanups.push(fn); },

  go(hash, replace = false) {
    if (location.hash === hash) { route(); return; }
    if (replace) location.replace(hash);
    else location.hash = hash;
  },

  route() { route(); },

  setTitle(title) { document.title = title ? `${title} / RaiseTimeLine` : 'RaiseTimeLine'; },

  handleError(err) {
    if (err.status === 401) {
      this.me = null;
      C.toast('ログインしてください', 'error');
      this.go('#/login', true);
      return;
    }
    C.toast(err.message || 'エラーが発生しました', 'error');
  },

  /** レイアウト（ログイン後: 'app' / 未ログイン: 'auth'）を用意して、メイン領域を返す */
  mount(layout, navKey, title) {
    const root = document.getElementById('root');
    if (root.dataset.layout !== layout) {
      root.innerHTML = layout === 'app' ? appShell() : authShell();
      root.dataset.layout = layout;
    }
    root.querySelectorAll('[data-nav]').forEach((a) => a.classList.toggle('active', a.dataset.nav === navKey));
    this.setTitle(title);
    const main = root.querySelector('#main');
    main.innerHTML = '';
    window.scrollTo(0, 0);
    return main;
  },

  /** ナビゲーションのアイコン・表示名を作り直す（プロフィール保存後など） */
  refreshShell() { document.getElementById('root').dataset.layout = ''; },

  setCommentCount(postId, n) {
    document.querySelectorAll(`[data-comment-count-for="${postId}"]`).forEach((el) => { el.textContent = n; });
  },
};

/* ================= レイアウト ================= */

function appShell() {
  const me = App.me;
  const ICON = C.ICON;
  const mine = C.userLink(me);
  return `
    <div class="layout">
      <aside class="sidebar">
        <a class="brand" href="#/">RaiseTimeLine</a>
        <nav class="nav" aria-label="メインナビゲーション">
          <a data-nav="home" href="#/">${ICON.home}<span>ホーム</span></a>
          <a data-nav="search" href="#/search">${ICON.search}<span>ユーザーを探す</span></a>
          <a data-nav="profile" href="${mine}">${ICON.user}<span>プロフィール</span></a>
          <button type="button" data-action="logout">${ICON.logout}<span>ログアウト</span></button>
        </nav>
        <a class="me-chip" href="${mine}">
          ${C.avatar(me, 'sm')}
          <span><b>${U.esc(me.displayName)}</b><small>@${U.esc(me.handle)}</small></span>
        </a>
      </aside>
      <main id="main" class="main"></main>
      <aside class="rightbar">
        <section class="card about">
          <h2>このプロトタイプについて</h2>
          <p>要件定義書・機能定義書（F01〜F15）をもとにした画面モックです。サーバーや DB は使わず、データはこのブラウザ（localStorage）にだけ保存されます。</p>
          <ul class="points">
            <li>閲覧数（インプレッション）は表示も保存もしません</li>
            <li>リポスト・引用の機能はありません</li>
          </ul>
        </section>
        ${demoTools()}
      </aside>
    </div>`;
}

function authShell() {
  return `
    <div class="auth-layout">
      <main id="main" class="auth-main"></main>
      <footer class="auth-foot">${demoTools(true)}</footer>
    </div>`;
}

function demoTools(compact = false) {
  return `
    <section class="card demo-tools ${compact ? 'compact' : ''}">
      <h2>デモ用の操作</h2>
      <label class="switch">
        <input type="checkbox" data-action="toggle-fail" ${api.isNetworkFailing() ? 'checked' : ''}>
        <span>通信エラーを発生させる</span>
      </label>
      <p class="muted small">ON にすると API 呼び出しが失敗します（いいねが元に戻る動き・再試行ボタンの確認用）</p>
      <button type="button" class="btn btn-outline btn-block" data-action="reset">デモデータをリセット</button>
    </section>`;
}

/* ================= ルーティング（画面設計 1章のパスをハッシュで再現） ================= */

const ROUTES = [
  { re: /^\/login$/, view: 'login', auth: false },
  { re: /^\/signup$/, view: 'signup', auth: false },
  { re: /^\/$/, view: 'home', auth: true },
  { re: /^\/posts\/(\d+)$/, view: 'postDetail', auth: true, params: (m) => ({ id: Number(m[1]) }) },
  { re: /^\/users\/([^/]+)\/(following|followers)$/, view: 'follows', auth: true, params: (m) => ({ handle: decodeURIComponent(m[1]), tab: m[2] }) },
  { re: /^\/users\/([^/]+)$/, view: 'profile', auth: true, params: (m) => ({ handle: decodeURIComponent(m[1]) }) },
  { re: /^\/settings\/profile$/, view: 'settings', auth: true },
  { re: /^\/search$/, view: 'search', auth: true },
];

function route() {
  App.cleanups.splice(0).forEach((fn) => { try { fn(); } catch (e) { /* noop */ } });
  App.routeToken++;
  App.routeCount++;
  document.getElementById('modal-root').innerHTML = '';
  App.me = api.currentUser(); // GET /auth/me 相当

  const path = (location.hash.replace(/^#/, '') || '/').split('?')[0];
  const r = ROUTES.find((x) => x.re.test(path));
  if (!r) { Views.notFound(); return; }
  // 未ログインで「必要」な画面 → S01、ログイン済みで S01・S02 → S03
  if (r.auth && !App.me) { App.go('#/login', true); return; }
  if (!r.auth && App.me) { App.go('#/', true); return; }
  let params = {};
  try {
    params = r.params ? r.params(path.match(r.re)) : {};
  } catch (e) {
    Views.notFound();
    return;
  }
  Views[r.view](params);
}

/* ================= 画面をまたぐ操作（イベント委譲） ================= */

function closeMenus(except) {
  document.querySelectorAll('.menu:not([hidden])').forEach((m) => { if (m !== except) m.hidden = true; });
}

/* ---- いいね（F11）：楽観的更新 ---- */

const likeInFlight = new Set();

function setLikeUI(postId, liked, count) {
  document.querySelectorAll(`[data-action="like"][data-post-id="${postId}"]`).forEach((b) => {
    b.classList.toggle('liked', liked);
    b.setAttribute('aria-pressed', String(liked));
    b.title = liked ? 'いいねを取り消す' : 'いいね';
    b.querySelector('.heart').innerHTML = liked ? C.ICON.heartFill : C.ICON.heart;
    b.querySelector('.count').textContent = count;
  });
}

function removePostCards(postId) {
  document.querySelectorAll(`.post-card[data-post-id="${postId}"]`).forEach((el) => el.remove());
}

async function toggleLike(btn) {
  const id = Number(btn.dataset.postId);
  if (likeInFlight.has(id)) return;
  likeInFlight.add(id);
  const liked = btn.classList.contains('liked');
  const count = Number(btn.querySelector('.count').textContent);
  setLikeUI(id, !liked, count + (liked ? -1 : 1)); // 押した瞬間に画面を更新
  if (!liked) {
    btn.classList.add('pop');
    setTimeout(() => btn.classList.remove('pop'), 350);
  }
  try {
    const r = liked ? await api.unlike(id) : await api.like(id);
    setLikeUI(id, r.likedByMe, r.likeCount); // サーバーの値で上書き
  } catch (err) {
    setLikeUI(id, liked, count); // 失敗したら元に戻す
    if (err.status === 404) {
      if (document.querySelector(`.post-card.detail[data-post-id="${id}"]`)) Views.notFound();
      else removePostCards(id);
      C.toast('投稿が見つかりません', 'error');
    } else if (err.status === 401) {
      App.handleError(err);
    } else {
      C.toast('いいねできませんでした', 'error');
    }
  } finally {
    likeInFlight.delete(id);
  }
}

/* ---- フォロー（F13） ---- */

const followInFlight = new Set();

function setFollowUI(handle, on) {
  document.querySelectorAll(`.follow-btn[data-handle="${handle}"]`).forEach((b) => {
    b.outerHTML = C.followButton({ id: -1, handle, followedByMe: on });
  });
}

async function toggleFollow(btn) {
  const handle = btn.dataset.handle;
  if (followInFlight.has(handle)) return;
  followInFlight.add(handle);
  const following = btn.dataset.following === '1';
  setFollowUI(handle, !following);
  try {
    const r = following ? await api.unfollow(handle) : await api.follow(handle);
    setFollowUI(handle, r.followedByMe);
    document.querySelectorAll(`[data-follower-count-for="${handle}"]`).forEach((el) => { el.textContent = r.followerCount; });
  } catch (err) {
    setFollowUI(handle, following);
    if (err.status === 401) App.handleError(err);
    else C.toast(err.status === 0 ? '操作に失敗しました' : err.message, 'error');
  } finally {
    followInFlight.delete(handle);
  }
}

/* ---- 本文のインライン編集（投稿 F06・コメント F10 共通） ---- */

function openInlineEditor(card, { max, allowEmpty, hint, onSave }) {
  if (card.querySelector('.inline-editor')) return;
  const bodyEl = card.querySelector('.post-body');
  const original = bodyEl.hidden ? '' : bodyEl.textContent;
  bodyEl.hidden = true;
  bodyEl.insertAdjacentHTML('afterend', `
    <div class="inline-editor">
      <textarea rows="3" aria-label="本文を編集">${U.esc(original)}</textarea>
      <small class="field-error"></small>
      <div class="editor-bar">
        ${hint ? `<small class="hint">${hint}</small>` : '<span></span>'}
        <span class="bar-right">
          <span class="counter"></span>
          <button type="button" class="btn btn-ghost" data-ed="cancel">キャンセル</button>
          <button type="button" class="btn btn-primary" data-ed="save">保存</button>
        </span>
      </div>
    </div>`);
  const ed = card.querySelector('.inline-editor');
  const ta = ed.querySelector('textarea');
  const counter = ed.querySelector('.counter');
  const save = ed.querySelector('[data-ed="save"]');
  const errEl = ed.querySelector('.field-error');
  const update = () => {
    const n = U.countChars(ta.value);
    counter.textContent = `${n}/${max}`;
    counter.classList.toggle('over', n > max);
    save.disabled = n > max || (n === 0 && !allowEmpty);
    ta.style.height = 'auto';
    ta.style.height = `${ta.scrollHeight}px`;
  };
  ta.addEventListener('input', () => { errEl.textContent = ''; update(); });
  update();
  ta.focus();
  ta.setSelectionRange(ta.value.length, ta.value.length);

  ed.querySelector('[data-ed="cancel"]').addEventListener('click', () => {
    ed.remove();
    bodyEl.hidden = original === '';
  });
  save.addEventListener('click', async () => {
    save.disabled = true;
    save.textContent = '保存中…';
    try {
      await onSave(ta.value);
    } catch (err) {
      save.textContent = '保存';
      update();
      if (err.status === 401) App.handleError(err);
      else errEl.textContent = err.message;
    }
  });
}

function editPost(id) {
  const card = document.querySelector(`.post-card[data-post-id="${id}"]`);
  if (!card) return;
  openInlineEditor(card, {
    max: 280,
    allowEmpty: !!card.querySelector('.img-grid'), // 画像がある投稿は本文を空にできる
    hint: '編集できるのは本文のみです（画像は変更できません）',
    onSave: async (body) => {
      try {
        const post = await api.updatePost(id, { body });
        card.outerHTML = C.postCard(post, card.dataset.mode);
        C.toast('投稿を更新しました');
      } catch (err) {
        if (err.status === 404) { removePostCards(id); C.toast('投稿が見つかりません', 'error'); return; }
        throw err;
      }
    },
  });
}

async function deletePost(id) {
  const ok = await C.confirmDialog('この投稿を削除しますか？コメントといいねも削除されます', '削除する');
  if (!ok) return;
  try {
    await api.deletePost(id);
  } catch (err) {
    if (err.status === 404) { removePostCards(id); C.toast('投稿が見つかりません', 'error'); return; }
    App.handleError(err);
    return;
  }
  const inDetail = document.querySelector(`.post-card.detail[data-post-id="${id}"]`);
  C.toast('投稿を削除しました');
  if (inDetail) App.go('#/'); // S04 から削除した場合は S03 へ
  else removePostCards(id);
}

function editComment(id) {
  const card = document.querySelector(`.comment-card[data-comment-id="${id}"]`);
  if (!card) return;
  openInlineEditor(card, {
    max: 140,
    allowEmpty: false,
    onSave: async (body) => {
      try {
        const c = await api.updateComment(id, { body });
        card.outerHTML = C.commentCard(c);
        C.toast('コメントを更新しました');
      } catch (err) {
        if (err.status === 404) { card.remove(); C.toast('コメントは削除されています', 'error'); return; }
        throw err;
      }
    },
  });
}

async function deleteComment(id) {
  const ok = await C.confirmDialog('このコメントを削除しますか？', '削除する');
  if (!ok) return;
  const card = document.querySelector(`.comment-card[data-comment-id="${id}"]`);
  try {
    const { postId, commentCount } = await api.deleteComment(id);
    if (card) card.remove();
    App.setCommentCount(postId, commentCount);
    C.toast('コメントを削除しました');
  } catch (err) {
    if (err.status === 404) { if (card) card.remove(); C.toast('コメントは削除されています', 'error'); return; }
    App.handleError(err);
  }
}

/* ---- クリックの振り分け ---- */

document.addEventListener('click', async (e) => {
  if (!e.target.closest('.menu-wrap')) closeMenus();

  const el = e.target.closest('[data-action]');
  if (el) {
    const id = Number(el.dataset.id);
    switch (el.dataset.action) {
      case 'toggle-menu': {
        const menu = el.nextElementSibling;
        closeMenus(menu);
        menu.hidden = !menu.hidden;
        return;
      }
      case 'post-edit': closeMenus(); editPost(id); return;
      case 'post-delete': closeMenus(); deletePost(id); return;
      case 'comment-edit': closeMenus(); editComment(id); return;
      case 'comment-delete': closeMenus(); deleteComment(id); return;
      case 'like': toggleLike(el); return;
      case 'follow': toggleFollow(el); return;
      case 'open-image': C.lightbox(el.querySelector('img').src); return;
      case 'back':
        if (App.routeCount > 1) history.back();
        else App.go('#/');
        return;
      case 'logout':
        await api.logout();
        App.me = null;
        C.toast('ログアウトしました');
        App.go('#/login');
        return;
      case 'reset': {
        const ok = await C.confirmDialog('デモデータを初期状態に戻しますか？追加した投稿・ユーザー・いいねなどはすべて消え、ログアウトします。', 'リセットする');
        if (!ok) return;
        api.reset();
        App.me = null;
        App.refreshShell();
        C.toast('デモデータをリセットしました');
        App.go('#/login');
        return;
      }
      default:
        return; // toggle-fail などは change イベントで処理
    }
  }

  // 投稿カード・ユーザーカードの余白を押したら詳細へ
  const card = e.target.closest('[data-href]');
  if (card && !e.target.closest('a, button, input, textarea, label, .inline-editor') && !String(window.getSelection())) {
    App.go(card.dataset.href);
  }
});

document.addEventListener('change', (e) => {
  if (e.target.matches('[data-action="toggle-fail"]')) {
    api.setNetworkFailing(e.target.checked);
    document.querySelectorAll('[data-action="toggle-fail"]').forEach((cb) => { cb.checked = e.target.checked; });
    C.toast(e.target.checked ? '通信エラーを発生させます' : '通信を元に戻しました');
  }
});

document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape') closeMenus();
});

/* ================= 起動 ================= */

window.addEventListener('hashchange', route);
if (!location.hash) history.replaceState(null, '', '#/');
route();
