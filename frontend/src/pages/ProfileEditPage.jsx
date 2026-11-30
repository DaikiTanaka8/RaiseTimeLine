import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { statusOf, toFormErrors } from '../api/errors.js'
import { updateMe } from '../api/userApi.js'
import { useAuth } from '../auth/useAuth.js'
import Avatar from '../components/Avatar.jsx'
import FormField from '../components/FormField.jsx'
import PageHead from '../components/PageHead.jsx'
import { useToast } from '../toast/useToast.js'
import { cleanText, countChars } from '../utils/text.js'
import { profilePath } from '../utils/user.js'

// 入力ルールは docs/機能定義書/F04-プロフィール編集.md（バックエンドの UserService と同じ）
const MAX_DISPLAY_NAME = 30
const MAX_BIO = 160

/** 送信前の形式チェック. 最終的な検証はサーバーが行う. */
function validate(values) {
  const fields = {}
  const displayName = cleanText(values.displayName)
  if (!displayName) fields.displayName = '表示名を入力してください'
  else if (countChars(displayName) > MAX_DISPLAY_NAME)
    fields.displayName = `表示名は${MAX_DISPLAY_NAME}文字以内で入力してください`
  if (countChars(values.bio) > MAX_BIO) fields.bio = `自己紹介は${MAX_BIO}文字以内で入力してください`
  return fields
}

/**
 * S06 プロフィール編集（F04）. 対象は常にログイン中の自分. handle は表示のみで変更できない.
 * 保存するとナビの表示名も更新し、プロフィール（S05）へ戻る.
 * アイコン画像の変更は画像アップロード（F12）の実装時に追加する.
 */
export default function ProfileEditPage() {
  const { user, updateUser } = useAuth()
  const navigate = useNavigate()
  const showToast = useToast()
  const [values, setValues] = useState({ displayName: user.displayName, bio: user.bio ?? '' })
  const [errors, setErrors] = useState({ fields: {}, message: '' })
  const [submitting, setSubmitting] = useState(false)
  const back = profilePath(user.handle)

  const handleChange = (e) => setValues({ ...values, [e.target.name]: e.target.value })

  const handleSubmit = async (e) => {
    e.preventDefault()
    const fields = validate(values)
    if (Object.keys(fields).length > 0) {
      setErrors({ fields, message: '' })
      return
    }
    setErrors({ fields: {}, message: '' })
    setSubmitting(true)
    try {
      const updated = await updateMe(values)
      updateUser({ displayName: updated.displayName, bio: updated.bio, avatarUrl: updated.avatarUrl })
      showToast('プロフィールを保存しました')
      navigate(back)
    } catch (error) {
      setSubmitting(false)
      // 401 はログイン切れとして S01 へ移る
      if (statusOf(error) !== 401) setErrors(toFormErrors(error))
    }
  }

  return (
    <>
      <PageHead title="プロフィールを編集" fallback={back} />
      <form className="settings-form" onSubmit={handleSubmit} noValidate>
        <div className="field">
          <span className="field-label">アイコン</span>
          <div className="avatar-edit">
            {/* 既定アイコンは表示名の頭文字なので、入力中の表示名で表示する */}
            <Avatar
              user={{ ...user, displayName: cleanText(values.displayName) || user.displayName }}
              size="xl"
            />
            <p className="field-hint">アイコン画像の変更は今後対応予定です</p>
          </div>
        </div>
        <FormField
          name="displayName"
          label={
            <>
              表示名 <span className="req">必須</span>
            </>
          }
          autoComplete="nickname"
          max={MAX_DISPLAY_NAME}
          value={values.displayName}
          onChange={handleChange}
          error={errors.fields.displayName}
        />
        <FormField
          name="bio"
          label="自己紹介"
          multiline
          rows={4}
          placeholder="自己紹介を書いてみましょう"
          max={MAX_BIO}
          value={values.bio}
          onChange={handleChange}
          error={errors.fields.bio}
        />
        <div className="field">
          <span className="field-label">ID（handle）</span>
          <div className="readonly">@{user.handle}</div>
          <p className="field-hint">ID は変更できません</p>
        </div>
        {errors.message && (
          <p className="form-error" role="alert">
            {errors.message}
          </p>
        )}
        <div className="form-actions">
          <Link className="btn btn-ghost" to={back}>
            キャンセル
          </Link>
          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? '保存中…' : '保存'}
          </button>
        </div>
      </form>
    </>
  )
}
