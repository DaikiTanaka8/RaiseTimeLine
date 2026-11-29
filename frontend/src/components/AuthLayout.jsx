/** S01・S02 の共通レイアウト（中央のカード）. */
export default function AuthLayout({ title, tagline, children, footer }) {
  return (
    <main className="auth-wrap">
      <section className="auth-card">
        <div className="brand">RaiseTimeLine</div>
        {tagline && <p className="tagline">{tagline}</p>}
        <h1>{title}</h1>
        {children}
        {footer && <p className="auth-switch">{footer}</p>}
      </section>
    </main>
  )
}
