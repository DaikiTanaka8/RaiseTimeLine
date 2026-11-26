'use strict';

/**
 * デモ用の初期データ。
 * テーブル構成は docs/DB設計.md（users / posts / post_images / comments / likes / follows）に合わせている。
 * ※ 閲覧数・インプレッションの項目は持たない（差別化ポイント）。
 */
const Seed = (() => {
  const DEMO_PASSWORD = 'password1';

  // [handle, 表示名, 自己紹介, 何日前に登録したか]
  const USERS = [
    ['tanaka', '田中 太郎', 'RaiseTech 中級編を受講中。Java と Spring Boot を勉強しています。', 30],
    ['sato', '佐藤 花子', 'フロントエンド担当。React と CSS が好き。猫を2匹飼っています🐈', 28],
    ['suzuki', '鈴木 一郎', 'インフラ勉強中。AWS と Terraform で毎日エラーと戦っています。', 25],
    ['takahashi', '高橋 美咲', 'Web デザイナー → エンジニア転向中。カフェで作業するのが日課。', 20],
    ['tanaka_dev', 'たなか（開発用）', '田中の検証用アカウントです。', 14],
    ['kenta_tanaka', '田中 健太', '新卒1年目。毎日1コミットが目標。', 10],
    ['watanabe', '渡辺 さくら', 'PostgreSQL と SQL チューニングが好きです。', 6],
    ['newbie_99', '新人 ゆう', '', 1],
  ];

  // [handle, 何分前, 本文, 画像ラベル配列, 編集済みか]
  const POSTS = [
    ['tanaka', 60 * 24 * 9, '今日から RaiseTimeLine の設計を始めました。まずは要件定義書から！', [], false],
    ['sato', 60 * 24 * 9 - 30, 'React 19 の新機能を触ってみた。use フックが便利。', [], false],
    ['suzuki', 60 * 24 * 8, 'Terraform で VPC を作るところまでできた。サブネットの CIDR 設計で1時間溶けた…', ['VPC 構成図'], false],
    ['takahashi', 60 * 24 * 8 - 120, '新しいカフェを開拓しました。電源とWi-Fiあり、作業しやすい☕', ['カフェ', '作業スペース'], false],
    ['watanabe', 60 * 24 * 7, 'インデックスを貼ったらクエリが 1200ms → 8ms になった。EXPLAIN ANALYZE 最高。', [], false],
    ['kenta_tanaka', 60 * 24 * 7 - 60, '毎日1コミット、30日連続達成しました！', [], false],
    ['tanaka', 60 * 24 * 6, 'ER 図を描いた。いいねとフォローは複合主キーにして二重登録を DB で防ぐ方針。', ['ER 図'], false],
    ['sato', 60 * 24 * 6 - 200, 'CSS Grid で画像 1〜4 枚のレイアウトを作るの、思ったより奥が深い。', ['1枚', '2枚', '3枚', '4枚'], false],
    ['suzuki', 60 * 24 * 5, 'SSH を開けずに SSM Session Manager で EC2 に入れるの、セキュリティ的にもすごく良い。', [], false],
    ['takahashi', 60 * 24 * 5 - 90, '配色を考えるのが一番楽しい時間かもしれない。', ['カラーパレット'], false],
    ['tanaka_dev', 60 * 24 * 5 - 300, 'テスト投稿です。', [], false],
    ['watanabe', 60 * 24 * 4, 'カーソル方式のページング、OFFSET より速くて重複も出ないので好き。', [], false],
    ['kenta_tanaka', 60 * 24 * 4 - 100, 'JUnit のテストが全部グリーンになった瞬間の気持ちよさ。', [], false],
    ['tanaka', 60 * 24 * 3 + 600, 'Spring Security で JWT を HttpOnly Cookie に入れる構成にした。JS から読めないのが安心。', [], true],
    ['sato', 60 * 24 * 3 + 300, '週末は猫と一緒にコードレビュー。', ['ねこ', 'ねこ2'], false],
    ['suzuki', 60 * 24 * 3, 'terraform plan の差分を読むのが少しずつ速くなってきた気がする。', [], false],
    ['takahashi', 60 * 24 * 3 - 200, 'Figma でワイヤーフレームを作ってから実装すると手戻りが少ない。', [], false],
    ['watanabe', 60 * 24 * 2 + 500, 'N+1 問題、気づかないうちに起きているので怖い。ログで SQL の本数を数えよう。', [], false],
    ['kenta_tanaka', 60 * 24 * 2 + 200, '今日はペアプロで Flyway のマイグレーションを書いた。既存ファイルは書き換えない、を学んだ。', [], false],
    ['tanaka', 60 * 24 * 2, 'インプレッション数を表示しない SNS、数字を気にしなくていいので気持ちが楽。', [], false],
    ['sato', 60 * 24 * 2 - 120, '無限スクロールを IntersectionObserver で実装中。', [], false],
    ['suzuki', 60 * 24 + 700, 'ALB のヘルスチェックが通らず悩んでいたら、セキュリティグループの設定漏れでした。', [], false],
    ['takahashi', 60 * 24 + 400, '夕焼けがきれいだった。', ['夕焼け'], false],
    ['watanabe', 60 * 24 + 100, 'UNIQUE 制約は最後の砦。アプリ側のチェックだけに頼らない。', [], false],
    ['tanaka', 60 * 24, '画像はファイル名を信用せず UUID にする。拡張子ではなく中身で形式を判定する。メモ。', [], false],
    ['kenta_tanaka', 60 * 20, '先輩に「コミットメッセージは未来の自分への手紙」と言われた。', [], false],
    ['sato', 60 * 16, 'いいねボタンは楽観的更新にすると体感がかなり速くなる。', [], false],
    ['suzuki', 60 * 12, 'S3 バケットは非公開にして、署名付き URL で表示する構成にした。', ['S3'], false],
    ['takahashi', 60 * 9, 'コメントの「編集済み」表示、さりげないけど大事。', [], false],
    ['watanabe', 60 * 7, '日時は UTC で保存、表示はブラウザのタイムゾーンで。', [], false],
    ['tanaka', 60 * 5, '今日の勉強メモ：\n・カーソル方式ページング\n・冪等な API 設計\n・BCrypt でパスワードハッシュ', ['勉強メモ', 'ノート'], false],
    ['sato', 60 * 3, 'デザインレビューのコメントがたくさん付いたので一つずつ対応中！みなさんありがとうございます。', [], false],
    ['kenta_tanaka', 60 * 2, 'お昼はカレー🍛', [], false],
    ['suzuki', 90, 'Terraform の state ファイルは Git に入れない。大事なのでもう一度。', [], false],
    ['takahashi', 40, 'ポートフォリオのトップページをリニューアルしました。', ['ポートフォリオ'], false],
    ['watanabe', 12, 'これから DB 設計のレビュー会です。', [], false],
  ];

  // [投稿のインデックス, コメントする handle, 何分前, 本文]
  const COMMENTS = [
    [0, 'sato', 60 * 24 * 9 - 10, '応援してます！'],
    [0, 'suzuki', 60 * 24 * 9 - 5, 'インフラは任せて！'],
    [2, 'tanaka', 60 * 24 * 8 - 30, 'CIDR、/16 と /24 で迷いますよね'],
    [4, 'tanaka', 60 * 24 * 7 + 10, 'すごい改善！'],
    [4, 'kenta_tanaka', 60 * 24 * 7 + 5, 'EXPLAIN の読み方教えてほしいです'],
    [6, 'watanabe', 60 * 24 * 6 - 20, '複合主キー、良い判断だと思います'],
    [13, 'suzuki', 60 * 24 * 3 + 500, 'SameSite も忘れずに！'],
    [19, 'sato', 60 * 24 * 2 - 30, 'わかります。投稿そのものに集中できる'],
    [19, 'takahashi', 60 * 24 * 2 - 40, '数字を気にしない場所、大事'],
    [30, 'sato', 60 * 4, 'まとめ助かります！'],
  ];

  // 1 件の投稿（sato の「デザインレビュー」）に 25 件のコメントを付けて「さらに読み込む」を確認できるようにする
  const MANY_COMMENTS_POST = 31;
  const MANY_COMMENT_TEXTS = [
    'ボタンの余白、もう少し広くてもいいかも', '配色すごく良いです', 'アイコンのサイズ統一したいですね',
    'フォントサイズ 15px 派です', 'ホバー時の色が少し薄いかも', 'タブの下線アニメーション好き',
    'エラーメッセージの位置は入力欄の下が良さそう', 'モーダルの閉じるボタンが見つけやすい', 'ダークモードも見てみたい',
    '投稿ボタンの無効状態がわかりやすい', '文字数カウンタ、超過時の赤字が良い', '画像グリッドきれい',
    'ローディング表示があると安心', 'いいねのアニメーションかわいい', 'リンクの色をもう少し濃く',
    'ユーザーカードの自己紹介は2行で切るのが良さそう', '検索ボックスのプレースホルダーわかりやすい', '「編集済み」は控えめな色で◎',
    '確認ダイアログの文言が丁寧', 'フォロー解除のホバー表示、誤操作防止になりますね', '空状態のメッセージが親切',
    'プロフィールのヘッダー画像は今回なし？', 'スクロール時のヘッダー固定が便利', 'お疲れさまです！', '全体的にすっきりしていて見やすいです',
  ];

  // [フォローする側, される側, 何分前]
  const FOLLOWS = [
    ['tanaka', 'sato', 60 * 24 * 27], ['tanaka', 'suzuki', 60 * 24 * 24], ['tanaka', 'takahashi', 60 * 24 * 19],
    ['sato', 'tanaka', 60 * 24 * 27], ['sato', 'suzuki', 60 * 24 * 23], ['sato', 'takahashi', 60 * 24 * 18],
    ['suzuki', 'tanaka', 60 * 24 * 24],
    ['takahashi', 'tanaka', 60 * 24 * 19], ['takahashi', 'sato', 60 * 24 * 19], ['takahashi', 'watanabe', 60 * 24 * 5],
    ['tanaka_dev', 'tanaka', 60 * 24 * 13],
    ['kenta_tanaka', 'tanaka', 60 * 24 * 9], ['kenta_tanaka', 'watanabe', 60 * 24 * 5],
    ['watanabe', 'takahashi', 60 * 24 * 5], ['watanabe', 'suzuki', 60 * 24 * 4],
  ];

  /** 毎回同じ結果になる疑似乱数（いいねの分布用） */
  function rng(seed) {
    let s = seed;
    return () => {
      s = (s * 1103515245 + 12345) % 2147483648;
      return s / 2147483648;
    };
  }

  function create() {
    const now = Date.now();
    const ago = (min) => new Date(now - min * 60 * 1000).toISOString();

    const db = {
      version: 1,
      seq: { user: 0, post: 0, comment: 0 },
      users: [],
      posts: [],
      postImages: [],
      comments: [],
      likes: [],
      follows: [],
      images: {}, // imageKey → 画像 URL（S3 の代わり）
    };

    const byHandle = {};
    USERS.forEach(([handle, displayName, bio, days]) => {
      const id = ++db.seq.user;
      const user = {
        id,
        email: `${handle.replace(/_/g, '.')}@example.com`,
        password: DEMO_PASSWORD, // ※ モックのため平文。本番は BCrypt でハッシュ化する
        handle,
        displayName,
        bio: bio || null,
        avatarKey: null,
        createdAt: ago(days * 60 * 24),
        updatedAt: ago(days * 60 * 24),
      };
      db.users.push(user);
      byHandle[handle] = user;
    });

    let variant = 0;
    POSTS.forEach(([handle, minAgo, body, labels, edited]) => {
      const id = ++db.seq.post;
      const createdAt = ago(minAgo);
      db.posts.push({
        id,
        userId: byHandle[handle].id,
        body,
        createdAt,
        updatedAt: edited ? ago(minAgo - 25) : createdAt,
      });
      labels.forEach((label, i) => {
        const key = `seed/posts/${id}-${i}.svg`;
        db.images[key] = U.sceneImage(label, variant++);
        db.postImages.push({ postId: id, imageKey: key, sortOrder: i });
      });
    });

    const addComment = (postIndex, handle, minAgo, body, edited = false) => {
      const createdAt = ago(minAgo);
      db.comments.push({
        id: ++db.seq.comment,
        postId: postIndex + 1,
        userId: byHandle[handle].id,
        body,
        createdAt,
        updatedAt: edited ? ago(minAgo - 3) : createdAt,
      });
    };
    COMMENTS.forEach(([pi, handle, minAgo, body]) => addComment(pi, handle, minAgo, body));
    const commenters = ['tanaka', 'suzuki', 'takahashi', 'watanabe', 'kenta_tanaka'];
    const baseMin = POSTS[MANY_COMMENTS_POST][1];
    MANY_COMMENT_TEXTS.forEach((text, i) => {
      addComment(MANY_COMMENTS_POST, commenters[i % commenters.length], baseMin - 2 - i * 4, text, i === 3);
    });
    db.comments.sort((a, b) => (a.createdAt < b.createdAt ? -1 : 1)).forEach((c, i) => { c.id = i + 1; });

    FOLLOWS.forEach(([from, to, minAgo]) => {
      db.follows.push({ followerId: byHandle[from].id, followeeId: byHandle[to].id, createdAt: ago(minAgo) });
    });

    const rand = rng(20261124);
    db.posts.forEach((post) => {
      db.users.forEach((user) => {
        if (user.handle === 'newbie_99') return;
        if (rand() < 0.35) {
          db.likes.push({ userId: user.id, postId: post.id, createdAt: post.createdAt });
        }
      });
    });

    return db;
  }

  return { create, DEMO_PASSWORD };
})();
