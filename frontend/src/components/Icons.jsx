/** 画面で使うアイコン（prototype と同じ形の SVG）. */

function Svg({ children }) {
  return (
    <svg className="icon" viewBox="0 0 24 24" aria-hidden="true">
      {children}
    </svg>
  )
}

const line = { fill: 'none', stroke: 'currentColor', strokeWidth: 1.8 }

export function HomeIcon() {
  return (
    <Svg>
      <path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z" {...line} strokeLinejoin="round" />
    </Svg>
  )
}

export function SearchIcon() {
  return (
    <Svg>
      <circle cx="11" cy="11" r="6.5" {...line} />
      <path d="m16 16 4.5 4.5" {...line} strokeLinecap="round" />
    </Svg>
  )
}

export function LogoutIcon() {
  return (
    <Svg>
      <path
        d="M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3M10 16l-4-4 4-4M6 12h10"
        {...line}
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </Svg>
  )
}

export function CommentIcon() {
  return (
    <Svg>
      <path
        d="M4 5.5A2.5 2.5 0 0 1 6.5 3h11A2.5 2.5 0 0 1 20 5.5v8a2.5 2.5 0 0 1-2.5 2.5H10l-4.5 4v-4A2.5 2.5 0 0 1 4 13.5z"
        {...line}
        strokeWidth={1.7}
        strokeLinejoin="round"
      />
    </Svg>
  )
}

export function HeartIcon() {
  return (
    <Svg>
      <path
        d="M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.2a4.3 4.3 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z"
        {...line}
        strokeWidth={1.7}
        strokeLinejoin="round"
      />
    </Svg>
  )
}

export function ArrowUpIcon() {
  return (
    <Svg>
      <path d="M12 19V5m-6 6 6-6 6 6" {...line} strokeWidth={2.2} strokeLinecap="round" strokeLinejoin="round" />
    </Svg>
  )
}

/** いいね済み（塗りつぶし）. */
export function HeartFillIcon() {
  return (
    <Svg>
      <path
        d="M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.2a4.3 4.3 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z"
        fill="currentColor"
        stroke="currentColor"
        strokeWidth={1.7}
        strokeLinejoin="round"
      />
    </Svg>
  )
}

/** [⋯] メニュー. */
export function MoreIcon() {
  return (
    <Svg>
      <circle cx="5" cy="12" r="1.8" fill="currentColor" />
      <circle cx="12" cy="12" r="1.8" fill="currentColor" />
      <circle cx="19" cy="12" r="1.8" fill="currentColor" />
    </Svg>
  )
}

/** 戻る（←）. */
export function BackIcon() {
  return (
    <Svg>
      <path d="M19 12H5m6-6-6 6 6 6" {...line} strokeWidth={2} strokeLinecap="round" strokeLinejoin="round" />
    </Svg>
  )
}

/** プロフィール（人）. */
export function UserIcon() {
  return (
    <Svg>
      <circle cx="12" cy="8" r="4" {...line} />
      <path d="M4 20c1.5-4 4.5-6 8-6s6.5 2 8 6" {...line} strokeLinecap="round" />
    </Svg>
  )
}

/** 登録日（カレンダー）. */
export function CalendarIcon() {
  return (
    <Svg>
      <rect x="3.5" y="5" width="17" height="15" rx="2" {...line} strokeWidth={1.7} />
      <path d="M3.5 9.5h17M8 3v4m8-4v4" {...line} strokeWidth={1.7} strokeLinecap="round" />
    </Svg>
  )
}

export function ImageIcon() {
  return (
    <Svg>
      <rect x="3" y="4.5" width="18" height="15" rx="2.5" {...line} strokeWidth={1.7} />
      <circle cx="9" cy="10" r="1.8" fill="currentColor" />
      <path d="m4 18 5.5-5 4 3.5 2.5-2 4 3.5" {...line} strokeWidth={1.7} strokeLinejoin="round" />
    </Svg>
  )
}

export function CloseIcon() {
  return (
    <Svg>
      <path d="M6 6l12 12M18 6 6 18" {...line} strokeWidth={2} strokeLinecap="round" />
    </Svg>
  )
}
