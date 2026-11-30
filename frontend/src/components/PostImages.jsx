import { useState } from 'react'
import ImageLightbox from './ImageLightbox.jsx'

/**
 * 投稿の添付画像（F12）. 1 枚は大きく、2〜4 枚はグリッドで表示する. 押すと拡大表示する.
 * URL は有効期限付きの署名付き URL（期限が切れたら投稿を取得し直すと新しい URL になる）.
 *
 * @param images [{ url, sortOrder }]（表示順に並んでいる）
 */
export default function PostImages({ images }) {
  const [opened, setOpened] = useState(null)
  if (images.length === 0) return null
  return (
    <>
      <div className={`img-grid n${images.length}`}>
        {images.map((image, i) => (
          <button
            key={image.sortOrder}
            type="button"
            className="img-cell"
            aria-label={`画像 ${i + 1}/${images.length} を拡大`}
            onClick={() => setOpened(image.url)}
          >
            <img src={image.url} alt="" loading="lazy" />
          </button>
        ))}
      </div>
      {opened && <ImageLightbox src={opened} onClose={() => setOpened(null)} />}
    </>
  )
}
