/**
 * The app mark — a compass needle (travel) resting against a coin (chi tiêu/settlement), same
 * seed shape as mobile-app/assets/icon.png and public/favicon.svg so the brand reads as one
 * mark everywhere. Plain SVG (not a raster image) so it stays crisp at any size and can pick up
 * `background`/`ring`/`needle`/`coin` colours per call site instead of shipping a fixed PNG.
 * Used in `Header` (small, 32px) and the three auth pages (`LoginPage`, `RegisterPage`,
 * `ForgotPasswordPage`, 64px) — see web-app/CLAUDE.md §8.
 * @param {object} [props]
 * @param {number} [props.size=40] - width/height in px (viewBox is fixed at 1024×1024, so this scales cleanly).
 * @param {string} [props.background="#6E9B4E"] - the rounded-square backdrop colour.
 * @param {string} [props.ring="#F6FAF1"] - the compass ring + needle-tip + centre-dot colour.
 * @param {string} [props.needleDark="#3D5A28"] - the darker half of the compass needle.
 * @param {string} [props.coin="#F6FAF1"] - the "đ" coin's fill colour.
 * @param {string} [props.coinText="#6E9B4E"] - the "đ" glyph's colour.
 * @param {boolean} [props.rounded=true] - whether the backdrop square has rounded corners (used
 *   square/sharp for favicon-style contexts when false).
 */
export default function Logo({
  size = 40,
  background = "#6E9B4E",
  ring = "#F6FAF1",
  needleDark = "#3D5A28",
  coin = "#F6FAF1",
  coinText = "#6E9B4E",
  rounded = true,
}) {
  return (
    <svg width={size} height={size} viewBox="0 0 1024 1024" role="img" aria-label="Travel Manager">
      <rect width="1024" height="1024" rx={rounded ? 220 : 0} fill={background} />
      <circle cx="512" cy="460" r="220" fill="none" stroke={ring} strokeWidth="32" />
      <path d="M512 300 L562 460 L512 590 Z" fill={ring} />
      <path d="M512 590 L462 460 L512 300 Z" fill={needleDark} />
      <circle cx="512" cy="460" r="30" fill={ring} />
      <circle cx="660" cy="660" r="90" fill={coin} stroke={background} strokeWidth="10" />
      <text x="660" y="690" textAnchor="middle" fontSize="90" fontWeight="600" fill={coinText}>
        đ
      </text>
    </svg>
  );
}
