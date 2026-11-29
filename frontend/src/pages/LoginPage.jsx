import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { toFormErrors } from '../api/errors.js'
import { useAuth } from '../auth/useAuth.js'
import AuthLayout from '../components/AuthLayout.jsx'
import FormField from '../components/FormField.jsx'

/** S01 ログイン（F02）. */
export default function LoginPage() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [values, setValues] = useState({ email: '', password: '' })
  const [errors, setErrors] = useState({ fields: {}, message: '' })
  const [submitting, setSubmitting] = useState(false)

  const handleChange = (e) => setValues({ ...values, [e.target.name]: e.target.value })

  const handleSubmit = async (e) => {
    e.preventDefault()
    setErrors({ fields: {}, message: '' })
    setSubmitting(true)
    try {
      await login(values)
      navigate('/', { replace: true })
    } catch (error) {
      // 401 は「メールアドレスまたはパスワードが違います」（どちらが違うかは明かさない）
      setErrors(toFormErrors(error))
      setSubmitting(false)
    }
  }

  return (
    <AuthLayout
      title="ログイン"
      tagline="数字を気にせず、投稿と反応に集中できるタイムライン。"
      footer={
        <>
          アカウントをお持ちでない方は <Link to="/signup">新規登録</Link>
        </>
      }
    >
      <form onSubmit={handleSubmit} noValidate>
        <FormField
          name="email"
          label="メールアドレス"
          type="email"
          autoComplete="username"
          value={values.email}
          onChange={handleChange}
          error={errors.fields.email}
        />
        <FormField
          name="password"
          label="パスワード"
          type="password"
          autoComplete="current-password"
          value={values.password}
          onChange={handleChange}
          error={errors.fields.password}
        />
        {errors.message && (
          <p className="form-error" role="alert">
            {errors.message}
          </p>
        )}
        <button className="btn btn-primary btn-block btn-lg" type="submit" disabled={submitting}>
          {submitting ? 'ログイン中…' : 'ログイン'}
        </button>
      </form>
    </AuthLayout>
  )
}
