import { useCallback, useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import { searchUsers } from '../api/userApi.js'
import { SearchIcon } from '../components/Icons.jsx'
import ListStatus from '../components/ListStatus.jsx'
import UserCard from '../components/UserCard.jsx'
import { useCursorList } from '../hooks/useCursorList.js'

/** 入力が止まってから検索するまでの時間（ミリ秒）. */
const DEBOUNCE_MS = 300
/** 検索語の最大文字数（API と同じ）. */
const MAX_LENGTH = 50

/** 検索語の正規化（API と同じ）: 前後の空白を除き、先頭の @ を 1 つ取り除く. */
const normalize = (value) => value.trim().replace(/^@/, '').trim()

/**
 * S08 ユーザー検索（F15）. 検索語は URL の ?q= に置き、プロフィールから戻っても結果が残るようにする.
 * 入力が 300ms 止まったら検索する. Enter・検索ボタンではすぐに検索する（同じ語でも読み直す）.
 * 検索語が空なら「新しく参加したユーザー」を表示する.
 */
export default function SearchPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const q = searchParams.get('q') ?? ''
  const [input, setInput] = useState(q)
  // 増やすと結果を作り直して先頭から読み込む（Enter・検索ボタン）
  const [reloadKey, setReloadKey] = useState(0)
  const inputRef = useRef(null)

  // URL の検索語が外から変わったら（ナビの「ユーザーを探す」を押したなど）入力欄も合わせる
  const [prevQ, setPrevQ] = useState(q)
  if (q !== prevQ) {
    setPrevQ(q)
    setInput(q)
  }

  // 検索語ごとに履歴を増やさない（戻るで前の画面へ戻れるように）
  const commit = useCallback(
    (value) => setSearchParams(value ? { q: value } : {}, { replace: true }),
    [setSearchParams],
  )

  // デバウンス: 入力が止まってから URL に反映する
  useEffect(() => {
    if (input === q) return undefined
    const timer = setTimeout(() => commit(input), DEBOUNCE_MS)
    return () => clearTimeout(timer)
  }, [input, q, commit])

  useEffect(() => {
    inputRef.current?.focus()
  }, [])

  const handleSubmit = (e) => {
    e.preventDefault()
    commit(input)
    setReloadKey((k) => k + 1)
  }

  const term = normalize(q)
  return (
    <>
      <header className="page-head">
        <h1>ユーザーを探す</h1>
      </header>
      <form className="search-box" role="search" onSubmit={handleSubmit}>
        <div className="search-input">
          <SearchIcon />
          <input
            ref={inputRef}
            type="search"
            name="q"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            maxLength={MAX_LENGTH}
            placeholder="名前または @ID で検索"
            autoComplete="off"
            aria-label="ユーザー検索"
          />
        </div>
        <button type="submit" className="btn btn-primary">
          検索
        </button>
      </form>
      <h2 className="section-title">{term ? `「${term}」の検索結果` : '新しく参加したユーザー'}</h2>
      {/* 検索語が変わったら作り直す. 前の検索のリクエストは中断され、古い結果で上書きされない */}
      <SearchResults key={`${term}:${reloadKey}`} term={term} />
    </>
  )
}

/** 検索結果のユーザーカード一覧（20 件ずつ. 無限スクロール）. */
function SearchResults({ term }) {
  const fetchPage = useCallback((cursor, signal) => searchUsers(term, cursor, signal), [term])
  // ユーザーオブジェクトに id はないので handle で重複を除く
  const { items, setItems, status, loadMore, retry } = useCursorList(fetchPage, {
    keyOf: (u) => u.handle,
  })

  const updateUser = (handle, patch) =>
    setItems((prev) => prev.map((u) => (u.handle === handle ? { ...u, ...patch } : u)))

  return (
    <div>
      {items.map((u) => (
        <UserCard key={u.handle} user={u} onChange={(patch) => updateUser(u.handle, patch)} />
      ))}
      <ListStatus
        status={status}
        itemCount={items.length}
        onLoadMore={loadMore}
        onRetry={retry}
        emptyMessage={term ? '該当するユーザーが見つかりません' : 'まだほかのユーザーがいません'}
      />
    </div>
  )
}
