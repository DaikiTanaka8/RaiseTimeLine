'use strict';

/** 各画面（docs/画面設計.md の S01〜S09） */
const Views = (() => {
  const esc = U.esc;
  const ICON = C.ICON;

  /* ---------------- 小さなヘルパー ---------------- */

  const empty = (text, extra = '') => `<div class="empty"><p>${esc(text)}</p>${extra}</div>`;
  const loadingBlock = '<div class="loading-block"><div class="spinner" aria-label="読み込み中"></div></div>';

  function pageHead(title, { back = false, sub = '' } = {}) {
    return `<header class="page-head">
      ${back ? `<button type="button" class="icon-btn back" data-action="back" aria-label="戻る">${ICON.back}</button>` : ''}
      <div><h1>${esc(title)}</h1>${sub ? `<p class="sub">${esc(sub)}</p>` : ''}</div>
    </header>`;
  }

  function field({ name, label, type = 'text', autocomplete = 'off', hint = '', prefix = '', value = '' }) {
    return `<div class="field" data-field="${name}">
      <label for="f-${name}">${label}</label>
      <div class="input-wrap ${prefix ? 'has-prefix' : ''}">
        ${prefix ? `<span class="prefix">${prefix}</span>` : ''}
        <input id="f-${name}" name="${name}" type="${type}" autocomplete="${autocomplete}" value="${esc(value)}">
      </div>
      ${hint ? `<small class="hint">${hint}</small>` : ''}
      <small class="field-error" data-error-for="${name}"></small>
    </div>`;
  }

  function clearErrors(form) {
    form.querySelectorAll('.field-error').forEach((el) => { el.textContent = ''; });
    form.querySelectorAll('.field.invalid').forEach((el) => el.classList.remove('invalid'));
    const fe = form.querySelector('.form-error');
    if (fe) { fe.hidden = true; fe.textContent = ''; }
  }

  /** API のエラーを項目ごと（fieldErrors）またはフォーム全体に表示 */
  function showErrors(form, err) {
    if (err.status === 401 && !form.matches('#login-form')) { App.handleError(err); return; }
    let shown = false;
    (err.fieldErrors || []).forEach((fe) => {
      const el = form.querySelector(`[data-error-for="${fe.field}"]`);
      if (el) {
        el.textContent = fe.message;
        el.closest('.field')?.classList.add('invalid');
        shown = true;
      }
    });
    if (!shown) {
      const box = form.querySelector('.form-error');
      if (box) { box.textContent = err.message; box.hidden = false; } else C.toast(err.message, 'error');
    }
  }

  function setBusy(btn, busy, busyLabel) {
    if (busy) {
      btn.dataset.label = btn.textContent;
      btn.textContent = busyLabel;
      btn.disabled = true;
    } else {
      btn.textContent = btn.dataset.label || btn.textContent;
      btn.disabled = false;
    }
  }

  const autoGrow = (ta) => {
    ta.style.height = 'auto';
    ta.style.height = `${ta.scrollHeight}px`;
  };

  /** 文字数カウンタ（超過時は赤字） */
  function renderCounter(el, n, max) {
    el.textContent = `${n}/${max}`;
    el.classList.toggle('over', n > max);
  }

  /* ================= S01 ログイン（F02） ================= */

  function login() {
    const main = App.mount('auth', null, 'ログイン');
    const demo = api.demoAccounts();
    main.innerHTML = `
      <div class="auth-wrap">
        <section class="auth-card">
          <div class="brand-lg">RaiseTimeLine</div>
          <p class="tagline">数字を気にせず、投稿と反応に集中できるタイムライン。</p>
          <h1>ログイン</h1>
          <form id="login-form" novalidate>
            ${field({ name: 'email', label: 'メールアドレス', type: 'email', autocomplete: 'username' })}
            ${field({ name: 'password', label: 'パスワード', type: 'password', autocomplete: 'current-password' })}
            <p class="form-error" role="alert" hidden></p>
            <button class="btn btn-primary btn-block btn-lg" type="submit">ログイン</button>
          </form>
          <p class="auth-switch">アカウントをお持ちでない方は <a href="#/signup">新規登録</a></p>
        </section>
        <aside class="card demo-card">
          <h2>デモアカウント</h2>
          <p class="muted">パスワードはすべて <code>${Seed.DEMO_PASSWORD}</code> です。クリックでそのユーザーとしてログインします。ログアウトして別のユーザーで入り直すと、第三者のいいね・コメントの見え方を確認できます。</p>
          <ul class="demo-list">
            ${demo.map((u) => `<li><button type="button" class="demo-user" data-email="${esc(u.email)}">
              ${C.avatar(u, 'sm')}<span><b>${esc(u.displayName)}</b><small>@${esc(u.handle)} ・ ${esc(u.email)}</small></span></button></li>`).join('')}
          </ul>
        </aside>
      </div>`;

    const form = main.querySelector('#login-form');
    main.querySelector('.demo-list').addEventListener('click', (e) => {
      const b = e.target.closest('.demo-user');
      if (!b) return;
      form.email.value = b.dataset.email;
      form.password.value = Seed.DEMO_PASSWORD;
      form.requestSubmit();
    });
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      clearErrors(form);
      const btn = form.querySelector('button[type=submit]');
      setBusy(btn, true, 'ログイン中…');
      try {
        App.me = await api.login({ email: form.email.value, password: form.password.value });
        C.toast(`${App.me.displayName} さん、おかえりなさい`);
        App.go('#/');
      } catch (err) {
        showErrors(form, err);
        setBusy(btn, false);
      }
    });
  }

  /* ================= S02 新規登録（F01） ================= */

  function signup() {
    const main = App.mount('auth', null, '新規登録');
    main.innerHTML = `
      <div class="auth-wrap single">
        <section class="auth-card">
          <div class="brand-lg">RaiseTimeLine</div>
          <h1>アカウントを作成</h1>
          <form id="signup-form" novalidate>
            ${field({ name: 'email', label: 'メールアドレス', type: 'email', autocomplete: 'email', hint: 'ほかのユーザーには公開されません' })}
            ${field({ name: 'password', label: 'パスワード', type: 'password', autocomplete: 'new-password', hint: '8〜72文字・英字と数字をそれぞれ1文字以上' })}
            ${field({ name: 'handle', label: 'ID（handle）', prefix: '@', hint: '3〜15文字の英数字と _。登録後は変更できません' })}
            ${field({ name: 'displayName', label: '表示名', autocomplete: 'nickname', hint: '1〜30文字。ほかの人と同じでも構いません' })}
            <p class="form-error" role="alert" hidden></p>
            <button class="btn btn-primary btn-block btn-lg" type="submit">登録する</button>
          </form>
          <p class="auth-switch">すでにアカウントをお持ちの方は <a href="#/login">ログイン</a></p>
        </section>
      </div>`;

    const form = main.querySelector('#signup-form');
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      clearErrors(form);
      const btn = form.querySelector('button[type=submit]');
      setBusy(btn, true, '登録中…');
      try {
        App.me = await api.signup({
          email: form.email.value,
          password: form.password.value,
          handle: form.handle.value,
          displayName: form.displayName.value,
        });
        C.toast('登録しました。ようこそ RaiseTimeLine へ！');
        App.go('#/'); // 自動ログインしてホームへ
      } catch (err) {
        showErrors(form, err);
        setBusy(btn, false);
      }
    });
  }

  /* ================= S03 ホーム（F05・F07・F11・F12） ================= */

  function home() {
    const main = App.mount('app', 'home', 'ホーム');
    main.innerHTML = `
      ${pageHead('ホーム')}
      <section class="composer" id="composer"></section>
      <nav class="tabs sticky" role="tablist">
        <button type="button" class="tab" role="tab" data-tab="all">すべて</button>
        <button type="button" class="tab" role="tab" data-tab="following">フォロー中</button>
      </nav>
      <div id="timeline"></div>`;

    const tl = main.querySelector('#timeline');
    const tabs = main.querySelectorAll('.tab');
    let ctl = null;

    // タブの切り替え（同じタブを押し直しても先頭から再取得）
    function showTab(tab) {
      App.homeTab = tab;
      tabs.forEach((t) => {
        const on = t.dataset.tab === tab;
        t.classList.toggle('active', on);
        t.setAttribute('aria-selected', String(on));
      });
      if (ctl) ctl.destroy();
      ctl = C.infiniteList({
        container: tl,
        fetchPage: (cursor) => api.getTimeline(tab, cursor),
        renderItem: (p) => C.postCard(p),
        emptyHtml: tab === 'all'
          ? empty('まだ投稿がありません')
          : empty('ユーザーを探してフォローしてみましょう', '<a class="btn btn-primary" href="#/search">ユーザーを探す</a>'),
      });
    }
    tabs.forEach((t) => t.addEventListener('click', () => showTab(t.dataset.tab)));

    mountComposer(main.querySelector('#composer'), (post) => {
      // 「すべて」「フォロー中」どちらにも自分の投稿は含まれるので先頭に追加
      if (ctl) ctl.prepend(C.postCard(post));
    });
    showTab(App.homeTab || 'all');
  }

  /** 投稿フォーム（F05）＋画像添付（F12） */
  function mountComposer(el, onPosted) {
    el.innerHTML = `
      ${C.avatar(App.me)}
      <form class="composer-main" novalidate>
        <textarea name="body" rows="2" placeholder="いまどうしてる？" aria-label="投稿本文"></textarea>
        <div class="previews"></div>
        <small class="field-error" data-error-for="body"></small>
        <div class="composer-bar">
          <label class="attach-btn" title="jpeg・png・gif・webp／1枚5MB以下">
            <input type="file" accept="${U.ACCEPT}" multiple hidden>
            ${ICON.image}<span>画像を追加 (<span class="img-count">0</span>/4)</span>
          </label>
          <span class="bar-right">
            <span class="counter">0/280</span>
            <button type="submit" class="btn btn-primary" disabled>投稿する</button>
          </span>
        </div>
      </form>`;

    const form = el.querySelector('form');
    const ta = form.querySelector('textarea');
    const fileInput = form.querySelector('input[type=file]');
    const attach = form.querySelector('.attach-btn');
    const previews = form.querySelector('.previews');
    const counter = form.querySelector('.counter');
    const submit = form.querySelector('button[type=submit]');
    const errEl = form.querySelector('[data-error-for="body"]');
    let images = []; // { imageKey, url }
    let uploading = 0;
    let posting = false;

    function renderPreviews() {
      previews.innerHTML =
        images.map((img, i) => `<div class="preview"><img src="${esc(img.url)}" alt="添付画像${i + 1}">
          <button type="button" class="preview-remove" data-index="${i}" aria-label="この画像を取り消す">${ICON.close}</button></div>`).join('') +
        '<div class="preview loading"><div class="spinner"></div></div>'.repeat(uploading);
    }

    function update() {
      const n = U.countChars(ta.value);
      renderCounter(counter, n, 280);
      form.querySelector('.img-count').textContent = images.length;
      const full = images.length + uploading >= 4; // 4 枚で追加ボタンを無効化
      fileInput.disabled = full;
      attach.classList.toggle('disabled', full);
      // 本文も画像も空、または 280 文字超のときは無効
      submit.disabled = posting || uploading > 0 || (n === 0 && images.length === 0) || n > 280;
    }

    ta.addEventListener('input', () => { autoGrow(ta); errEl.textContent = ''; update(); });
    ta.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) form.requestSubmit();
    });

    fileInput.addEventListener('change', async () => {
      const files = Array.from(fileInput.files);
      fileInput.value = '';
      const room = 4 - images.length - uploading;
      if (files.length > room) C.toast('画像は4枚までです', 'error');
      const batch = files.slice(0, room);
      uploading += batch.length;
      renderPreviews();
      update();
      for (const f of batch) {
        try {
          images.push(await api.uploadImage(f, 'post'));
        } catch (err) {
          App.handleError(err);
        } finally {
          uploading--;
          renderPreviews();
          update();
        }
      }
    });

    previews.addEventListener('click', (e) => {
      const b = e.target.closest('.preview-remove');
      if (!b) return;
      images.splice(Number(b.dataset.index), 1);
      renderPreviews();
      update();
    });

    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (submit.disabled) return;
      posting = true;
      update();
      submit.textContent = '投稿中…';
      try {
        const post = await api.createPost({ body: ta.value, imageKeys: images.map((i) => i.imageKey) });
        ta.value = '';
        autoGrow(ta);
        images = [];
        renderPreviews();
        onPosted(post);
        C.toast('投稿しました');
      } catch (err) {
        if (err.status === 401) App.handleError(err);
        else errEl.textContent = err.message;
      } finally {
        posting = false;
        submit.textContent = '投稿する';
        update();
      }
    });
  }

  /* ================= S04 投稿詳細（F06・F08・F09・F10・F11） ================= */

  async function postDetail({ id }) {
    const main = App.mount('app', null, '投稿');
    const token = App.routeToken;
    main.innerHTML = pageHead('投稿', { back: true }) + loadingBlock;
    let post;
    try {
      post = await api.getPost(id);
    } catch (err) {
      if (token !== App.routeToken) return;
      if (err.status === 404) return notFound();
      return renderLoadError(main, '投稿', err);
    }
    if (token !== App.routeToken) return;

    main.innerHTML = `
      ${pageHead('投稿', { back: true })}
      ${C.postCard(post, 'detail')}
      <form class="comment-composer" novalidate>
        ${C.avatar(App.me, 'sm')}
        <div class="cc-main">
          <textarea name="body" rows="1" placeholder="コメントを入力" aria-label="コメント"></textarea>
          <small class="field-error" data-error-for="body"></small>
          <div class="cc-bar">
            <span class="counter">0/140</span>
            <button type="submit" class="btn btn-primary" disabled>コメントする</button>
          </div>
        </div>
      </form>
      <h2 class="section-title">コメント</h2>
      <div id="comments"></div>`;

    const ctl = C.infiniteList({
      container: main.querySelector('#comments'),
      fetchPage: (cursor) => api.getComments(id, cursor),
      renderItem: C.commentCard,
      emptyHtml: empty('まだコメントはありません。最初のコメントを書いてみましょう'),
      mode: 'button', // 20 件を超えたら「さらに読み込む」
    });

    const form = main.querySelector('.comment-composer');
    const ta = form.querySelector('textarea');
    const counter = form.querySelector('.counter');
    const submit = form.querySelector('button[type=submit]');
    const errEl = form.querySelector('.field-error');
    const update = () => {
      const n = U.countChars(ta.value);
      renderCounter(counter, n, 140);
      submit.disabled = n === 0 || n > 140;
    };
    ta.addEventListener('input', () => { autoGrow(ta); errEl.textContent = ''; update(); });
    ta.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) form.requestSubmit();
    });
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (submit.disabled) return;
      setBusy(submit, true, '送信中…');
      try {
        const { comment, commentCount } = await api.createComment(id, { body: ta.value });
        ta.value = '';
        autoGrow(ta);
        // 古い順なので、全件読み込み済みなら末尾に追加（未読み込み分があるときは続きを読むと出てくる）
        if (ctl.done) ctl.append(C.commentCard(comment));
        App.setCommentCount(id, commentCount);
        C.toast('コメントしました');
      } catch (err) {
        if (err.status === 404) { C.toast('投稿が見つかりません', 'error'); notFound(); return; }
        if (err.status === 401) { App.handleError(err); return; }
        errEl.textContent = err.message;
      } finally {
        setBusy(submit, false);
        update();
      }
    });
  }

  function renderLoadError(main, title, err) {
    if (err.status === 401) return App.handleError(err);
    main.innerHTML = `${pageHead(title, { back: true })}
      <div class="list-error"><p>読み込めませんでした</p><button type="button" class="btn btn-outline" data-reload>再試行</button></div>`;
    main.querySelector('[data-reload]').addEventListener('click', () => App.route());
  }

  /* ================= S05 プロフィール（F03・F13） ================= */

  async function profile({ handle }) {
    const isMeRoute = App.me && handle.toLowerCase() === App.me.handle.toLowerCase();
    const main = App.mount('app', isMeRoute ? 'profile' : null, 'プロフィール');
    const token = App.routeToken;
    main.innerHTML = pageHead('プロフィール', { back: true }) + loadingBlock;
    let user;
    try {
      user = await api.getUser(handle);
    } catch (err) {
      if (token !== App.routeToken) return;
      if (err.status === 404) return notFound();
      return renderLoadError(main, 'プロフィール', err);
    }
    if (token !== App.routeToken) return;
    App.setTitle(`${user.displayName} (@${user.handle})`);
    const h = encodeURIComponent(user.handle);

    main.innerHTML = `
      ${pageHead(user.displayName, { back: true, sub: `@${user.handle}` })}
      <section class="profile">
        <div class="profile-cover"></div>
        <div class="profile-top">
          ${C.avatar(user, 'xl')}
          <div class="profile-actions">
            ${user.isMe ? '<a class="btn btn-outline" href="#/settings/profile">プロフィールを編集</a>' : C.followButton(user)}
          </div>
        </div>
        <h2 class="profile-name">${esc(user.displayName)}</h2>
        <div class="handle">@${esc(user.handle)}</div>
        ${user.bio ? `<p class="profile-bio">${esc(user.bio)}</p>` : ''}
        <div class="profile-meta">${ICON.calendar}<span>${U.formatDate(user.createdAt)}に登録</span></div>
        <div class="profile-counts">
          <a href="#/users/${h}/following"><b>${user.followingCount}</b> フォロー中</a>
          <a href="#/users/${h}/followers"><b data-follower-count-for="${esc(user.handle)}">${user.followerCount}</b> フォロワー</a>
        </div>
      </section>
      <h2 class="section-title">投稿</h2>
      <div id="user-posts"></div>`;

    C.infiniteList({
      container: main.querySelector('#user-posts'),
      fetchPage: (cursor) => api.getUserPosts(user.handle, cursor),
      renderItem: (p) => C.postCard(p),
      emptyHtml: empty('まだ投稿がありません'),
    });
  }

  /* ================= S06 プロフィール編集（F04・F12） ================= */

  function settings() {
    const main = App.mount('app', 'profile', 'プロフィール編集');
    const me = App.me;
    const back = `#/users/${encodeURIComponent(me.handle)}`;
    main.innerHTML = `
      ${pageHead('プロフィールを編集', { back: true })}
      <form id="profile-form" class="settings-form" novalidate>
        <div class="field" data-field="avatar">
          <label>アイコン</label>
          <div class="avatar-edit">
            <img class="avatar xl" id="avatar-preview" src="${esc(me.avatarUrl)}" alt="現在のアイコン">
            <div class="avatar-edit-side">
              <div class="avatar-buttons">
                <label class="btn btn-outline">画像を選択<input type="file" accept="${U.ACCEPT}" hidden></label>
                <button type="button" class="btn-link" id="avatar-remove" ${me.hasAvatar ? '' : 'hidden'}>既定のアイコンに戻す</button>
              </div>
              <small class="hint">jpeg・png・gif・webp／5MB以下。正方形に切り抜いて表示します</small>
              <small class="field-error" data-error-for="avatar"></small>
            </div>
          </div>
        </div>
        <div class="field" data-field="displayName">
          <label for="f-displayName">表示名 <span class="req">必須</span></label>
          <div class="input-wrap"><input id="f-displayName" name="displayName" value="${esc(me.displayName)}" autocomplete="nickname"></div>
          <div class="field-foot"><small class="field-error" data-error-for="displayName"></small><span class="counter" data-counter="displayName"></span></div>
        </div>
        <div class="field" data-field="bio">
          <label for="f-bio">自己紹介</label>
          <textarea id="f-bio" name="bio" rows="4" placeholder="自己紹介を書いてみましょう">${esc(me.bio)}</textarea>
          <div class="field-foot"><small class="field-error" data-error-for="bio"></small><span class="counter" data-counter="bio"></span></div>
        </div>
        <div class="field">
          <label>ID（handle）</label>
          <div class="readonly">@${esc(me.handle)}</div>
          <small class="hint">ID は変更できません</small>
        </div>
        <p class="form-error" role="alert" hidden></p>
        <div class="form-actions">
          <a class="btn btn-ghost" href="${back}">キャンセル</a>
          <button type="submit" class="btn btn-primary">保存</button>
        </div>
      </form>`;

    const form = main.querySelector('#profile-form');
    const preview = form.querySelector('#avatar-preview');
    const removeBtn = form.querySelector('#avatar-remove');
    const fileInput = form.querySelector('input[type=file]');
    const avatarErr = form.querySelector('[data-error-for="avatar"]');
    let avatarKey = null;
    let removeAvatar = false;

    const counters = () => {
      renderCounter(form.querySelector('[data-counter="displayName"]'), U.countChars(form.displayName.value), 30);
      renderCounter(form.querySelector('[data-counter="bio"]'), U.countChars(form.bio.value), 160);
    };
    form.displayName.addEventListener('input', counters);
    form.bio.addEventListener('input', counters);
    counters();

    fileInput.addEventListener('change', async () => {
      const f = fileInput.files[0];
      fileInput.value = '';
      if (!f) return;
      avatarErr.textContent = '';
      preview.classList.add('uploading');
      try {
        const r = await api.uploadImage(f, 'avatar');
        avatarKey = r.imageKey;
        removeAvatar = false;
        preview.src = r.url;
        removeBtn.hidden = false;
      } catch (err) {
        if (err.status === 401) App.handleError(err);
        else avatarErr.textContent = err.message;
      } finally {
        preview.classList.remove('uploading');
      }
    });

    removeBtn.addEventListener('click', () => {
      avatarKey = null;
      removeAvatar = true;
      preview.src = U.defaultAvatar(form.displayName.value || me.displayName, me.id);
      removeBtn.hidden = true;
    });

    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      clearErrors(form);
      const btn = form.querySelector('button[type=submit]');
      setBusy(btn, true, '保存中…');
      try {
        App.me = await api.updateMe({
          displayName: form.displayName.value,
          bio: form.bio.value,
          avatarKey,
          removeAvatar,
        });
        App.refreshShell(); // ナビゲーションのアイコンも更新
        C.toast('プロフィールを保存しました');
        App.go(back);
      } catch (err) {
        showErrors(form, err);
        setBusy(btn, false);
      }
    });
  }

  /* ================= S07 フォロー・フォロワー一覧（F13・F14） ================= */

  async function follows({ handle, tab }) {
    const main = App.mount('app', null, tab === 'following' ? 'フォロー中' : 'フォロワー');
    const token = App.routeToken;
    main.innerHTML = pageHead('', { back: true }) + loadingBlock;
    let user;
    try {
      user = await api.getUser(handle);
    } catch (err) {
      if (token !== App.routeToken) return;
      if (err.status === 404) return notFound();
      return renderLoadError(main, '', err);
    }
    if (token !== App.routeToken) return;
    const h = encodeURIComponent(user.handle);

    main.innerHTML = `
      ${pageHead(user.displayName, { back: true, sub: `@${user.handle}` })}
      <nav class="tabs" role="tablist">
        <a class="tab ${tab === 'following' ? 'active' : ''}" role="tab" href="#/users/${h}/following" aria-selected="${tab === 'following'}">フォロー中</a>
        <a class="tab ${tab === 'followers' ? 'active' : ''}" role="tab" href="#/users/${h}/followers" aria-selected="${tab === 'followers'}">フォロワー</a>
      </nav>
      <div id="follow-list"></div>`;

    C.infiniteList({
      container: main.querySelector('#follow-list'),
      fetchPage: (cursor) => (tab === 'following' ? api.getFollowing(user.handle, cursor) : api.getFollowers(user.handle, cursor)),
      renderItem: C.userCard,
      emptyHtml: tab === 'following' ? empty('まだ誰もフォローしていません') : empty('まだフォロワーがいません'),
    });
  }

  /* ================= S08 ユーザー検索（F13・F15） ================= */

  function search() {
    const main = App.mount('app', 'search', 'ユーザーを探す');
    main.innerHTML = `
      ${pageHead('ユーザーを探す')}
      <form class="search-box" role="search" novalidate>
        <div class="search-input">
          ${ICON.search}
          <input type="search" name="q" placeholder="名前または @ID で検索" autocomplete="off" aria-label="ユーザー検索" value="${esc(App.lastSearch)}">
        </div>
        <button class="btn btn-primary" type="submit">検索</button>
      </form>
      <small class="field-error search-error" role="alert"></small>
      <h2 class="section-title" id="search-title"></h2>
      <div id="results"></div>`;

    const form = main.querySelector('.search-box');
    const input = form.q;
    const errEl = main.querySelector('.search-error');
    const title = main.querySelector('#search-title');
    const results = main.querySelector('#results');
    let ctl = null;
    let lastQ = null;

    function run(force) {
      if (!document.body.contains(main) || !main.contains(form)) return; // 画面を離れた後のデバウンス発火は無視
      App.lastSearch = input.value;
      const q = input.value.trim().replace(/^@/, ''); // 先頭の @ は無視
      if (Array.from(q).length > 50) {
        errEl.textContent = '50文字以内で入力してください';
        return;
      }
      errEl.textContent = '';
      if (!force && q === lastQ) return;
      lastQ = q;
      title.textContent = q ? `「${q}」の検索結果` : '新しく参加したユーザー';
      if (ctl) ctl.destroy();
      ctl = C.infiniteList({
        container: results,
        fetchPage: (cursor) => api.searchUsers(q, cursor),
        renderItem: C.userCard,
        emptyHtml: q ? empty('該当するユーザーが見つかりません') : empty('まだほかのユーザーがいません'),
      });
    }

    input.addEventListener('input', U.debounce(() => run(false), 300)); // 入力が止まって 300ms 後に検索
    form.addEventListener('submit', (e) => {
      e.preventDefault();
      run(true);
    });
    run(true);
    input.focus();
  }

  /* ================= S09 エラー ================= */

  function notFound() {
    const main = App.mount(App.me ? 'app' : 'auth', null, 'ページが見つかりません');
    main.innerHTML = `
      <div class="not-found">
        <div class="nf-code">404</div>
        <h1>ページが見つかりません</h1>
        <p class="muted">URL が間違っているか、投稿・ユーザーが削除された可能性があります。</p>
        <a class="btn btn-primary" href="#/">ホームへ戻る</a>
      </div>`;
  }

  return { login, signup, home, postDetail, profile, settings, follows, search, notFound };
})();
