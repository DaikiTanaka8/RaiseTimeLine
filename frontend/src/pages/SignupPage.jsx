import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { toFormErrors } from '../api/errors.js'
import { useAuth } from '../auth/useAuth.js'
import AuthLayout from '../components/AuthLayout.jsx'
import FormField from '../components/FormField.jsx'
import { validateSignup } from '../utils/validation.js'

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
    const fields = validateSignup(values)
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
