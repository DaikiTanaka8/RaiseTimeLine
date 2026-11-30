import { countChars } from '../utils/text.js'

/**
 * ラベル・入力欄・補足・項目エラーをまとめた入力項目.
 *
 * @param multiline true なら複数行の入力欄（textarea）にする
 * @param max 指定すると「入力文字数/max」のカウンターを表示する（超えると赤字）
 */
export default function FormField({ name, label, hint, error, prefix, multiline, max, ...inputProps }) {
  const id = `field-${name}`
  const hintId = hint ? `${id}-hint` : undefined
  const errorId = error ? `${id}-error` : undefined
  const Input = multiline ? 'textarea' : 'input'
  const length = max ? countChars(inputProps.value) : 0
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <div className={`input-wrap${error ? ' invalid' : ''}`}>
        {prefix && <span className="input-prefix">{prefix}</span>}
        <Input
          id={id}
          name={name}
          aria-invalid={error ? 'true' : undefined}
          aria-describedby={[errorId, hintId].filter(Boolean).join(' ') || undefined}
          {...inputProps}
        />
      </div>
      {(error || max) && (
        <div className="field-foot">
          {error && (
            <p id={errorId} className="field-error">
              {error}
            </p>
          )}
          {max && (
            <span className={`counter${length > max ? ' over' : ''}`}>
              {length}/{max}
            </span>
          )}
        </div>
      )}
      {hint && (
        <p id={hintId} className="field-hint">
          {hint}
        </p>
      )}
    </div>
  )
}
