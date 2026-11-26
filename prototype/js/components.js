'use strict';

/** 画面共通パーツ（docs/画面設計.md 3章） */
const C = (() => {
  const esc = U.esc;

  const svg = (path, extra = '') =>
    `<svg class="icon" viewBox="0 0 24 24" aria-hidden="true" ${extra}>${path}</svg>`;

  const ICON = {
    home: svg('<path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/>'),
    search: svg('<circle cx="11" cy="11" r="6.5" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="m16 16 4.5 4.5" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/>'),
    user: svg('<circle cx="12" cy="8" r="4" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="M4 20c1.5-4 4.5-6 8-6s6.5 2 8 6" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/>'),
    logout: svg('<path d="M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3M10 16l-4-4 4-4M6 12h10" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/>'),
    comment: svg('<path d="M4 5.5A2.5 2.5 0 0 1 6.5 3h11A2.5 2.5 0 0 1 20 5.5v8a2.5 2.5 0 0 1-2.5 2.5H10l-4.5 4v-4A2.5 2.5 0 0 1 4 13.5z" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"/>'),
    heart: svg('<path d="M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.2a4.3 4.3 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"/>'),
    heartFill: svg('<path d="M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.2a4.3 4.3 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z" fill="currentColor" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"/>'),
    more: svg('<circle cx="5" cy="12" r="1.8" fill="currentColor"/><circle cx="12" cy="12" r="1.8" fill="currentColor"/><circle cx="19" cy="12" r="1.8" fill="currentColor"/>'),
    image: svg('<rect x="3" y="4.5" width="18" height="15" rx="2.5" fill="none" stroke="currentColor" stroke-width="1.7"/><circle cx="9" cy="10" r="1.8" fill="currentColor"/><path d="m4 18 5.5-5 4 3.5 2.5-2 4 3.5" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"/>'),
    back: svg('<path d="M19 12H5m6-6-6 6 6 6" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>'),
    calendar: svg('<rect x="3.5" y="5" width="17" height="15" rx="2" fill="none" stroke="currentColor" stroke-width="1.7"/><path d="M3.5 9.5h17M8 3v4m8-4v4" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/>'),
    close: svg('<path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>'),
  };

  const avatar = (user, cls = '') =>
    `<img class="avatar ${cls}" src="${esc(user.avatarUrl)}" alt="${esc(user.displayName)}のアイコン">`;

  const userLink = (u) => `#/users/${encodeURIComponent(u.handle)}`;

  const isMine = (author) => !!App.me && author.id === App.me.id;

  function imageGrid(images) {
    if (!images.length) return '';
    return `<div class="img-grid n${images.length}">${images
      .map((src) => `<button type="button" class="img-cell" data-action="open-image"><img src="${esc(src)}" alt="投稿画像" loading="lazy"></button>`)
      .join('')}</div>`;
  }

  function ownerMenu(kind, id) {
    return `<div class="menu-wrap">
      <button type="button" class="icon-btn" data-action="toggle-menu" aria-label="メニュー" aria-haspopup="true">${ICON.more}</button>
      <div class="menu" hidden>
        <button type="button" data-action="${kind}-edit" data-id="${id}">編集</button>
        <button type="button" class="danger" data-action="${kind}-delete" data-id="${id}">削除</button>
      </div>
    </div>`;
  }

  function likeButton(post) {
    return `<button type="button" class="action like ${post.likedByMe ? 'liked' : ''}" data-action="like" data-post-id="${post.id}"
      aria-pressed="${post.likedByMe}" title="${post.likedByMe ? 'いいねを取り消す' : 'いいね'}">
      <span class="heart">${post.likedByMe ? ICON.heartFill : ICON.heart}</span><span class="count">${post.likeCount}</span>
    </button>`;
  }

  /**
   * 投稿カード。
   * ※ 閲覧数・インプレッション・リポストボタンは表示しない（差別化ポイント）
   */
  function postCard(post, mode = 'list') {
    const a = post.author;
    const detail = mode === 'detail';
    return `<article class="post-card ${mode}" data-post-id="${post.id}" data-mode="${mode}" ${detail ? '' : `data-href="#/posts/${post.id}"`}>
      <a class="post-avatar" href="${userLink(a)}">${avatar(a)}</a>
      <div class="post-main">
        <header class="post-head">
          <a class="name" href="${userLink(a)}">${esc(a.displayName)}</a>
          <span class="handle">@${esc(a.handle)}</span>
          ${detail ? '' : `<span class="sep">・</span><time datetime="${esc(post.createdAt)}" title="${U.formatAbsolute(post.createdAt)}">${U.formatRelative(post.createdAt)}</time>`}
          ${!detail && post.edited ? '<span class="edited">・編集済み</span>' : ''}
          ${isMine(a) ? ownerMenu('post', post.id) : ''}
        </header>
        ${post.body ? `<div class="post-body">${esc(post.body)}</div>` : '<div class="post-body" hidden></div>'}
        ${imageGrid(post.images)}
        ${detail ? `<div class="post-meta"><time datetime="${esc(post.createdAt)}">${U.formatAbsolute(post.createdAt, true)}</time>${post.edited ? '<span class="edited">・編集済み</span>' : ''}</div>` : ''}
        <footer class="post-actions">
          <a class="action comment" href="#/posts/${post.id}" title="コメント">${ICON.comment}<span class="count" data-comment-count-for="${post.id}">${post.commentCount}</span></a>
          ${likeButton(post)}
        </footer>
      </div>
    </article>`;
  }

  function commentCard(c) {
    const a = c.author;
    return `<article class="comment-card" data-comment-id="${c.id}">
      <a class="post-avatar" href="${userLink(a)}">${avatar(a, 'sm')}</a>
      <div class="post-main">
        <header class="post-head">
          <a class="name" href="${userLink(a)}">${esc(a.displayName)}</a>
          <span class="handle">@${esc(a.handle)}</span>
          <span class="sep">・</span><time datetime="${esc(c.createdAt)}" title="${U.formatAbsolute(c.createdAt)}">${U.formatRelative(c.createdAt)}</time>
          ${c.edited ? '<span class="edited">・編集済み</span>' : ''}
          ${isMine(a) ? ownerMenu('comment', c.id) : ''}
        </header>
        <div class="post-body">${esc(c.body)}</div>
      </div>
    </article>`;
  }

  /** フォロー／フォロー中ボタン。自分自身には出さない */
  function followButton(u) {
    if (!App.me || u.id === App.me.id) return '';
    return u.followedByMe
      ? `<button type="button" class="btn btn-outline follow-btn following" data-action="follow" data-handle="${esc(u.handle)}" data-following="1">
           <span class="t-default">フォロー中</span><span class="t-hover">フォロー解除</span></button>`
      : `<button type="button" class="btn btn-dark follow-btn" data-action="follow" data-handle="${esc(u.handle)}" data-following="0">フォロー</button>`;
  }

  function userCard(u) {
    return `<div class="user-card" data-href="${userLink(u)}">
      <a href="${userLink(u)}">${avatar(u)}</a>
      <div class="user-card-main">
        <div class="user-card-head">
          <div>
            <a class="name" href="${userLink(u)}">${esc(u.displayName)}</a>
            <div class="handle">@${esc(u.handle)}</div>
          </div>
          ${followButton(u)}
        </div>
        ${u.bio ? `<p class="bio-excerpt">${esc(U.truncate(u.bio, 70))}</p>` : ''}
      </div>
    </div>`;
  }

  /* ---------------- 一覧（カーソル方式・20件ずつ） ---------------- */

  /**
   * mode='scroll' : 末尾が見えたら次の 20 件を読み込む（無限スクロール）
   * mode='button' : 「さらに読み込む」ボタン（コメント一覧）
   */
  function infiniteList({ container, fetchPage, renderItem, emptyHtml, mode = 'scroll' }) {
    const list = document.createElement('div');
    list.className = 'list-items';
    const foot = document.createElement('div');
    foot.className = 'list-foot';
    container.replaceChildren(list, foot);

    let cursor = null;
    let done = false;
    let loading = false;
    let errored = false;
    let dead = false;
    let count = 0;
    let observer = null;

    // 末尾（foot）が画面下端から 200px 以内に来ているか。IntersectionObserver の通知は遅れて届くことがあるので、実際の位置で確認する
    const footNearViewport = () => foot.isConnected && list.getBoundingClientRect().bottom < window.innerHeight + 200;

    const showEmptyIfNeeded = () => {
      if (done && list.children.length === 0) foot.innerHTML = emptyHtml;
    };

    async function load() {
      if (loading || done || dead) return;
      loading = true;
      errored = false;
      foot.innerHTML = '<div class="spinner" aria-label="読み込み中"></div>';
      try {
        const page = await fetchPage(cursor);
        if (dead) return;
        list.insertAdjacentHTML('beforeend', page.items.map(renderItem).join(''));
        count += page.items.length;
        cursor = page.nextCursor;
        done = !cursor;
        if (done) {
          foot.innerHTML = list.children.length === 0 ? emptyHtml : mode === 'scroll' && count > 20 ? '<p class="list-end">これ以上はありません</p>' : '';
        } else {
          foot.innerHTML = mode === 'button' ? '<button type="button" class="btn-link" data-more>さらに読み込む</button>' : '';
        }
      } catch (e) {
        if (dead) return;
        if (e.status === 401) { App.handleError(e); return; }
        errored = true;
        foot.innerHTML = `<div class="list-error"><p>読み込めませんでした</p><button type="button" class="btn btn-outline" data-retry>再試行</button></div>`;
      } finally {
        loading = false;
      }
      // 読み込んだ後もまだ末尾が見えていれば続けて読み込む
      if (mode === 'scroll' && !done && !errored && !dead && footNearViewport()) setTimeout(load, 0);
    }

    foot.addEventListener('click', (e) => {
      if (e.target.closest('[data-retry], [data-more]')) load();
    });

    if (mode === 'scroll') {
      observer = new IntersectionObserver(() => {
        if (!errored && footNearViewport()) load();
      }, { rootMargin: '200px' });
      observer.observe(foot);
    }

    const destroy = () => {
      dead = true;
      if (observer) observer.disconnect();
    };
    App.onCleanup(destroy);
    load();

    return {
      list,
      destroy,
      get done() { return done; },
      prepend(html) {
        if (list.children.length === 0 && done) foot.innerHTML = '';
        list.insertAdjacentHTML('afterbegin', html);
      },
      append(html) {
        if (list.children.length === 0 && done) foot.innerHTML = '';
        list.insertAdjacentHTML('beforeend', html);
      },
      refreshEmpty: showEmptyIfNeeded,
    };
  }

  /* ---------------- トースト・ダイアログ・画像拡大 ---------------- */

  function toast(message, type = 'info') {
    const area = document.getElementById('toast-area');
    const el = document.createElement('div');
    el.className = `toast ${type}`;
    el.setAttribute('role', type === 'error' ? 'alert' : 'status');
    el.textContent = message;
    area.appendChild(el);
    requestAnimationFrame(() => el.classList.add('show'));
    setTimeout(() => {
      el.classList.remove('show');
      setTimeout(() => el.remove(), 300);
    }, 3200);
  }

  function openModal(innerHtml, cls = '') {
    const root = document.getElementById('modal-root');
    const backdrop = document.createElement('div');
    backdrop.className = `modal-backdrop ${cls}`;
    backdrop.innerHTML = innerHtml;
    root.appendChild(backdrop);
    const close = () => {
      backdrop.remove();
      document.removeEventListener('keydown', onKey);
    };
    const onKey = (e) => { if (e.key === 'Escape') { close(); backdrop.dispatchEvent(new Event('modal-cancel')); } };
    document.addEventListener('keydown', onKey);
    return { backdrop, close };
  }

  /** 確認ダイアログ（window.confirm の代わり）。OK で true */
  function confirmDialog(message, okLabel = 'OK', danger = true) {
    return new Promise((resolve) => {
      const { backdrop, close } = openModal(`
        <div class="modal" role="dialog" aria-modal="true">
          <p class="modal-message">${esc(message)}</p>
          <div class="modal-actions">
            <button type="button" class="btn btn-ghost" data-cancel>キャンセル</button>
            <button type="button" class="btn ${danger ? 'btn-danger' : 'btn-primary'}" data-ok>${esc(okLabel)}</button>
          </div>
        </div>`);
      const finish = (v) => { close(); resolve(v); };
      backdrop.addEventListener('modal-cancel', () => resolve(false));
      backdrop.addEventListener('click', (e) => {
        if (e.target.closest('[data-ok]')) finish(true);
        else if (e.target.closest('[data-cancel]') || e.target === backdrop) finish(false);
      });
      backdrop.querySelector('[data-ok]').focus();
    });
  }

  function lightbox(src) {
    const { backdrop, close } = openModal(`
      <button type="button" class="lightbox-close" aria-label="閉じる">${ICON.close}</button>
      <img class="lightbox-img" src="${esc(src)}" alt="拡大画像">`, 'lightbox');
    backdrop.addEventListener('click', (e) => {
      if (e.target.tagName !== 'IMG') close();
    });
  }

  return {
    ICON, avatar, userLink, postCard, commentCard, userCard, followButton, likeButton,
    infiniteList, toast, confirmDialog, lightbox,
  };
})();
