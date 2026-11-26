'use strict';

/**
 * 疑似 API（docs/API設計.md のエンドポイントに対応）。
 * 本番ではバックエンド（Spring Boot）が担う「検証・本人確認・冪等性・ページング」を、
 * ここでブラウザ内の localStorage を相手に再現する。
 */
const api = (() => {
  const DATA_KEY = 'rtl.data.v1';
  const SESSION_KEY = 'rtl.session';
  const FAIL_KEY = 'rtl.failNetwork';
  const PAGE_SIZE = 20; // R14

  let db = load();
  /** アップロード済みだが、まだ投稿・プロフィールに紐づいていない画像（メモリのみ。再読み込みで消える） */
  const pendingUploads = new Map();

  /* ---------------- 永続化 ---------------- */

  function load() {
    try {
      const raw = localStorage.getItem(DATA_KEY);
      if (raw) return JSON.parse(raw);
    } catch (e) { /* 壊れていたら作り直す */ }
    const fresh = Seed.create();
    localStorage.setItem(DATA_KEY, JSON.stringify(fresh));
    return fresh;
  }

  function commit() {
    try {
      localStorage.setItem(DATA_KEY, JSON.stringify(db));
    } catch (e) {
      db = load(); // 失敗したら変更前の状態に戻す（トランザクションのロールバック相当）
      throw new ApiError(500, 'ブラウザの保存容量が上限に達しました。右側の「デモデータをリセット」をお試しください');
    }
  }

  function reset() {
    localStorage.removeItem(DATA_KEY);
    localStorage.removeItem(SESSION_KEY);
    pendingUploads.clear();
    db = load();
  }

  /* ---------------- 通信の模擬 ---------------- */

  const isNetworkFailing = () => localStorage.getItem(FAIL_KEY) === '1';
  const setNetworkFailing = (on) => (on ? localStorage.setItem(FAIL_KEY, '1') : localStorage.removeItem(FAIL_KEY));

  /** それっぽい待ち時間。「通信エラーを発生させる」が ON なら失敗させる */
  async function net() {
    await new Promise((r) => setTimeout(r, 120 + Math.random() * 180));
    if (isNetworkFailing()) throw new ApiError(0, '通信に失敗しました');
  }

  /* ---------------- 共通ヘルパー ---------------- */

  const nowIso = () => new Date().toISOString();
  const findUser = (id) => db.users.find((u) => u.id === id);
  const findUserByHandle = (handle) => db.users.find((u) => u.handle.toLowerCase() === String(handle).toLowerCase());
  const findPost = (id) => db.posts.find((p) => p.id === Number(id));

  function requireLogin() {
    const id = Number(localStorage.getItem(SESSION_KEY));
    const me = id && findUser(id);
    if (!me) throw new ApiError(401, 'ログインしてください');
    return me;
  }

  const imageUrl = (key) => (key && (db.images[key] || pendingUploads.get(key)?.url)) || null;

  /** 他人に返すユーザー情報（メールアドレスは含めない） */
  function toUser(u, me) {
    return {
      id: u.id,
      handle: u.handle,
      displayName: u.displayName,
      bio: u.bio || '',
      avatarUrl: imageUrl(u.avatarKey) || U.defaultAvatar(u.displayName, u.id),
      hasAvatar: !!u.avatarKey,
      createdAt: u.createdAt,
      followedByMe: !!me && db.follows.some((f) => f.followerId === me.id && f.followeeId === u.id),
    };
  }

  /** 本人にだけ返す情報（email を含む） */
  function toMe(u) {
    return { ...toUser(u, null), email: u.email };
  }

  /**
   * 投稿の DTO。いいね数・コメント数は列に持たず、その都度 COUNT で集計する。
   * ※ 閲覧数・インプレッションの項目は存在しない。
   */
  function toPost(p, me) {
    return {
      id: p.id,
      author: toUser(findUser(p.userId), me),
      body: p.body,
      images: db.postImages
        .filter((i) => i.postId === p.id)
        .sort((a, b) => a.sortOrder - b.sortOrder)
        .map((i) => imageUrl(i.imageKey))
        .filter(Boolean),
      createdAt: p.createdAt,
      edited: p.updatedAt !== p.createdAt,
      likeCount: db.likes.filter((l) => l.postId === p.id).length,
      commentCount: db.comments.filter((c) => c.postId === p.id).length,
      likedByMe: db.likes.some((l) => l.postId === p.id && l.userId === me.id),
    };
  }

  function toComment(c) {
    return {
      id: c.id,
      postId: c.postId,
      author: toUser(findUser(c.userId), null),
      body: c.body,
      createdAt: c.createdAt,
      edited: c.updatedAt !== c.createdAt,
    };
  }

  /* ---------------- カーソル方式のページング（R14） ---------------- */

  /** キー配列を dirs（'asc' / 'desc'）の向きで比較する */
  function compareKeys(a, b, dirs) {
    for (let i = 0; i < a.length; i++) {
      if (a[i] !== b[i]) return (a[i] < b[i] ? -1 : 1) * (dirs[i] === 'desc' ? -1 : 1);
    }
    return 0;
  }

  const encodeCursor = (key) => btoa(unescape(encodeURIComponent(JSON.stringify(key))));
  function decodeCursor(cursor) {
    try {
      return JSON.parse(decodeURIComponent(escape(atob(cursor))));
    } catch (e) {
      throw new ApiError(400, '読み込めませんでした');
    }
  }

  /**
   * items を keyOf の順に並べ、cursor より後ろを 20 件返す。
   * 21 件目があれば nextCursor を返す（F07 の処理フローと同じ考え方）。
   * 読み込み中に新しい行が増えても、キーで続きを決めるので重複・欠落しない。
   */
  function paginate(items, keyOf, dirs, cursor, map) {
    const sorted = [...items].sort((x, y) => compareKeys(keyOf(x), keyOf(y), dirs));
    let start = 0;
    if (cursor) {
      const ck = decodeCursor(cursor);
      start = sorted.findIndex((it) => compareKeys(keyOf(it), ck, dirs) > 0);
      if (start < 0) start = sorted.length;
    }
    const slice = sorted.slice(start, start + PAGE_SIZE + 1);
    const page = slice.slice(0, PAGE_SIZE);
    return {
      items: page.map(map),
      nextCursor: slice.length > PAGE_SIZE ? encodeCursor(keyOf(page[page.length - 1])) : null,
    };
  }

  /* ---------------- 入力チェック ---------------- */

  function fail(fieldErrors) {
    if (fieldErrors.length) throw new ApiError(400, fieldErrors[0].message, fieldErrors);
  }

  function checkPostBody(body, imageCount) {
    const n = U.countChars(body);
    if (n === 0 && imageCount === 0) fail([{ field: 'body', message: '本文か画像を入力してください' }]);
    if (n > 280) fail([{ field: 'body', message: '280文字以内で入力してください' }]);
  }

  function checkCommentBody(body) {
    const n = U.countChars(body);
    if (n === 0) fail([{ field: 'body', message: 'コメントを入力してください' }]);
    if (n > 140) fail([{ field: 'body', message: '140文字以内で入力してください' }]);
  }

  /* ================= F01・F02 認証 ================= */

  async function signup({ email, password, handle, displayName }) {
    await net();
    email = String(email || '').trim().toLowerCase();
    handle = String(handle || '').trim().replace(/^@/, '');
    displayName = U.cleanText(displayName);
    password = String(password || '');

    const errors = [];
    if (!email) errors.push({ field: 'email', message: 'メールアドレスを入力してください' });
    else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || email.length > 254) errors.push({ field: 'email', message: 'メールアドレスの形式が正しくありません' });
    if (!password) errors.push({ field: 'password', message: 'パスワードを入力してください' });
    else if (password.length < 8 || password.length > 72) errors.push({ field: 'password', message: 'パスワードは8〜72文字で入力してください' });
    else if (!/[A-Za-z]/.test(password) || !/[0-9]/.test(password)) errors.push({ field: 'password', message: '英字と数字をそれぞれ1文字以上含めてください' });
    if (!handle) errors.push({ field: 'handle', message: 'ID を入力してください' });
    else if (!/^[A-Za-z0-9_]{3,15}$/.test(handle)) errors.push({ field: 'handle', message: '3〜15文字の英数字と _ で入力してください' });
    if (!displayName) errors.push({ field: 'displayName', message: '表示名を入力してください' });
    else if (Array.from(displayName).length > 30) errors.push({ field: 'displayName', message: '30文字以内で入力してください' });
    fail(errors);

    // 409: 重複（handle は大文字小文字を区別しない）
    const dup = [];
    if (db.users.some((u) => u.email === email)) dup.push({ field: 'email', message: 'このメールアドレスは既に登録されています' });
    if (findUserByHandle(handle)) dup.push({ field: 'handle', message: 'このIDは既に使われています' });
    if (dup.length) throw new ApiError(409, dup[0].message, dup);

    const ts = nowIso();
    const user = {
      id: ++db.seq.user, email, password, handle, displayName,
      bio: null, avatarKey: null, createdAt: ts, updatedAt: ts,
    };
    db.users.push(user);
    commit();
    localStorage.setItem(SESSION_KEY, String(user.id)); // 自動ログイン
    return toMe(user);
  }

  async function login({ email, password }) {
    await net();
    const errors = [];
    if (!String(email || '').trim()) errors.push({ field: 'email', message: 'メールアドレスを入力してください' });
    if (!password) errors.push({ field: 'password', message: 'パスワードを入力してください' });
    fail(errors);
    const user = db.users.find((u) => u.email === String(email).trim().toLowerCase());
    // どちらが違うかは明かさない
    if (!user || user.password !== password) throw new ApiError(401, 'メールアドレスまたはパスワードが違います');
    localStorage.setItem(SESSION_KEY, String(user.id));
    return toMe(user);
  }

  async function logout() {
    localStorage.removeItem(SESSION_KEY);
    pendingUploads.clear();
  }

  /** GET /auth/me（起動時のログイン確認なので同期で返す） */
  function currentUser() {
    try {
      return toMe(requireLogin());
    } catch (e) {
      return null;
    }
  }

  /** ログイン画面に出すデモアカウント（デモ専用。本番 API にはない） */
  function demoAccounts() {
    return db.users.slice(0, 8).map((u) => ({ ...toUser(u, null), email: u.email }));
  }

  /* ================= F03・F04 プロフィール ================= */

  async function getUser(handle) {
    await net();
    const me = requireLogin();
    const u = findUserByHandle(handle);
    if (!u) throw new ApiError(404, 'ユーザーが見つかりません');
    return {
      ...toUser(u, me),
      followingCount: db.follows.filter((f) => f.followerId === u.id).length,
      followerCount: db.follows.filter((f) => f.followeeId === u.id).length,
      isMe: u.id === me.id,
    };
  }

  async function getUserPosts(handle, cursor) {
    await net();
    const me = requireLogin();
    const u = findUserByHandle(handle);
    if (!u) throw new ApiError(404, 'ユーザーが見つかりません');
    return paginate(db.posts.filter((p) => p.userId === u.id), (p) => [p.createdAt, p.id], ['desc', 'desc'], cursor, (p) => toPost(p, me));
  }

  async function updateMe({ displayName, bio, avatarKey, removeAvatar }) {
    await net();
    const me = requireLogin();
    displayName = U.cleanText(displayName);
    bio = U.cleanText(bio);
    const errors = [];
    if (!displayName) errors.push({ field: 'displayName', message: '表示名を入力してください' });
    else if (Array.from(displayName).length > 30) errors.push({ field: 'displayName', message: '30文字以内で入力してください' });
    if (Array.from(bio).length > 160) errors.push({ field: 'bio', message: '160文字以内で入力してください' });
    fail(errors);

    if (avatarKey) {
      const up = pendingUploads.get(avatarKey);
      if (!up || up.uploaderId !== me.id || up.purpose !== 'avatar') throw new ApiError(400, '画像が不正です');
    }

    const oldKey = me.avatarKey;
    if (avatarKey) {
      db.images[avatarKey] = pendingUploads.get(avatarKey).url;
      me.avatarKey = avatarKey;
    } else if (removeAvatar) {
      me.avatarKey = null;
    }
    if (oldKey && oldKey !== me.avatarKey) delete db.images[oldKey]; // 古いアイコン画像も削除（S3 の削除に相当）
    me.displayName = displayName;
    me.bio = bio || null; // 空欄は NULL
    me.updatedAt = nowIso();
    commit();
    if (avatarKey) pendingUploads.delete(avatarKey);
    return toMe(me);
  }

  /* ================= F05〜F08 投稿・タイムライン ================= */

  async function getTimeline(tab = 'all', cursor = null) {
    await net();
    const me = requireLogin();
    if (tab !== 'all' && tab !== 'following') throw new ApiError(400, '読み込めませんでした');
    let posts = db.posts;
    if (tab === 'following') {
      // R11: 自分の投稿も含める
      const ids = new Set(db.follows.filter((f) => f.followerId === me.id).map((f) => f.followeeId));
      ids.add(me.id);
      posts = posts.filter((p) => ids.has(p.userId));
    }
    return paginate(posts, (p) => [p.createdAt, p.id], ['desc', 'desc'], cursor, (p) => toPost(p, me));
  }

  async function createPost({ body, imageKeys = [] }) {
    await net();
    const me = requireLogin();
    body = U.cleanText(body);
    if (imageKeys.length > 4) fail([{ field: 'imageKeys', message: '画像は4枚までです' }]);
    if (new Set(imageKeys).size !== imageKeys.length) throw new ApiError(400, '画像が不正です');
    for (const key of imageKeys) {
      const up = pendingUploads.get(key);
      // 自分が POST /images でアップロードしたキーだけを紐づけられる
      if (!up || up.uploaderId !== me.id || up.purpose !== 'post') throw new ApiError(400, '画像が不正です');
    }
    checkPostBody(body, imageKeys.length);

    const ts = nowIso();
    const post = { id: ++db.seq.post, userId: me.id, body, createdAt: ts, updatedAt: ts };
    db.posts.push(post);
    imageKeys.forEach((key, i) => {
      db.images[key] = pendingUploads.get(key).url;
      db.postImages.push({ postId: post.id, imageKey: key, sortOrder: i });
    });
    commit();
    imageKeys.forEach((key) => pendingUploads.delete(key));
    return toPost(post, me);
  }

  async function getPost(id) {
    await net();
    const me = requireLogin();
    const p = findPost(id);
    if (!p) throw new ApiError(404, '投稿が見つかりません');
    return toPost(p, me);
  }

  function requireOwnPost(id, me) {
    const p = findPost(id);
    if (!p) throw new ApiError(404, '投稿が見つかりません');
    // 本人確認は API 側で必ず行う（UI でメニューを隠すだけにしない）
    if (p.userId !== me.id) throw new ApiError(403, 'この操作は許可されていません');
    return p;
  }

  async function updatePost(id, { body }) {
    await net();
    const me = requireLogin();
    const p = requireOwnPost(id, me);
    body = U.cleanText(body);
    const imageCount = db.postImages.filter((i) => i.postId === p.id).length;
    checkPostBody(body, imageCount);
    if (body !== p.body) { // 変わらない更新では updated_at を更新しない
      p.body = body;
      p.updatedAt = nowIso();
      commit();
    }
    return toPost(p, me);
  }

  async function deletePost(id) {
    await net();
    const me = requireLogin();
    const p = requireOwnPost(id, me);
    // R09・R15: 画像・コメント・いいねも削除（DB の CASCADE と S3 の削除に相当）
    db.postImages.filter((i) => i.postId === p.id).forEach((i) => delete db.images[i.imageKey]);
    db.postImages = db.postImages.filter((i) => i.postId !== p.id);
    db.comments = db.comments.filter((c) => c.postId !== p.id);
    db.likes = db.likes.filter((l) => l.postId !== p.id);
    db.posts = db.posts.filter((x) => x.id !== p.id);
    commit();
  }

  /* ================= F09・F10 コメント ================= */

  async function getComments(postId, cursor) {
    await net();
    requireLogin();
    if (!findPost(postId)) throw new ApiError(404, '投稿が見つかりません');
    // 古い順（会話の流れが読める）
    return paginate(db.comments.filter((c) => c.postId === Number(postId)), (c) => [c.createdAt, c.id], ['asc', 'asc'], cursor, toComment);
  }

  const commentCountOf = (postId) => db.comments.filter((c) => c.postId === Number(postId)).length;

  async function createComment(postId, { body }) {
    await net();
    const me = requireLogin();
    if (!findPost(postId)) throw new ApiError(404, '投稿が見つかりません');
    body = U.cleanText(body);
    checkCommentBody(body);
    const ts = nowIso();
    const c = { id: ++db.seq.comment, postId: Number(postId), userId: me.id, body, createdAt: ts, updatedAt: ts };
    db.comments.push(c);
    commit();
    return { comment: toComment(c), commentCount: commentCountOf(postId) };
  }

  function requireOwnComment(id, me) {
    const c = db.comments.find((x) => x.id === Number(id));
    if (!c) throw new ApiError(404, 'コメントは削除されています');
    if (c.userId !== me.id) throw new ApiError(403, 'この操作は許可されていません');
    return c;
  }

  async function updateComment(id, { body }) {
    await net();
    const me = requireLogin();
    const c = requireOwnComment(id, me);
    body = U.cleanText(body);
    checkCommentBody(body);
    if (body !== c.body) {
      c.body = body;
      c.updatedAt = nowIso();
      commit();
    }
    return toComment(c);
  }

  async function deleteComment(id) {
    await net();
    const me = requireLogin();
    const c = requireOwnComment(id, me);
    db.comments = db.comments.filter((x) => x.id !== c.id);
    commit();
    return { postId: c.postId, commentCount: commentCountOf(c.postId) };
  }

  /* ================= F11 いいね（冪等） ================= */

  function likeState(postId, me) {
    return {
      likeCount: db.likes.filter((l) => l.postId === postId).length,
      likedByMe: db.likes.some((l) => l.postId === postId && l.userId === me.id),
    };
  }

  async function like(postId) {
    await net();
    const me = requireLogin();
    const p = findPost(postId);
    if (!p) throw new ApiError(404, '投稿が見つかりません');
    // 主キー (user_id, post_id) 相当：既にあれば何もしない（ON CONFLICT DO NOTHING）
    if (!db.likes.some((l) => l.postId === p.id && l.userId === me.id)) {
      db.likes.push({ userId: me.id, postId: p.id, createdAt: nowIso() });
      commit();
    }
    return likeState(p.id, me);
  }

  async function unlike(postId) {
    await net();
    const me = requireLogin();
    const p = findPost(postId);
    if (!p) throw new ApiError(404, '投稿が見つかりません');
    const before = db.likes.length;
    db.likes = db.likes.filter((l) => !(l.postId === p.id && l.userId === me.id));
    if (db.likes.length !== before) commit();
    return likeState(p.id, me);
  }

  /* ================= F13・F14 フォロー ================= */

  function followTarget(handle, me) {
    const u = findUserByHandle(handle);
    if (!u) throw new ApiError(404, 'ユーザーが見つかりません');
    if (u.id === me.id) throw new ApiError(400, '自分自身はフォローできません'); // R06
    return u;
  }

  const followState = (u, me) => ({
    followedByMe: db.follows.some((f) => f.followerId === me.id && f.followeeId === u.id),
    followerCount: db.follows.filter((f) => f.followeeId === u.id).length,
  });

  async function follow(handle) {
    await net();
    const me = requireLogin();
    const u = followTarget(handle, me);
    if (!db.follows.some((f) => f.followerId === me.id && f.followeeId === u.id)) {
      db.follows.push({ followerId: me.id, followeeId: u.id, createdAt: nowIso() });
      commit();
    }
    return followState(u, me);
  }

  async function unfollow(handle) {
    await net();
    const me = requireLogin();
    const u = followTarget(handle, me);
    const before = db.follows.length;
    db.follows = db.follows.filter((f) => !(f.followerId === me.id && f.followeeId === u.id));
    if (db.follows.length !== before) commit();
    return followState(u, me);
  }

  async function getFollowList(handle, kind, cursor) {
    await net();
    const me = requireLogin();
    const u = findUserByHandle(handle);
    if (!u) throw new ApiError(404, 'ユーザーが見つかりません');
    const rows = kind === 'following'
      ? db.follows.filter((f) => f.followerId === u.id).map((f) => ({ at: f.createdAt, user: findUser(f.followeeId) }))
      : db.follows.filter((f) => f.followeeId === u.id).map((f) => ({ at: f.createdAt, user: findUser(f.followerId) }));
    // フォロー日時の新しい順（内部キーは (follows.created_at, ユーザーid)）
    return paginate(rows, (r) => [r.at, r.user.id], ['desc', 'desc'], cursor, (r) => toUser(r.user, me));
  }

  /* ================= F15 ユーザー検索 ================= */

  async function searchUsers(q, cursor) {
    await net();
    const me = requireLogin();
    const term = String(q ?? '').trim().replace(/^@/, '');
    if (Array.from(term).length > 50) fail([{ field: 'q', message: '50文字以内で入力してください' }]);
    const others = db.users.filter((u) => u.id !== me.id); // 自分自身は含めない

    if (!term) {
      // 空のときは「新しく参加したユーザー」
      return paginate(others, (u) => [u.createdAt, u.id], ['desc', 'desc'], cursor, (u) => toUser(u, me));
    }

    // 部分一致・大文字小文字を区別しない。includes を使うので % や _ はワイルドカードにならずリテラル扱い。
    // 検索対象は handle と表示名のみ（メールアドレス・自己紹介は対象外）。
    const t = term.toLowerCase();
    const rows = others
      .filter((u) => u.handle.toLowerCase().includes(t) || u.displayName.toLowerCase().includes(t))
      .map((u) => {
        const h = u.handle.toLowerCase();
        const rank = h === t ? 0 : h.startsWith(t) ? 1 : 2; // 完全一致 → 前方一致 → その他
        return { rank, u };
      });
    return paginate(rows, (r) => [r.rank, r.u.createdAt, r.u.id], ['asc', 'desc', 'desc'], cursor, (r) => toUser(r.u, me));
  }

  /* ================= F12 画像アップロード ================= */

  async function uploadImage(file, purpose) {
    const me = requireLogin();
    if (!file) throw new ApiError(400, '画像を選択してください');
    if (file.size > U.MAX_IMAGE_BYTES) throw new ApiError(413, '画像は5MB以下にしてください');
    const type = await U.detectImageType(file); // 拡張子ではなく中身で判定
    if (!type) throw new ApiError(415, 'jpeg・png・gif・webp のみ使えます');
    let url;
    try {
      url = await U.resizeToDataUrl(file, purpose === 'avatar' ? 400 : 1200);
    } catch (e) {
      throw new ApiError(415, 'jpeg・png・gif・webp のみ使えます');
    }
    await net();
    const d = new Date();
    const ext = type.split('/')[1].replace('jpeg', 'jpg');
    // 元のファイル名は使わず UUID をキーにする
    const imageKey = `${purpose === 'avatar' ? 'avatars' : 'posts'}/${d.getFullYear()}/${String(d.getMonth() + 1).padStart(2, '0')}/${U.uuid()}.${ext}`;
    pendingUploads.set(imageKey, { url, uploaderId: me.id, purpose });
    return { imageKey, url };
  }

  return {
    reset, isNetworkFailing, setNetworkFailing,
    signup, login, logout, currentUser, demoAccounts,
    getUser, getUserPosts, updateMe,
    getTimeline, createPost, getPost, updatePost, deletePost,
    getComments, createComment, updateComment, deleteComment,
    like, unlike,
    follow, unfollow,
    getFollowing: (handle, cursor) => getFollowList(handle, 'following', cursor),
    getFollowers: (handle, cursor) => getFollowList(handle, 'followers', cursor),
    searchUsers,
    uploadImage,
  };
})();
