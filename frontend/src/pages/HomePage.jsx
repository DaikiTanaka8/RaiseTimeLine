import { useRef, useState } from 'react'
import Composer from '../components/Composer.jsx'
import Timeline from '../components/Timeline.jsx'

const TABS = [
  { key: 'all', label: 'すべて' },
  { key: 'following', label: 'フォロー中' },
]

/** S03 ホーム（F05 投稿作成・F07 タイムライン）. */
export default function HomePage() {
  const [tab, setTab] = useState('all')
  // 増やすと Timeline を作り直して先頭から読み込む
  const [reloadKey, setReloadKey] = useState(0)
  const timelineRef = useRef(null)

  const reload = () => setReloadKey((k) => k + 1)

  // 同じタブを押し直しても先頭から再取得する
  const selectTab = (key) => {
    setTab(key)
    reload()
  }

  // 新着バナー: 最上部へ移動して最新を読み込む
  const showNewPosts = () => {
    window.scrollTo({ top: 0, behavior: 'smooth' })
    reload()
  }

  // 自分の投稿は「すべて」「フォロー中」のどちらにも含まれるので先頭に追加する
  const handlePosted = (post) => timelineRef.current?.prepend(post)

  return (
    <>
      <header className="page-head">
        <h1>ホーム</h1>
      </header>
      <Composer onPosted={handlePosted} />
      <nav className="tabs" role="tablist" aria-label="タイムラインの種類">
        {TABS.map((t) => (
          <button
            key={t.key}
            type="button"
            role="tab"
            className={`tab${t.key === tab ? ' active' : ''}`}
            aria-selected={t.key === tab}
            onClick={() => selectTab(t.key)}
          >
            {t.label}
          </button>
        ))}
      </nav>
      <Timeline key={`${tab}:${reloadKey}`} ref={timelineRef} tab={tab} onReload={showNewPosts} />
    </>
  )
}
