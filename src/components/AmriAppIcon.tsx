interface AmriAppIconProps {
  className?: string;
  size?: number;
}

/**
 * Official Amri | أَمْرِي launcher emblem (pure crisp SVG, adaptive-icon squircle).
 */
export function AmriAppIcon({ className = '', size = 48 }: AmriAppIconProps) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 96 96"
      fill="none"
      className={className}
      role="img"
      aria-label="أيقونة تطبيق أَمْرِي"
    >
      <defs>
        <linearGradient id="amri-icon-bg" x1="12" y1="8" x2="84" y2="88" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#132245" />
          <stop offset="52%" stopColor="#0B1328" />
          <stop offset="100%" stopColor="#060A14" />
        </linearGradient>
        <radialGradient id="amri-icon-glow" cx="50%" cy="38%" r="58%">
          <stop offset="0%" stopColor="#38BDF8" stopOpacity="0.45" />
          <stop offset="55%" stopColor="#2563EB" stopOpacity="0.16" />
          <stop offset="100%" stopColor="#0B1328" stopOpacity="0" />
        </radialGradient>
        <linearGradient id="amri-icon-ring" x1="18" y1="18" x2="78" y2="78" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#7DD3FC" />
          <stop offset="50%" stopColor="#38BDF8" />
          <stop offset="100%" stopColor="#34D399" />
        </linearGradient>
      </defs>

      {/* Adaptive squircle launcher base */}
      <rect x="4" y="4" width="88" height="88" rx="26" fill="url(#amri-icon-bg)" />
      <rect x="4" y="4" width="88" height="88" rx="26" stroke="url(#amri-icon-ring)" strokeOpacity="0.45" strokeWidth="2" />
      <circle cx="48" cy="48" r="34" fill="url(#amri-icon-glow)" />

      {/* Outer harmonic voice ring */}
      <circle cx="48" cy="48" r="28" stroke="#38BDF8" strokeOpacity="0.32" strokeWidth="2" />
      <circle cx="48" cy="48" r="21" stroke="url(#amri-icon-ring)" strokeWidth="2.8" strokeDasharray="88 22" strokeLinecap="round" />

      {/* Central voice wave bars forming a friendly face/pulse */}
      <rect x="36" y="41" width="5" height="14" rx="2.5" fill="#7DD3FC" />
      <rect x="45.5" y="33" width="5" height="30" rx="2.5" fill="#FFFFFF" />
      <rect x="55" y="41" width="5" height="14" rx="2.5" fill="#34D399" />

      {/* Subtle top spark dot */}
      <circle cx="67" cy="28" r="3.5" fill="#34D399" />
    </svg>
  );
}
