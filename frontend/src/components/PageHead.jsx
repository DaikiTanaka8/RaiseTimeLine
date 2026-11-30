import { useLocation, useNavigate } from 'react-router'
import { BackIcon } from './Icons.jsx'

/**
 * 戻るボタン付きのページ見出し. 履歴があれば 1 つ前へ、URL を直接開いたときは fallback へ戻る.
 *
 * @param sub 見出しの下に小さく出す文字（@handle など）
 */
export default function PageHead({ title, sub, fallback = '/' }) {
  const navigate = useNavigate()
  const location = useLocation()
  const goBack = () => (location.key !== 'default' ? navigate(-1) : navigate(fallback))
  return (
    <header className="page-head">
      <button type="button" className="icon-btn back" aria-label="戻る" onClick={goBack}>
        <BackIcon />
      </button>
      <div className="page-head-text">
        <h1>{title}</h1>
        {sub && <p className="sub">{sub}</p>}
      </div>
    </header>
  )
}
