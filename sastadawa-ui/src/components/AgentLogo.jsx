/** The capsule + sparkle SastaDawa AI agent mark. */
export default function AgentLogo({ size = 22, color = '#fff' }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" role="img" aria-label="SastaDawa AI">
      <g transform="rotate(-40 11 13)">
        <rect x="3" y="9.5" width="16" height="7" rx="3.5" stroke={color} strokeWidth="1.8" />
        <path d="M11 9.5h4.5a3.5 3.5 0 0 1 0 7H11z" fill={color} />
      </g>
      <path d="M19 1.6l1.1 2.5 2.5 1.1-2.5 1.1-1.1 2.5-1.1-2.5-2.5-1.1 2.5-1.1z" fill="#FBBF24" />
    </svg>
  )
}

/** Logo on a rounded tile, as used in the header and the steps panel. */
export function LogoTile({ size = 40, dark = false }) {
  return (
    <div
      className={`flex shrink-0 items-center justify-center rounded-xl ${
        dark ? 'border border-teal-400/70 bg-teal-900/60' : 'bg-brand'
      }`}
      style={{ width: size, height: size }}
    >
      <AgentLogo size={Math.round(size * 0.58)} color={dark ? '#5EEAD4' : '#fff'} />
    </div>
  )
}
