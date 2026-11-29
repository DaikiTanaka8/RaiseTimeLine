import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { toFormErrors } from '../api/errors.js'
import { useAuth } from '../auth/useAuth.js'
import AuthLayout from '../components/AuthLayout.jsx'
import FormField from '../components/FormField.jsx'

// 入力ルールは docs/機能定義書/F01-ユーザー登録.md（バックエンドの SignupRequest と同じ）
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const PASSWORD = /^(?=.*[A-Za-z])(?=.*[0-9])[\x21-\x7E]{8,72}$/
const HANDLE = /^[A-Za-z0-9_]{3,15}$/

/** 送信前の形式チェック. 最終的な検証・重複チェックはサーバーが行う. */
function validate(values) {
  const fields = {}
  const email = values.email.trim()
  if (!email) fields.email = 'メールアドレスを入力してください'
  else if (!EMAIL.test(email) || email.length > 254)
    fields.email = 'メールアドレスの形式が正しくありません'

  if (!values.password) fields.password = 'パスワードを入力してください'
  else if (!PASSWORD.test(values.password))
    fields.password =
      'パスワードは8〜72文字の半角英数記号で、英字と数字をそれぞれ1文字以上含めてください'

  if (!values.handle) fields.handle = 'IDを入力してください'
  else if (!HANDLE.test(values.handle)) fields.handle = 'IDは3〜15文字の半角英数字と_で入力してください'

  const displayName = values.displayName.trim()
  if (!displayName) fields.displayName = '表示名を入力してください'
  else if (displayName.length > 30) fields.displayName = '表示名は30文字以内で入力してください'

  return fields
}

/** S02 新規登録（F01）. 登録に成功するとそのままログイン状態になる. */
export default function SignupPage() {
  const { signup } = useAuth()
  const navigate = useNavigate()
  const [values, setValues] = useState({ email: '', password: '', handle: '', displayName: '' })
  const [errors, setErrors] = useState({ fields: {}, message: '' })
  const [submitting, setSubmitting] = useState(false)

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
      await signup(values)
      navigate('/', { replace: true })
    } catch (error) {
      // 400（形式）・409（メール／ID の重複）は項目ごとに表示する
      setErrors(toFormErrors(error))
      setSubmitting(false)
    }
  }

  return (
    <AuthLayout
      title="アカウントを作成"
      footer={
        <>
          すでにアカウントをお持ちの方は <Link to="/login">ログイン</Link>
        </>
      }
    >
      <form onSubmit={handleSubmit} noValidate>
        <FormField
          name="email"
          label="メールアドレス"
          type="email"
          autoComplete="email"
          hint="ほかのユーザーには公開されません"
          value={values.email}
          onChange={handleChange}
          error={errors.fields.email}
        />
        <FormField
          name="password"
          label="パスワード"
          type="password"
          autoComplete="new-password"
          hint="8〜72文字・英字と数字をそれぞれ1文字以上"
          value={values.password}
          onChange={handleChange}
          error={errors.fields.password}
        />
        <FormField
          name="handle"
          label="ID（handle）"
          prefix="@"
          autoComplete="off"
          hint="3〜15文字の英数字と _。登録後は変更できません"
          value={values.handle}
          onChange={handleChange}
          error={errors.fields.handle}
        />
        <FormField
          name="displayName"
          label="表示名"
          autoComplete="nickname"
          hint="1〜30文字。ほかの人と同じでも構いません"
          value={values.displayName}
          onChange={handleChange}
          error={errors.fields.displayName}
        />
        {errors.message && (
          <p className="form-error" role="alert">
            {errors.message}
          </p>
        )}
        <button className="btn btn-primary btn-block btn-lg" type="submit" disabled={submitting}>
          {submitting ? '登録中…' : '登録する'}
        </button>
      </form>
    </AuthLayout>
  )
}
