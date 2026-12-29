import { useEffect, useRef, useState } from 'react';
import { Mic, Square, Volume2 } from 'lucide-react';
import { AvatarMood, AvatarSize, AvatarStyle, OrbState } from '../types/amri';
import { CrystalAvatarOrb } from './CrystalAvatarOrb';

interface VoiceOrbProps {
  state: OrbState;
  mood?: AvatarMood;
  styleVariant?: AvatarStyle;
  sizeVariant?: AvatarSize;
  customImage?: string | null;
  speechTick?: number;
  userVoiceTick?: number;
  securityAlert?: boolean;
  onPress: () => void;
  disabled?: boolean;
}

const STATE_PALETTE: Record<
  OrbState,
  {
    coreGradient: string;
    outerGlow: string;
    rippleBorder: string;
    accentHex: string;
    accentLight: string;
    waveRgb: [number, number, number];
    waveRgbAlt: [number, number, number];
    label: string;
    ariaLabel: string;
    animClass: string;
  }
> = {
  idle: {
    coreGradient: 'radial-gradient(circle at 32% 28%, #93C5FD 0%, #38BDF8 46%, #0C4A6E 100%)',
    outerGlow: 'radial-gradient(circle, rgba(56,189,248,0.26) 0%, rgba(14,165,233,0.10) 48%, transparent 72%)',
    rippleBorder: 'rgba(125,211,252,0.32)',
    accentHex: '#38BDF8',
    accentLight: '#BAE6FD',
    waveRgb: [56, 189, 248],
    waveRgbAlt: [125, 211, 252],
    label: 'جاهز للاستماع',
    ariaLabel: 'اضغط للتحدث مع أَمْرِي',
    animClass: 'animate-orb-idle',
  },
  listening: {
    coreGradient: 'radial-gradient(circle at 32% 28%, #6EE7B7 0%, #10B981 46%, #064E3B 100%)',
    outerGlow: 'radial-gradient(circle, rgba(16,185,129,0.32) 0%, rgba(5,150,105,0.12) 50%, transparent 74%)',
    rippleBorder: 'rgba(52,211,153,0.40)',
    accentHex: '#10B981',
    accentLight: '#6EE7B7',
    waveRgb: [52, 211, 153],
    waveRgbAlt: [16, 185, 129],
    label: 'عم أسمعك الآن...',
    ariaLabel: 'اضغط لإيقاف الاستماع',
    animClass: 'animate-orb-listening',
  },
  thinking: {
    coreGradient: 'radial-gradient(circle at 32% 28%, #FCD34D 0%, #F59E0B 48%, #78350F 100%)',
    outerGlow: 'radial-gradient(circle, rgba(245,158,11,0.26) 0%, rgba(180,83,9,0.10) 50%, transparent 74%)',
    rippleBorder: 'rgba(251,191,36,0.30)',
    accentHex: '#F59E0B',
    accentLight: '#FDE68A',
    waveRgb: [251, 191, 36],
    waveRgbAlt: [245, 158, 11],
    label: 'لحظة، عم بنفّذ...',
    ariaLabel: 'أَمْرِي يفكر الآن',
    animClass: 'animate-orb-thinking',
  },
  speaking: {
    coreGradient: 'radial-gradient(circle at 32% 28%, #7DD3FC 0%, #8B5CF6 48%, #2E1065 100%)',
    outerGlow: 'radial-gradient(circle, rgba(139,92,246,0.30) 0%, rgba(56,189,248,0.14) 52%, transparent 76%)',
    rippleBorder: 'rgba(125,211,252,0.36)',
    accentHex: '#8B5CF6',
    accentLight: '#7DD3FC',
    waveRgb: [139, 92, 246],
    waveRgbAlt: [56, 189, 248],
    label: 'أَمْرِي بيرد الآن',
    ariaLabel: 'اضغط لإيقاف الصوت',
    animClass: 'animate-orb-speaking',
  },
};

export interface MoodVisual {
  primary: string;
  light: string;
  coreGradient: string;
  outerGlow: string;
  rgb: [number, number, number];
  rgbAlt: [number, number, number];
  label: string;
}

export const MOOD_VISUALS: Record<Exclude<AvatarMood, 'NORMAL'>, MoodVisual> = {
  HAPPY: {
    primary: '#EAB308',
    light: '#BEF264',
    coreGradient: 'radial-gradient(circle at 32% 28%, #FEF08A 0%, #A3E635 50%, #3F6212 100%)',
    outerGlow: 'radial-gradient(circle, rgba(250,204,21,0.30) 0%, rgba(134,239,172,0.16) 52%, transparent 74%)',
    rgb: [234, 179, 8],
    rgbAlt: [134, 239, 172],
    label: 'سعيد',
  },
  SHY: {
    primary: '#F472B6',
    light: '#FBCFE8',
    coreGradient: 'radial-gradient(circle at 32% 28%, #FCE7F3 0%, #F472B6 50%, #831843 100%)',
    outerGlow: 'radial-gradient(circle, rgba(244,114,182,0.28) 0%, rgba(251,207,232,0.16) 50%, transparent 74%)',
    rgb: [244, 114, 182],
    rgbAlt: [251, 207, 232],
    label: 'خجول',
  },
  ANGRY: {
    primary: '#EF4444',
    light: '#FB923C',
    coreGradient: 'radial-gradient(circle at 32% 28%, #FDBA74 0%, #EF4444 48%, #450A0A 100%)',
    outerGlow: 'radial-gradient(circle, rgba(239,68,68,0.34) 0%, rgba(249,115,22,0.18) 52%, transparent 74%)',
    rgb: [239, 68, 68],
    rgbAlt: [249, 115, 22],
    label: 'غاضب',
  },
  SAD: {
    primary: '#64748B',
    light: '#94A3B8',
    coreGradient: 'radial-gradient(circle at 32% 28%, #94A3B8 0%, #475569 52%, #1E293B 100%)',
    outerGlow: 'radial-gradient(circle, rgba(100,116,139,0.20) 0%, rgba(51,65,85,0.09) 50%, transparent 74%)',
    rgb: [100, 116, 139],
    rgbAlt: [148, 163, 184],
    label: 'حزين',
  },
  PLAYFUL: {
    primary: '#A855F7',
    light: '#D8B4FE',
    coreGradient: 'radial-gradient(circle at 32% 28%, #E9D5FF 0%, #A855F7 50%, #3B0764 100%)',
    outerGlow: 'radial-gradient(circle, rgba(168,85,247,0.30) 0%, rgba(216,180,254,0.16) 52%, transparent 74%)',
    rgb: [168, 85, 247],
    rgbAlt: [216, 180, 254],
    label: 'مرح',
  },
  CARING: {
    primary: '#14B8A6',
    light: '#5EEAD4',
    coreGradient: 'radial-gradient(circle at 32% 28%, #CCFBF1 0%, #14B8A6 50%, #134E4A 100%)',
    outerGlow: 'radial-gradient(circle, rgba(20,184,166,0.28) 0%, rgba(94,234,212,0.15) 52%, transparent 74%)',
    rgb: [20, 184, 166],
    rgbAlt: [94, 234, 212],
    label: 'مهتم',
  },
};

type RgbTuple = [number, number, number];

function hexToRgb(hex: string): RgbTuple {
  const clean = hex.replace('#', '');
  const full = clean.length === 3 ? clean.split('').map((c) => c + c).join('') : clean;
  const num = Number.parseInt(full, 16);
  return [(num >> 16) & 255, (num >> 8) & 255, num & 255];
}

function rgbToCss(rgb: RgbTuple, alpha = 1): string {
  const r = Math.round(rgb[0]);
  const g = Math.round(rgb[1]);
  const b = Math.round(rgb[2]);
  return alpha >= 1 ? `rgb(${r}, ${g}, ${b})` : `rgba(${r}, ${g}, ${b}, ${alpha})`;
}

function rgbToHex(rgb: RgbTuple): string {
  const toHex = (v: number) => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0');
  return `#${toHex(rgb[0])}${toHex(rgb[1])}${toHex(rgb[2])}`;
}

function easeInOutCubic(t: number): number {
  return t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
}

function lerpRgb(a: RgbTuple, b: RgbTuple, t: number): RgbTuple {
  return [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t];
}

function mixRgb(a: RgbTuple, b: RgbTuple, ratio: number): RgbTuple {
  return lerpRgb(a, b, ratio);
}

/** Smoothly interpolates mood/state colors over ~2.0 seconds with ease-in-out so nothing ever jumps abruptly */
function useSmoothPalette(mood: AvatarMood, state: OrbState, durationMs = 2000) {
  const moodVis = mood !== 'NORMAL' ? MOOD_VISUALS[mood] : null;
  const basePal = STATE_PALETTE[state];
  const targetPrimary = moodVis ? hexToRgb(moodVis.primary) : hexToRgb(basePal.accentHex);
  const targetLight = moodVis ? hexToRgb(moodVis.light) : hexToRgb(basePal.accentLight);
  const targetRgb: RgbTuple = moodVis ? moodVis.rgb : basePal.waveRgb;
  const targetRgbAlt: RgbTuple = moodVis ? moodVis.rgbAlt : basePal.waveRgbAlt;

  const [palette, setPalette] = useState<{
    primary: RgbTuple;
    light: RgbTuple;
    rgb: RgbTuple;
    rgbAlt: RgbTuple;
  }>({
    primary: targetPrimary,
    light: targetLight,
    rgb: targetRgb,
    rgbAlt: targetRgbAlt,
  });

  const currentRef = useRef(palette);
  currentRef.current = palette;

  const key = `${mood}-${state}`;

  useEffect(() => {
    const startColors = currentRef.current;
    const endColors = {
      primary: targetPrimary,
      light: targetLight,
      rgb: targetRgb,
      rgbAlt: targetRgbAlt,
    };

    const prefersReduced =
      typeof window !== 'undefined' &&
      window.matchMedia &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    if (prefersReduced) {
      setPalette(endColors);
      return;
    }

    let rafId = 0;
    const startTime = performance.now();

    const step = (now: number) => {
      const rawT = Math.min(1, (now - startTime) / durationMs);
      const t = easeInOutCubic(rawT);
      setPalette({
        primary: lerpRgb(startColors.primary, endColors.primary, t),
        light: lerpRgb(startColors.light, endColors.light, t),
        rgb: lerpRgb(startColors.rgb, endColors.rgb, t),
        rgbAlt: lerpRgb(startColors.rgbAlt, endColors.rgbAlt, t),
      });
      if (rawT < 1) {
        rafId = window.requestAnimationFrame(step);
      }
    };

    rafId = window.requestAnimationFrame(step);
    return () => {
      if (rafId) window.cancelAnimationFrame(rafId);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, durationMs]);

  const primaryHex = rgbToHex(palette.primary);
  const lightHex = rgbToHex(palette.light);
  const deepRgb = mixRgb(palette.primary, [10, 16, 30], 0.72);
  const coreGradient = `radial-gradient(circle at 32% 28%, ${lightHex} 0%, ${primaryHex} 48%, ${rgbToCss(deepRgb)} 100%)`;
  const outerGlow = `radial-gradient(circle, ${rgbToCss(palette.rgb, 0.30)} 0%, ${rgbToCss(palette.rgbAlt, 0.14)} 52%, transparent 74%)`;

  return {
    primaryHex,
    lightHex,
    rgb: palette.rgb,
    rgbAlt: palette.rgbAlt,
    coreGradient,
    outerGlow,
    paletteRef: currentRef,
  };
}

export function getStateLabel(state: OrbState): string {
  return STATE_PALETTE[state].label;
}

const SIZE_SCALE: Record<AvatarSize, string> = {
  small: 'scale-[0.82]',
  medium: 'scale-100',
  large: 'scale-[1.12]',
};

/** Compact living preview icon used inside Settings (reflects idle / walk / run motion mode) */
export function AvatarStylePreview({
  styleVariant,
  active,
  customImage,
  motionMode = 'walk',
}: {
  styleVariant: AvatarStyle;
  active: boolean;
  customImage?: string | null;
  motionMode?: 'idle' | 'walk' | 'run';
}) {
  const [imgFailed, setImgFailed] = useState(false);
  useEffect(() => {
    setImgFailed(false);
  }, [customImage]);
  const stroke = active ? '#7DD3FC' : '#94A3B8';
  const fill = active ? '#38BDF8' : '#64748B';
  const accent = active ? '#34D399' : '#64748B';

  if (styleVariant === 'custom') {
    if (customImage && !imgFailed) {
      return (
        <CrystalAvatarOrb
          src={customImage}
          alt="صورة المجسم المخصصة"
          accentHex="#38BDF8"
          accentLight="#7DD3FC"
          interactive={false}
          size="xs"
          onError={() => setImgFailed(true)}
          className="w-11 h-11 shrink-0"
        />
      );
    }
    return (
      <svg viewBox="0 0 48 48" className="w-11 h-11 animate-mini-breathe" aria-hidden="true">
        <circle cx="24" cy="24" r="17" fill="#0B1224" stroke={stroke} strokeWidth="1.6" strokeDasharray="4 3" />
        <circle cx="19" cy="19" r="3" fill={fill} />
        <path d="M12 31 L20 22 L27 29 L31 25 L36 31" fill="none" stroke={stroke} strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
      </svg>
    );
  }

  if (styleVariant === 'robot') {
    const bodyAnim =
      motionMode === 'run'
        ? 'animate-robot-run'
        : motionMode === 'walk'
          ? 'animate-robot-walk'
          : 'animate-mini-breathe';
    const legL =
      motionMode === 'run'
        ? 'animate-leg-l-run'
        : motionMode === 'walk'
          ? 'animate-leg-l-walk'
          : '';
    const legR =
      motionMode === 'run'
        ? 'animate-leg-r-run'
        : motionMode === 'walk'
          ? 'animate-leg-r-walk'
          : '';
    const armL =
      motionMode === 'run'
        ? 'animate-arm-l-run'
        : motionMode === 'walk'
          ? 'animate-arm-l-walk'
          : '';
    const armR =
      motionMode === 'run'
        ? 'animate-arm-r-run'
        : motionMode === 'walk'
          ? 'animate-arm-r-walk'
          : 'animate-arm-wave';

    return (
      <svg viewBox="0 0 180 212" className={`w-12 h-14 overflow-visible ${bodyAnim}`} aria-hidden="true">
        <ellipse cx="90" cy="196" rx="38" ry="7" fill="#020617" fillOpacity="0.6" />
        {/* Legs */}
        <g className={legL}>
          <circle cx="75" cy="146" r="5" fill={fill} />
          <line x1="75" y1="146" x2="72" y2="167" stroke={stroke} strokeWidth="10" strokeLinecap="round" />
          <circle cx="72" cy="167" r="4.5" fill={fill} />
          <line x1="72" y1="167" x2="70" y2="184" stroke="#CBD5E1" strokeWidth="9" strokeLinecap="round" />
          <rect x="57" y="182" width="24" height="11" rx="5.5" fill="#0B1224" stroke={fill} strokeWidth="2.5" />
        </g>
        <g className={legR}>
          <circle cx="105" cy="146" r="5" fill={fill} />
          <line x1="105" y1="146" x2="108" y2="167" stroke={stroke} strokeWidth="10" strokeLinecap="round" />
          <circle cx="108" cy="167" r="4.5" fill={fill} />
          <line x1="108" y1="167" x2="110" y2="184" stroke="#CBD5E1" strokeWidth="9" strokeLinecap="round" />
          <rect x="99" y="182" width="24" height="11" rx="5.5" fill="#0B1224" stroke={fill} strokeWidth="2.5" />
        </g>
        {/* Arms */}
        <g className={armL}>
          <circle cx="53" cy="105" r="7" fill="#0B1224" stroke={fill} strokeWidth="2.5" />
          <line x1="48" y1="107" x2="36" y2="127" stroke={stroke} strokeWidth="9" strokeLinecap="round" />
          <circle cx="36" cy="127" r="4.5" fill={fill} />
          <line x1="36" y1="127" x2="32" y2="145" stroke="#CBD5E1" strokeWidth="8" strokeLinecap="round" />
          <circle cx="31" cy="149" r="7.5" fill="#0B1224" stroke={stroke} strokeWidth="2.5" />
        </g>
        <g className={armR}>
          <circle cx="127" cy="105" r="7" fill="#0B1224" stroke={fill} strokeWidth="2.5" />
          <line x1="132" y1="107" x2="144" y2="127" stroke={stroke} strokeWidth="9" strokeLinecap="round" />
          <circle cx="144" cy="127" r="4.5" fill={fill} />
          <line x1="144" y1="127" x2="148" y2="145" stroke="#CBD5E1" strokeWidth="8" strokeLinecap="round" />
          <circle cx="149" cy="149" r="7.5" fill="#0B1224" stroke={stroke} strokeWidth="2.5" />
        </g>
        {/* Torso */}
        <rect x="58" y="96" width="64" height="52" rx="18" fill="#0B1224" stroke={fill} strokeWidth="3.8" />
        <rect x="70" y="106" width="40" height="30" rx="10" fill="#060A15" />
        <circle cx="90" cy="121" r="6" fill={accent} />
        {/* Neck & Antenna */}
        <rect x="81" y="84" width="18" height="14" rx="5" fill={fill} />
        <line x1="90" y1="16" x2="90" y2="30" stroke={fill} strokeWidth="4" strokeLinecap="round" />
        <circle cx="90" cy="12" r="6.5" fill={accent} />
        {/* Head */}
        <rect x="36" y="26" width="108" height="62" rx="26" fill="#0B1224" stroke={fill} strokeWidth="4.2" />
        <rect x="48" y="36" width="84" height="42" rx="16" fill="#060A15" />
        <circle cx="72" cy="53" r="10" fill={stroke} />
        <circle cx="108" cy="53" r="10" fill={stroke} />
        <circle cx={motionMode === 'run' ? '75' : '72'} cy="53" r="4.6" fill="#060A15" />
        <circle cx={motionMode === 'run' ? '111' : '108'} cy="53" r="4.6" fill="#060A15" />
        <path d="M77 65 Q90 73 103 65" fill="none" stroke={stroke} strokeWidth="3.5" strokeLinecap="round" />
      </svg>
    );
  }

  if (styleVariant === 'wave') {
    return (
      <div className="relative flex items-center justify-center w-14 h-14">
        <span
          className={`absolute w-12 h-12 rounded-full border ${
            active ? 'border-sky-400/45' : 'border-slate-500/35'
          } ${motionMode === 'idle' ? '' : 'animate-halo-ripple'}`}
          aria-hidden="true"
        />
        <div
          className={`relative flex items-center justify-center gap-1 h-9 px-2.5 rounded-full bg-[#0B1224] border ${
            active ? 'border-sky-400/70' : 'border-slate-500/50'
          }`}
        >
          {[0, 0.16, 0.32, 0.18].map((delay, idx) => (
            <span
              key={idx}
              className={`w-1 rounded-full ${active ? 'bg-sky-300' : 'bg-slate-400'} ${
                motionMode === 'idle' ? 'h-3.5' : 'h-6 animate-wave-bar'
              }`}
              style={{
                animationDelay: `${delay}s`,
                animationDuration: motionMode === 'run' ? '0.42s' : '0.82s',
              }}
            />
          ))}
        </div>
      </div>
    );
  }

  if (styleVariant === 'core') {
    return (
      <svg viewBox="0 0 48 48" className="w-14 h-14 overflow-visible" aria-hidden="true">
        <circle
          cx="24"
          cy="24"
          r="19"
          fill="none"
          stroke={stroke}
          strokeWidth="1.6"
          strokeDasharray="4 4"
          strokeOpacity="0.75"
          className="origin-center animate-core-spin-slow"
          style={{ animationDuration: motionMode === 'run' ? '3.2s' : motionMode === 'walk' ? '7s' : '12s' }}
        />
        <path
          d="M24 8 L28.5 19.5 L40 24 L28.5 28.5 L24 40 L19.5 28.5 L8 24 L19.5 19.5 Z"
          fill="#0B1224"
          stroke={fill}
          strokeWidth="2.1"
          strokeLinejoin="round"
        />
        <circle cx="24" cy="24" r="3.4" fill={accent} />
      </svg>
    );
  }

  return (
    <div className="relative flex items-center justify-center w-14 h-14">
      <svg viewBox="0 0 48 48" className={`w-11 h-11 ${motionMode === 'run' ? 'animate-robot-run' : 'animate-mini-breathe'}`} aria-hidden="true">
        <defs>
          <radialGradient id={`amri-orb-mini-${active ? 'on' : 'off'}`} cx="35%" cy="30%" r="70%">
            <stop offset="0%" stopColor={stroke} />
            <stop offset="55%" stopColor={fill} />
            <stop offset="100%" stopColor="#0F172A" />
          </radialGradient>
        </defs>
        <circle cx="24" cy="24" r="16" fill={`url(#amri-orb-mini-${active ? 'on' : 'off'})`} />
        <circle cx="24" cy="24" r="16" fill="none" stroke={stroke} strokeWidth="1" strokeOpacity="0.55" />
      </svg>
      <span
        className="absolute inset-0 rounded-full border border-dashed border-sky-300/35 animate-core-spin-slow"
        style={{ animationDuration: motionMode === 'run' ? '2.6s' : motionMode === 'walk' ? '6s' : '11s' }}
        aria-hidden="true"
      >
        <span className="absolute -top-0.5 left-1/2 -translate-x-1/2 w-2 h-2 rounded-full bg-emerald-300" />
      </span>
    </div>
  );
}

/** Interactive full-body living avatar stage inside Settings (idle / walk / run physics tied to moveDurationMs) */
export function AvatarLiveStage({
  styleVariant,
  sizeVariant,
  side,
  moveDurationMs,
  customImage,
  motionMode,
}: {
  styleVariant: AvatarStyle;
  sizeVariant: AvatarSize;
  side: 'right' | 'left';
  moveDurationMs: number;
  customImage?: string | null;
  motionMode: 'idle' | 'walk' | 'run';
}) {
  const [imgFailed, setImgFailed] = useState(false);
  useEffect(() => {
    setImgFailed(false);
  }, [customImage]);

  const effectiveStyle: AvatarStyle =
    styleVariant === 'custom' && (!customImage || imgFailed) ? 'orb' : styleVariant;

  const sizeClass =
    sizeVariant === 'small'
      ? 'scale-[0.76]'
      : sizeVariant === 'large'
        ? 'scale-[1.08]'
        : 'scale-[0.92]';

  // Map moveDurationMs (150–1200ms) into patrol duration cleanly
  const patrolSec =
    motionMode === 'run'
      ? Math.max(0.75, Math.min(2.2, (moveDurationMs / 1000) * 1.9))
      : Math.max(1.5, Math.min(4.2, (moveDurationMs / 1000) * 3.6));

  const patrolClass =
    motionMode === 'run'
      ? 'animate-stage-run'
      : motionMode === 'walk'
        ? 'animate-stage-walk'
        : '';

  const sideOffset =
    motionMode === 'idle'
      ? side === 'right'
        ? 'translate-x-10'
        : '-translate-x-10'
      : '';

  return (
    <div className="relative w-full h-[142px] rounded-2xl bg-[#070B16] border border-white/[0.08] overflow-hidden flex items-center justify-center">
      {/* Subtle floor horizon line */}
      <div
        className="pointer-events-none absolute inset-x-6 bottom-5 h-px bg-gradient-to-l from-transparent via-sky-400/25 to-transparent"
        aria-hidden="true"
      />
      {/* Resting side subtle marker */}
      <span
        className={`pointer-events-none absolute top-2.5 text-[10px] text-slate-500 ${
          side === 'right' ? 'right-3' : 'left-3'
        }`}
      >
        {side === 'right' ? 'اليمين' : 'اليسار'}
      </span>

      <div
        className={`relative transition-transform duration-300 ${sizeClass} ${sideOffset}`}
        style={{ ['--amri-patrol-dur' as string]: `${patrolSec.toFixed(2)}s` }}
      >
        <div className={`relative flex items-center justify-center ${patrolClass}`}>
          {/* Motion echo trail while walking/running */}
          {motionMode !== 'idle' && (
            <span
              className="pointer-events-none absolute -z-10 w-16 h-8 rounded-full bg-sky-500/20 blur-md"
              aria-hidden="true"
            />
          )}

          {effectiveStyle === 'robot' && (
            <svg
              viewBox="0 0 180 212"
              className={`w-[88px] h-[104px] overflow-visible ${
                motionMode === 'run'
                  ? 'animate-robot-run'
                  : motionMode === 'walk'
                    ? 'animate-robot-walk'
                    : 'animate-mini-breathe'
              }`}
              style={{ filter: 'drop-shadow(0 8px 14px rgba(56,189,248,0.28))' }}
              aria-hidden="true"
            >
              <ellipse cx="90" cy="196" rx="40" ry="7" fill="#020617" fillOpacity="0.7" />
              {/* Left Leg */}
              <g
                className={
                  motionMode === 'run'
                    ? 'animate-leg-l-run'
                    : motionMode === 'walk'
                      ? 'animate-leg-l-walk'
                      : ''
                }
              >
                <circle cx="75" cy="146" r="5" fill="#38BDF8" />
                <line x1="75" y1="146" x2="72" y2="167" stroke="#7DD3FC" strokeWidth="10" strokeLinecap="round" />
                <circle cx="72" cy="167" r="4.5" fill="#38BDF8" />
                <line x1="72" y1="167" x2="70" y2="184" stroke="#CBD5E1" strokeWidth="9" strokeLinecap="round" />
                <rect x="57" y="182" width="24" height="11" rx="5.5" fill="#0B1224" stroke="#38BDF8" strokeWidth="2.5" />
              </g>
              {/* Right Leg */}
              <g
                className={
                  motionMode === 'run'
                    ? 'animate-leg-r-run'
                    : motionMode === 'walk'
                      ? 'animate-leg-r-walk'
                      : ''
                }
              >
                <circle cx="105" cy="146" r="5" fill="#38BDF8" />
                <line x1="105" y1="146" x2="108" y2="167" stroke="#7DD3FC" strokeWidth="10" strokeLinecap="round" />
                <circle cx="108" cy="167" r="4.5" fill="#38BDF8" />
                <line x1="108" y1="167" x2="110" y2="184" stroke="#CBD5E1" strokeWidth="9" strokeLinecap="round" />
                <rect x="99" y="182" width="24" height="11" rx="5.5" fill="#0B1224" stroke="#38BDF8" strokeWidth="2.5" />
              </g>
              {/* Left Arm */}
              <g
                className={
                  motionMode === 'run'
                    ? 'animate-arm-l-run'
                    : motionMode === 'walk'
                      ? 'animate-arm-l-walk'
                      : ''
                }
              >
                <circle cx="53" cy="105" r="7" fill="#0B1224" stroke="#38BDF8" strokeWidth="2.5" />
                <line x1="48" y1="107" x2="36" y2="127" stroke="#7DD3FC" strokeWidth="9" strokeLinecap="round" />
                <circle cx="36" cy="127" r="4.5" fill="#38BDF8" />
                <line x1="36" y1="127" x2="32" y2="145" stroke="#CBD5E1" strokeWidth="8" strokeLinecap="round" />
                <circle cx="31" cy="149" r="7.5" fill="#0B1224" stroke="#7DD3FC" strokeWidth="2.5" />
              </g>
              {/* Right Arm */}
              <g
                className={
                  motionMode === 'run'
                    ? 'animate-arm-r-run'
                    : motionMode === 'walk'
                      ? 'animate-arm-r-walk'
                      : 'animate-arm-wave'
                }
              >
                <circle cx="127" cy="105" r="7" fill="#0B1224" stroke="#38BDF8" strokeWidth="2.5" />
                <line x1="132" y1="107" x2="144" y2="127" stroke="#7DD3FC" strokeWidth="9" strokeLinecap="round" />
                <circle cx="144" cy="127" r="4.5" fill="#38BDF8" />
                <line x1="144" y1="127" x2="148" y2="145" stroke="#CBD5E1" strokeWidth="8" strokeLinecap="round" />
                <circle cx="149" cy="149" r="7.5" fill="#0B1224" stroke="#7DD3FC" strokeWidth="2.5" />
              </g>
              {/* Torso */}
              <rect x="58" y="96" width="64" height="52" rx="18" fill="#0B1224" stroke="#38BDF8" strokeWidth="3.5" />
              <rect x="70" y="106" width="40" height="30" rx="10" fill="#060A15" stroke="rgba(255,255,255,0.12)" strokeWidth="1.5" />
              <circle cx="90" cy="121" r="8" fill="#7DD3FC" fillOpacity="0.26" />
              <circle cx="90" cy="121" r="4.5" fill="#34D399" />
              {/* Neck */}
              <rect x="81" y="84" width="18" height="14" rx="5" fill="#38BDF8" />
              {/* Antenna */}
              <line x1="90" y1="16" x2="90" y2="30" stroke="#38BDF8" strokeWidth="3.5" strokeLinecap="round" />
              <circle cx="90" cy="12" r="6" fill="#34D399" />
              {/* Head */}
              <rect x="36" y="26" width="108" height="62" rx="26" fill="#0B1224" stroke="#38BDF8" strokeWidth="3.8" />
              <rect x="48" y="36" width="84" height="42" rx="16" fill="#060A15" stroke="rgba(255,255,255,0.12)" strokeWidth="1.5" />
              <circle cx="72" cy="53" r="9.5" fill="#7DD3FC" />
              <circle cx="108" cy="53" r="9.5" fill="#7DD3FC" />
              <circle cx={motionMode === 'run' ? '75' : '72'} cy="53" r="4.4" fill="#060A15" />
              <circle cx={motionMode === 'run' ? '111' : '108'} cy="53" r="4.4" fill="#060A15" />
              <circle cx="70" cy="50.5" r="1.8" fill="#FFFFFF" />
              <circle cx="106" cy="50.5" r="1.8" fill="#FFFFFF" />
              <path d="M77 65 Q90 73 103 65" fill="none" stroke="#7DD3FC" strokeWidth="3" strokeLinecap="round" />
            </svg>
          )}

          {effectiveStyle === 'orb' && (
            <div className="relative flex items-center justify-center w-20 h-20">
              <span
                className="w-16 h-16 rounded-full animate-mini-breathe"
                style={{
                  background: 'radial-gradient(circle at 32% 28%, #7DD3FC 0%, #2563EB 50%, #0F172A 100%)',
                  boxShadow: '0 0 28px rgba(56,189,248,0.55), inset 0 0 14px rgba(255,255,255,0.28)',
                }}
              />
              <span
                className="absolute inset-0 rounded-full border border-dashed border-sky-300/60 animate-core-spin-slow"
                aria-hidden="true"
              >
                <span className="absolute -top-1 left-1/2 -translate-x-1/2 w-2.5 h-2.5 rounded-full bg-emerald-300 shadow" />
              </span>
            </div>
          )}

          {effectiveStyle === 'wave' && (
            <div className="relative flex items-center justify-center w-24 h-20">
              <span className="absolute w-20 h-20 rounded-full border border-sky-400/35 animate-halo-ripple" aria-hidden="true" />
              <div className="relative flex items-center justify-center gap-1.5 h-12 px-4 rounded-full bg-[#0B1224] border border-sky-400/60 shadow-[0_0_24px_rgba(56,189,248,0.35)]">
                {[0, 0.16, 0.32, 0.48, 0.24].map((delay, idx) => (
                  <span
                    key={idx}
                    className={`w-1.5 rounded-full bg-gradient-to-t from-sky-500 to-emerald-300 ${
                      motionMode === 'idle' ? 'h-5' : 'h-8 animate-wave-bar'
                    }`}
                    style={{
                      animationDelay: `${delay}s`,
                      animationDuration: motionMode === 'run' ? '0.42s' : '0.82s',
                    }}
                  />
                ))}
              </div>
            </div>
          )}

          {effectiveStyle === 'core' && (
            <div className="relative flex items-center justify-center w-20 h-20">
              <svg viewBox="0 0 80 80" className="w-20 h-20 overflow-visible" aria-hidden="true">
                <circle
                  cx="40"
                  cy="40"
                  r="33"
                  fill="none"
                  stroke="#38BDF8"
                  strokeWidth="1.6"
                  strokeDasharray="7 6"
                  className="origin-center animate-core-spin-slow"
                />
                <path
                  d="M40 12 L49 31 L68 40 L49 49 L40 68 L31 49 L12 40 L31 31 Z"
                  fill="#0B1224"
                  stroke="#7DD3FC"
                  strokeWidth="2.8"
                  strokeLinejoin="round"
                  style={{ filter: 'drop-shadow(0 0 12px rgba(56,189,248,0.6))' }}
                />
                <circle cx="40" cy="40" r="6" fill="#34D399" />
              </svg>
            </div>
          )}

          {effectiveStyle === 'custom' && customImage && !imgFailed && (
            <CrystalAvatarOrb
              src={customImage}
              alt="معاينة الصورة المخصصة للمجسم"
              accentHex="#38BDF8"
              accentLight="#7DD3FC"
              state={motionMode === 'run' ? 'speaking' : motionMode === 'walk' ? 'listening' : 'idle'}
              interactive={true}
              size="md"
              onError={() => setImgFailed(true)}
              className="w-[82px] h-[82px]"
            />
          )}
        </div>
      </div>
    </div>
  );
}

/** Shared hook for natural blinking (every 3–4.2s) and autonomous curious gaze */
function useLivingEyes(mood: AvatarMood) {
  const moodRef = useRef<AvatarMood>(mood);
  moodRef.current = mood;
  const [blinking, setBlinking] = useState(false);
  const [pupilOffset, setPupilOffset] = useState<{ x: number; y: number }>({ x: 0, y: 0 });

  useEffect(() => {
    let blinkTimer = 0;
    let unblinkTimer = 0;
    const scheduleBlink = () => {
      const wait = 2900 + Math.random() * 1400;
      blinkTimer = window.setTimeout(() => {
        setBlinking(true);
        unblinkTimer = window.setTimeout(() => {
          setBlinking(false);
          scheduleBlink();
        }, 150);
      }, wait);
    };
    scheduleBlink();
    return () => {
      window.clearTimeout(blinkTimer);
      window.clearTimeout(unblinkTimer);
    };
  }, []);

  useEffect(() => {
    const pickGaze = () => {
      const m = moodRef.current;
      if (m === 'SAD') {
        setPupilOffset({ x: 0, y: 5 });
      } else if (m === 'SHY') {
        setPupilOffset({ x: 5, y: 2 });
      } else if (m === 'ANGRY') {
        setPupilOffset({ x: 0, y: -1 });
      } else if (m === 'PLAYFUL') {
        setPupilOffset({ x: Math.random() > 0.5 ? 5 : -5, y: -2 });
      } else {
        setPupilOffset({
          x: Math.round((Math.random() - 0.5) * 12),
          y: Math.round((Math.random() - 0.5) * 6),
        });
      }
    };
    pickGaze();
    const id = window.setInterval(pickGaze, 2100);
    return () => window.clearInterval(id);
  }, [mood]);

  return { blinking, pupilOffset };
}

function getMoodAnimClass(mood: AvatarMood, state: OrbState): string {
  if (mood === 'ANGRY') return 'animate-orb-angry';
  if (mood === 'HAPPY') return 'animate-orb-happy';
  if (mood === 'PLAYFUL') return 'animate-orb-playful';
  if (mood === 'CARING') return 'animate-orb-caring';
  if (mood === 'SHY') return 'animate-orb-shy';
  if (mood === 'SAD') return 'animate-orb-sad';
  return STATE_PALETTE[state].animClass;
}

/** Real-time speech cadence synced to SpeechSynthesis onboundary impulses + natural syllable rhythm */
function useSpeechCadence(isSpeaking: boolean, speechTick = 0) {
  const [mouthLevel, setMouthLevel] = useState<0 | 1 | 2>(0);
  const pulseRef = useRef<number>(0);

  // Boost pulse immediately on real browser word-boundary events
  useEffect(() => {
    if (!isSpeaking || speechTick === 0) return;
    pulseRef.current = 1.0;
    setMouthLevel((prev) => (prev === 2 ? 1 : 2));
  }, [isSpeaking, speechTick]);

  useEffect(() => {
    if (!isSpeaking) {
      pulseRef.current = 0;
      setMouthLevel(0);
      return;
    }

    let stepIdx = 0;
    const pattern: Array<0 | 1 | 2> = [1, 2, 1, 0, 2, 1, 2, 0, 1];
    const id = window.setInterval(() => {
      stepIdx = (stepIdx + 1) % pattern.length;
      const target = pattern[stepIdx];
      // Blend decay with natural rhythmic syllable energy
      pulseRef.current = Math.max(pulseRef.current * 0.55, target === 2 ? 0.95 : target === 1 ? 0.55 : 0.15);
      setMouthLevel(target);
    }, 125);

    return () => window.clearInterval(id);
  }, [isSpeaking]);

  return { mouthLevel, pulseRef };
}

/** Living Floating Mini Avatar rendered in the docked side corner */
export function FloatingMiniAvatar({
  styleVariant,
  mood,
  state,
  sizeVariant,
  side,
  customImage,
  securityAlert = false,
  onPress,
  onSwipeUp,
  onLongPress,
}: {
  styleVariant: AvatarStyle;
  mood: AvatarMood;
  state: OrbState;
  sizeVariant: AvatarSize;
  side: 'right' | 'left';
  customImage?: string | null;
  securityAlert?: boolean;
  onPress: () => void;
  onSwipeUp?: () => void;
  onLongPress?: () => void;
}) {
  const [imgFailed, setImgFailed] = useState(false);
  useEffect(() => {
    setImgFailed(false);
  }, [customImage]);
  const { blinking, pupilOffset } = useLivingEyes(mood);
  const smooth = useSmoothPalette(mood, state, 2000);
  const primary = smooth.primaryHex;
  const light = smooth.lightHex;
  const animClass = getMoodAnimClass(mood, state);
  const effectiveStyle: AvatarStyle =
    styleVariant === 'custom' && (!customImage || imgFailed) ? 'orb' : styleVariant;

  const gestureRef = useRef<{
    pointerId: number;
    startX: number;
    startY: number;
    timer: number;
    triggered: boolean;
  } | null>(null);

  useEffect(() => {
    return () => {
      if (gestureRef.current?.timer) {
        window.clearTimeout(gestureRef.current.timer);
      }
    };
  }, []);

  const clearGestureTimer = () => {
    if (gestureRef.current?.timer) {
      window.clearTimeout(gestureRef.current.timer);
      gestureRef.current.timer = 0;
    }
  };

  const handlePointerDown = (e: React.PointerEvent<HTMLButtonElement>) => {
    clearGestureTimer();
    const timer = onLongPress
      ? window.setTimeout(() => {
          if (gestureRef.current && !gestureRef.current.triggered) {
            gestureRef.current.triggered = true;
            onLongPress();
          }
        }, 550)
      : 0;
    gestureRef.current = {
      pointerId: e.pointerId,
      startX: e.clientX,
      startY: e.clientY,
      timer,
      triggered: false,
    };
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLButtonElement>) => {
    const g = gestureRef.current;
    if (!g || g.pointerId !== e.pointerId) return;
    const dx = Math.abs(e.clientX - g.startX);
    const dy = g.startY - e.clientY;
    if (dx > 12 || Math.abs(dy) > 12) {
      clearGestureTimer();
    }
    if (!g.triggered && dy >= 36 && onSwipeUp) {
      g.triggered = true;
      clearGestureTimer();
      onSwipeUp();
    }
  };

  const handlePointerUp = (e: React.PointerEvent<HTMLButtonElement>) => {
    const g = gestureRef.current;
    if (!g || g.pointerId !== e.pointerId) return;
    clearGestureTimer();
    const wasTriggered = g.triggered;
    const dy = g.startY - e.clientY;
    gestureRef.current = null;
    if (!wasTriggered) {
      if (dy >= 36 && onSwipeUp) {
        onSwipeUp();
      } else {
        onPress();
      }
    }
  };

  const handlePointerCancel = () => {
    clearGestureTimer();
    gestureRef.current = null;
  };

  const px = Math.max(-2.5, Math.min(2.5, pupilOffset.x * 0.45));
  const py = Math.max(-1.8, Math.min(1.8, pupilOffset.y * 0.4));

  return (
    <button
      type="button"
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={handlePointerUp}
      onPointerCancel={handlePointerCancel}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          onPress();
        }
      }}
      onContextMenu={(e) => {
        if (onLongPress) {
          e.preventDefault();
        }
      }}
      aria-label="المجسم العائم — ضغطة للاستماع، سحب لأعلى لكتم الصوت، ضغطة مطوّلة للأوضاع السريعة"
      className={`fixed bottom-24 z-30 flex items-center justify-center rounded-full bg-[#0B1224]/92 border-2 shadow-xl backdrop-blur-md cursor-pointer hover:scale-105 touch-none select-none ${animClass} ${
        side === 'right' ? 'right-4' : 'left-4'
      } ${
        sizeVariant === 'small'
          ? 'w-12 h-12'
          : sizeVariant === 'large'
            ? 'w-[72px] h-[72px]'
            : 'w-[60px] h-[60px]'
      }`}
      style={{
        borderColor: primary,
        boxShadow: `0 0 22px ${primary}66, inset 0 0 12px ${primary}28`,
      }}
    >
      {effectiveStyle === 'robot' && (
        <svg viewBox="0 0 48 48" className="w-[82%] h-[82%]" aria-hidden="true">
          <rect x="6" y="13" width="36" height="22" rx="10" fill="#060A15" />
          {(mood === 'SHY' || mood === 'CARING') && (
            <>
              <ellipse
                cx="12"
                cy="29"
                rx="4.2"
                ry="2.2"
                fill={mood === 'SHY' ? '#FB7185' : '#2DD4BF'}
                fillOpacity={mood === 'SHY' ? '0.9' : '0.6'}
              />
              <ellipse
                cx="36"
                cy="29"
                rx="4.2"
                ry="2.2"
                fill={mood === 'SHY' ? '#FB7185' : '#2DD4BF'}
                fillOpacity={mood === 'SHY' ? '0.9' : '0.6'}
              />
            </>
          )}
          {mood === 'HAPPY' ? (
            <>
              <path d="M12 26 Q17 16 22 26" fill="none" stroke={light} strokeWidth="3.2" strokeLinecap="round" />
              <path d="M26 26 Q31 16 36 26" fill="none" stroke={light} strokeWidth="3.2" strokeLinecap="round" />
            </>
          ) : mood === 'PLAYFUL' ? (
            <>
              <circle cx="17" cy="23" r="5" fill={light} />
              <circle cx={17 + px} cy={23 + py} r="2.3" fill="#060A15" />
              <path d="M26 24 Q31 18 36 24" fill="none" stroke={light} strokeWidth="3" strokeLinecap="round" />
            </>
          ) : (
            <>
              {mood === 'ANGRY' && (
                <>
                  <line x1="11" y1="15" x2="21" y2="19.5" stroke={light} strokeWidth="2.6" strokeLinecap="round" />
                  <line x1="37" y1="15" x2="27" y2="19.5" stroke={light} strokeWidth="2.6" strokeLinecap="round" />
                </>
              )}
              {blinking ? (
                <>
                  <rect x="12" y="22.5" width="10" height="2" rx="1" fill={light} />
                  <rect x="26" y="22.5" width="10" height="2" rx="1" fill={light} />
                </>
              ) : (
                <>
                  <circle cx="17" cy="23" r={mood === 'SAD' ? '3.8' : '4.8'} fill={light} />
                  <circle cx="31" cy="23" r={mood === 'SAD' ? '3.8' : '4.8'} fill={light} />
                  <circle cx={17 + px} cy={23 + py} r="2.2" fill="#060A15" />
                  <circle cx={31 + px} cy={23 + py} r="2.2" fill="#060A15" />
                  <circle cx={16 + px * 0.6} cy={21.5 + py * 0.6} r="1" fill="#FFFFFF" />
                  <circle cx={30 + px * 0.6} cy={21.5 + py * 0.6} r="1" fill="#FFFFFF" />
                </>
              )}
            </>
          )}
        </svg>
      )}
      {effectiveStyle === 'orb' && (
        <span
          className="w-[62%] h-[62%] rounded-full animate-mini-breathe"
          style={{
            background: smooth.coreGradient,
            boxShadow: `0 0 18px ${primary}`,
          }}
          aria-hidden="true"
        />
      )}
      {effectiveStyle === 'wave' && (
        <svg viewBox="0 0 48 48" className="w-[82%] h-[82%]" aria-hidden="true">
          <circle cx="24" cy="24" r="18" fill="none" stroke={primary} strokeWidth="2.2" strokeOpacity="0.45" />
          <circle cx="24" cy="24" r="12" fill="none" stroke={light} strokeWidth="2.4" strokeOpacity="0.8" />
          <circle cx="24" cy="24" r="5" fill={light} />
        </svg>
      )}
      {effectiveStyle === 'core' && (
        <svg viewBox="0 0 48 48" className="w-[80%] h-[80%]" aria-hidden="true">
          <path
            d="M24 6 L29 19 L42 24 L29 29 L24 42 L19 29 L6 24 L19 19 Z"
            fill="#060A15"
            stroke={light}
            strokeWidth="2.5"
            strokeLinejoin="round"
          />
          <circle cx="24" cy="24" r="4" fill={primary} />
        </svg>
      )}
      {effectiveStyle === 'custom' && customImage && !imgFailed && (
        <CrystalAvatarOrb
          src={customImage}
          alt="أَمْرِي"
          accentHex={primary}
          accentLight={light}
          state={state}
          mood={mood}
          securityAlert={securityAlert}
          interactive={false}
          size="sm"
          onError={() => setImgFailed(true)}
          className="w-full h-full"
        />
      )}
    </button>
  );
}

export function VoiceOrb({
  state,
  mood = 'NORMAL',
  styleVariant = 'orb',
  sizeVariant = 'medium',
  customImage,
  speechTick = 0,
  userVoiceTick = 0,
  securityAlert = false,
  onPress,
  disabled,
}: VoiceOrbProps) {
  const [customImgFailed, setCustomImgFailed] = useState(false);
  useEffect(() => {
    setCustomImgFailed(false);
  }, [customImage]);
  const effectiveStyle: AvatarStyle =
    styleVariant === 'custom' && (!customImage || customImgFailed) ? 'orb' : styleVariant;

  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const stateRef = useRef<OrbState>(state);
  const moodRef = useRef<AvatarMood>(mood);
  const styleRef = useRef<AvatarStyle>(effectiveStyle);
  const securityAlertRef = useRef<boolean>(securityAlert);
  const userVoicePulseRef = useRef<number>(0);
  stateRef.current = state;
  moodRef.current = mood;
  styleRef.current = effectiveStyle;
  securityAlertRef.current = securityAlert;

  useEffect(() => {
    if (userVoiceTick > 0) {
      userVoicePulseRef.current = 1.0;
    }
  }, [userVoiceTick]);

  const { blinking, pupilOffset } = useLivingEyes(mood);
  const { mouthLevel, pulseRef } = useSpeechCadence(state === 'speaking', speechTick);
  const smooth = useSmoothPalette(mood, state, 2000);

  const basePalette = STATE_PALETTE[state];
  const accentHex = smooth.primaryHex;
  const accentLight = smooth.lightHex;
  const coreGradient = smooth.coreGradient;
  const outerGlow = smooth.outerGlow;
  const moodAnimClass = getMoodAnimClass(mood, state);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const prefersReduced =
      typeof window !== 'undefined' &&
      window.matchMedia &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    let rafId = 0;
    let phase = 0;
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const size = 340;
    canvas.width = size * dpr;
    canvas.height = size * dpr;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

    const drawRing = (
      cx: number,
      cy: number,
      baseRadius: number,
      amp: number,
      freq: number,
      speedPhase: number,
      rgb: [number, number, number],
      alpha: number,
      lineWidth: number
    ) => {
      ctx.beginPath();
      const steps = 120;
      for (let i = 0; i <= steps; i++) {
        const theta = (i / steps) * Math.PI * 2;
        const harmonic =
          Math.sin(theta * freq + speedPhase) * 0.65 +
          Math.cos(theta * (freq + 2) - speedPhase * 1.3) * 0.35;
        const r = baseRadius + harmonic * amp;
        const x = cx + Math.cos(theta) * r;
        const y = cy + Math.sin(theta) * r;
        if (i === 0) ctx.moveTo(x, y);
        else ctx.lineTo(x, y);
      }
      ctx.closePath();
      ctx.strokeStyle = `rgba(${Math.round(rgb[0])}, ${Math.round(rgb[1])}, ${Math.round(rgb[2])}, ${alpha})`;
      ctx.lineWidth = lineWidth;
      ctx.stroke();
    };

    const render = () => {
      const current = stateRef.current;
      const curMood = moodRef.current;
      const variant = styleRef.current;
      const rgb = smooth.paletteRef.current.rgb;
      const rgbAlt = smooth.paletteRef.current.rgbAlt;

      ctx.clearRect(0, 0, size, size);
      const cx = size / 2;
      const cy = size / 2;

      const speed =
        curMood === 'ANGRY'
          ? 0.085
          : curMood === 'SAD'
            ? 0.006
            : curMood === 'SHY'
              ? 0.018
              : curMood === 'HAPPY'
                ? 0.048
                : curMood === 'PLAYFUL'
                  ? 0.046
                  : curMood === 'CARING'
                    ? 0.020
                    : current === 'speaking'
                      ? 0.042
                      : current === 'listening'
                        ? 0.032
                        : current === 'thinking'
                          ? 0.028
                          : 0.013;

      if (!prefersReduced) phase += speed;

      const breath = Math.sin(phase * 1.2) * (curMood === 'SAD' ? 2 : 6);

      if (variant === 'wave') {
        const speechBoost = current === 'speaking' ? pulseRef.current * 8.5 : 0;
        const amp =
          speechBoost +
          (curMood === 'ANGRY'
            ? 17
            : curMood === 'HAPPY'
              ? 12
              : curMood === 'PLAYFUL'
                ? 11
                : curMood === 'SAD'
                  ? 1.8
                  : curMood === 'SHY'
                    ? 4.5
                    : curMood === 'CARING'
                      ? 5.5
                      : current === 'speaking'
                        ? 8
                        : current === 'listening'
                          ? 9
                          : 4.2);
        const freq = curMood === 'ANGRY' ? 10 : curMood === 'PLAYFUL' ? 6 : curMood === 'SAD' ? 2 : 4;
        const lw = curMood === 'ANGRY' ? 3.1 : curMood === 'HAPPY' ? 2.8 : 2.3;
        drawRing(cx, cy, 84 + breath * 0.8, amp, freq, phase, rgb, curMood === 'SAD' ? 0.55 : 0.94, lw);
        drawRing(cx, cy, 112 - breath * 0.5, amp * 0.82, freq + 1, -phase * 1.15, rgbAlt, 0.72, lw * 0.8);
        drawRing(cx, cy, 138 + breath * 0.35, amp * 0.55, Math.max(2, freq - 1), phase * 0.85, rgb, 0.44, lw * 0.6);
      } else if (variant === 'core') {
        const rotMul =
          curMood === 'ANGRY'
            ? 3.0
            : curMood === 'HAPPY' || curMood === 'PLAYFUL'
              ? 1.65
              : curMood === 'SAD'
                ? 0.14
                : current === 'thinking'
                  ? 1.2
                  : 0.48;
        ctx.save();
        ctx.translate(cx, cy);
        ctx.rotate(phase * rotMul);
        ctx.setLineDash(curMood === 'ANGRY' ? [8, 6] : [14, 10]);
        ctx.beginPath();
        ctx.arc(0, 0, 128 + breath * 0.7, 0, Math.PI * 2);
        ctx.strokeStyle = rgbToCss(rgb, curMood === 'SAD' ? 0.32 : 0.72);
        ctx.lineWidth = curMood === 'ANGRY' ? 3 : 2;
        ctx.stroke();
        ctx.setLineDash([]);
        ctx.rotate(-phase * rotMul * 1.8);
        ctx.beginPath();
        ctx.arc(0, 0, 112 - breath * 0.5, 0, Math.PI * 2);
        ctx.strokeStyle = rgbToCss(rgbAlt, 0.45);
        ctx.lineWidth = 1.4;
        ctx.stroke();
        // Orbiting glowing energy node
        const nodeR = curMood === 'ANGRY' ? 6 : 4.5;
        ctx.beginPath();
        ctx.arc(128 + breath * 0.7, 0, nodeR, 0, Math.PI * 2);
        ctx.fillStyle = rgbToCss(rgbAlt, 0.95);
        ctx.fill();
        ctx.restore();
      } else {
        const isDanger = securityAlertRef.current || curMood === 'ANGRY';
        userVoicePulseRef.current *= 0.9;
        const userBoost = current === 'listening' ? userVoicePulseRef.current * 9.5 : 0;
        const speechBoost = current === 'speaking' ? pulseRef.current * 7.5 : 0;
        const amp =
          userBoost +
          speechBoost +
          (isDanger
            ? 14
            : curMood === 'HAPPY'
              ? 9
              : curMood === 'SAD'
                ? 1.4
                : current === 'speaking'
                  ? 6.5
                  : current === 'listening'
                    ? 7.5
                    : 3.2);
        const freq = isDanger ? 8 : current === 'listening' ? 6 : 4;
        const activeRgb: RgbTuple = isDanger ? [239, 68, 68] : rgb;
        const activeRgbAlt: RgbTuple = isDanger ? [251, 146, 60] : rgbAlt;
        drawRing(cx, cy, 118 + breath * 0.7, amp, freq, phase, activeRgb, curMood === 'SAD' ? 0.24 : isDanger ? 0.85 : 0.62, isDanger ? 2.4 : 1.9);
        drawRing(cx, cy, 134 - breath * 0.4, amp * 0.72, freq + 1, -phase * 0.95, activeRgbAlt, isDanger ? 0.55 : 0.34, isDanger ? 1.8 : 1.3);

        // Twin orbiting life sparks + trailing tail for Glowing Orb & 3D Crystal Sphere
        if (variant === 'orb' || variant === 'custom') {
          for (let t = 0; t < 4; t++) {
            const tp = phase * 1.35 - t * 0.16;
            const ox = cx + Math.cos(tp) * (118 + breath * 0.7);
            const oy = cy + Math.sin(tp) * (118 + breath * 0.7);
            ctx.beginPath();
            ctx.arc(ox, oy, Math.max(1.8, (isDanger ? 6.5 : 5) - t * 0.9), 0, Math.PI * 2);
            ctx.fillStyle = rgbToCss(activeRgbAlt, 0.9 - t * 0.22);
            ctx.fill();

            const tp2 = -phase * 1.1 + Math.PI + t * 0.16;
            const ox2 = cx + Math.cos(tp2) * (132 - breath * 0.4);
            const oy2 = cy + Math.sin(tp2) * (132 - breath * 0.4);
            ctx.beginPath();
            ctx.arc(ox2, oy2, Math.max(1.5, 4 - t * 0.7), 0, Math.PI * 2);
            ctx.fillStyle = rgbToCss(activeRgb, 0.72 - t * 0.18);
            ctx.fill();
          }
        }
      }

      if (!prefersReduced) rafId = window.requestAnimationFrame(render);
    };

    render();
    return () => {
      if (rafId) window.cancelAnimationFrame(rafId);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [effectiveStyle]);

  const pupilX = Math.max(-6, Math.min(6, pupilOffset.x));
  const pupilY = Math.max(-4, Math.min(4, pupilOffset.y));

  return (
    <div
      className={`relative flex items-center justify-center w-[300px] h-[300px] sm:w-[340px] sm:h-[340px] select-none transition-transform duration-300 ${SIZE_SCALE[sizeVariant]}`}
    >
      {/* Ambient outer atmospheric glow */}
      <div
        className="absolute inset-0 rounded-full transition-transform duration-[2000ms] ease-in-out pointer-events-none"
        style={{
          background: outerGlow,
          filter: 'blur(26px)',
          transform:
            mood === 'ANGRY' || mood === 'HAPPY'
              ? 'scale(1.30)'
              : mood === 'SAD'
                ? 'scale(0.92)'
                : state === 'idle' && mood === 'NORMAL'
                  ? 'scale(1.08)'
                  : 'scale(1.22)',
        }}
        aria-hidden="true"
      />

      {/* Harmonic audio rings / neon wave / smart core orbit canvas */}
      <canvas
        ref={canvasRef}
        className="absolute inset-0 w-full h-full pointer-events-none"
        aria-hidden="true"
      />

      {/* Variant 1: Living Full-Body Articulated Robot (Head + Torso + Arms + Legs + Joints) */}
      {effectiveStyle === 'robot' && (
        <button
          type="button"
          onClick={onPress}
          disabled={disabled}
          aria-label={basePalette.ariaLabel}
          className={`relative z-10 flex flex-col items-center justify-center w-[220px] h-[250px] cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 rounded-3xl ${moodAnimClass}`}
        >
          <svg
            viewBox="0 0 180 212"
            className="w-[200px] h-[232px] overflow-visible animate-robot-walk"
            style={{ filter: `drop-shadow(0 16px 28px ${accentHex}45)` }}
            aria-hidden="true"
          >
            {/* Floor shadow */}
            <ellipse cx="90" cy="196" rx="44" ry="8" fill="#020617" fillOpacity="0.65" />

            {/* Left Leg (Articulated thigh + knee + shin + foot) */}
            <g className="animate-leg-l-walk">
              <circle cx="75" cy="146" r="5" fill={accentHex} />
              <line x1="75" y1="146" x2="72" y2="167" stroke={accentLight} strokeWidth="10" strokeLinecap="round" />
              <circle cx="72" cy="167" r="4.5" fill={accentHex} />
              <line x1="72" y1="167" x2="70" y2="184" stroke="#CBD5E1" strokeWidth="9" strokeLinecap="round" />
              <rect x="57" y="182" width="24" height="11" rx="5.5" fill="#0B1224" stroke={accentHex} strokeWidth="2.5" />
            </g>

            {/* Right Leg */}
            <g className="animate-leg-r-walk">
              <circle cx="105" cy="146" r="5" fill={accentHex} />
              <line x1="105" y1="146" x2="108" y2="167" stroke={accentLight} strokeWidth="10" strokeLinecap="round" />
              <circle cx="108" cy="167" r="4.5" fill={accentHex} />
              <line x1="108" y1="167" x2="110" y2="184" stroke="#CBD5E1" strokeWidth="9" strokeLinecap="round" />
              <rect x="99" y="182" width="24" height="11" rx="5.5" fill="#0B1224" stroke={accentHex} strokeWidth="2.5" />
            </g>

            {/* Left Arm (Shoulder + upper + elbow + forearm + hand) */}
            <g className="animate-arm-l-walk">
              <circle cx="53" cy="105" r="7" fill="#0B1224" stroke={accentHex} strokeWidth="2.5" />
              <line x1="48" y1="107" x2="36" y2="127" stroke={accentLight} strokeWidth="9" strokeLinecap="round" />
              <circle cx="36" cy="127" r="4.5" fill={accentHex} />
              <line x1="36" y1="127" x2="32" y2="145" stroke="#CBD5E1" strokeWidth="8" strokeLinecap="round" />
              <circle cx="31" cy="149" r="7.5" fill="#0B1224" stroke={accentLight} strokeWidth="2.5" />
            </g>

            {/* Right Arm (waves warmly when Happy / Playful / Speaking!) */}
            <g
              className={
                mood === 'HAPPY' || mood === 'PLAYFUL' || state === 'speaking'
                  ? 'animate-arm-wave'
                  : 'animate-arm-r-walk'
              }
            >
              <circle cx="127" cy="105" r="7" fill="#0B1224" stroke={accentHex} strokeWidth="2.5" />
              <line x1="132" y1="107" x2="144" y2="127" stroke={accentLight} strokeWidth="9" strokeLinecap="round" />
              <circle cx="144" cy="127" r="4.5" fill={accentHex} />
              <line x1="144" y1="127" x2="148" y2="145" stroke="#CBD5E1" strokeWidth="8" strokeLinecap="round" />
              <circle cx="149" cy="149" r="7.5" fill="#0B1224" stroke={accentLight} strokeWidth="2.5" />
            </g>

            {/* Torso */}
            <rect
              x="58"
              y="96"
              width="64"
              height="52"
              rx="18"
              fill="#0B1224"
              stroke={accentHex}
              strokeWidth="3.5"
            />
            {/* Chest plate & pulsing energy core */}
            <rect x="70" y="106" width="40" height="30" rx="10" fill="#060A15" stroke="rgba(255,255,255,0.1)" strokeWidth="1.5" />
            <circle cx="90" cy="121" r="9" fill={accentLight} fillOpacity="0.25" className="animate-mini-breathe" />
            <circle cx="90" cy="121" r="5" fill={accentLight} style={{ filter: `drop-shadow(0 0 8px ${accentHex})` }} />

            {/* Neck connector */}
            <rect x="81" y="84" width="18" height="14" rx="5" fill={accentHex} />

            {/* Antenna */}
            <line x1="90" y1="16" x2="90" y2="30" stroke={accentHex} strokeWidth="3.5" strokeLinecap="round" />
            <circle
              cx="90"
              cy="12"
              r="6.5"
              fill={accentLight}
              style={{ filter: `drop-shadow(0 0 10px ${accentLight})` }}
            />

            {/* Head */}
            <rect
              x="36"
              y="26"
              width="108"
              height="62"
              rx="26"
              fill="#0B1224"
              stroke={accentHex}
              strokeWidth="3.8"
            />

            {/* Visor Screen */}
            <rect x="48" y="36" width="84" height="42" rx="16" fill="#060A15" stroke="rgba(255,255,255,0.12)" strokeWidth="1.5" />

            {/* Cheek Blush for SHY / CARING */}
            {(mood === 'SHY' || mood === 'CARING') && (
              <>
                <ellipse
                  cx="59"
                  cy="63"
                  rx="8.5"
                  ry="4.5"
                  fill={mood === 'SHY' ? '#FB7185' : '#2DD4BF'}
                  fillOpacity={mood === 'SHY' ? '0.88' : '0.55'}
                />
                <ellipse
                  cx="121"
                  cy="63"
                  rx="8.5"
                  ry="4.5"
                  fill={mood === 'SHY' ? '#FB7185' : '#2DD4BF'}
                  fillOpacity={mood === 'SHY' ? '0.88' : '0.55'}
                />
              </>
            )}

            {/* Eyes with REAL moving pupils */}
            {mood === 'HAPPY' ? (
              <>
                <path d="M62 58 Q72 44 82 58" fill="none" stroke={accentLight} strokeWidth="4.8" strokeLinecap="round" />
                <path d="M98 58 Q108 44 118 58" fill="none" stroke={accentLight} strokeWidth="4.8" strokeLinecap="round" />
              </>
            ) : mood === 'PLAYFUL' ? (
              <>
                <circle cx="72" cy="53" r="9.5" fill={accentLight} />
                <circle cx={72 + pupilX * 0.55} cy={53 + pupilY * 0.5} r="4.6" fill="#060A15" />
                <circle cx={70 + pupilX * 0.4} cy={50.5 + pupilY * 0.4} r="2" fill="#FFFFFF" />
                <path d="M98 55 Q108 47 118 55" fill="none" stroke={accentLight} strokeWidth="4.8" strokeLinecap="round" />
              </>
            ) : (
              <>
                {mood === 'ANGRY' && (
                  <>
                    <line x1="60" y1="40" x2="82" y2="48" stroke={accentLight} strokeWidth="4" strokeLinecap="round" />
                    <line x1="120" y1="40" x2="98" y2="48" stroke={accentLight} strokeWidth="4" strokeLinecap="round" />
                  </>
                )}
                {mood === 'SAD' && (
                  <>
                    <line x1="61" y1="48" x2="81" y2="42" stroke={accentLight} strokeWidth="3.2" strokeLinecap="round" strokeOpacity="0.8" />
                    <line x1="119" y1="48" x2="99" y2="42" stroke={accentLight} strokeWidth="3.2" strokeLinecap="round" strokeOpacity="0.8" />
                  </>
                )}
                {blinking ? (
                  <>
                    <line x1="63" y1="53" x2="81" y2="53" stroke={accentLight} strokeWidth="3.5" strokeLinecap="round" />
                    <line x1="99" y1="53" x2="117" y2="53" stroke={accentLight} strokeWidth="3.5" strokeLinecap="round" />
                  </>
                ) : (
                  <>
                    <ellipse
                      cx="72"
                      cy="53"
                      rx="10"
                      ry={mood === 'SAD' ? 7 : mood === 'ANGRY' ? 8 : 10}
                      fill={accentLight}
                    />
                    <ellipse
                      cx="108"
                      cy="53"
                      rx="10"
                      ry={mood === 'SAD' ? 7 : mood === 'ANGRY' ? 8 : 10}
                      fill={accentLight}
                    />
                    <circle cx={72 + pupilX * 0.58} cy={53 + pupilY * 0.5} r="4.6" fill="#060A15" />
                    <circle cx={108 + pupilX * 0.58} cy={53 + pupilY * 0.5} r="4.6" fill="#060A15" />
                    <circle cx={70 + pupilX * 0.42} cy={50.5 + pupilY * 0.4} r="1.9" fill="#FFFFFF" />
                    <circle cx={106 + pupilX * 0.42} cy={50.5 + pupilY * 0.4} r="1.9" fill="#FFFFFF" />
                  </>
                )}
              </>
            )}

            {/* Mouth (synced smoothly to spoken syllable cadence when speaking!) */}
            {state === 'speaking' && mouthLevel > 0 ? (
              <ellipse
                cx="90"
                cy={mood === 'SAD' ? 68 : 67}
                rx={mouthLevel === 2 ? 12 : 8.5}
                ry={mouthLevel === 2 ? 6.8 : 3.8}
                fill="#0B1224"
                stroke={accentLight}
                strokeWidth="2.8"
                style={{ transition: 'rx 90ms ease-out, ry 90ms ease-out' }}
              />
            ) : mood === 'SAD' ? (
              <path d="M77 71 Q90 61 103 71" fill="none" stroke={accentLight} strokeWidth="3" strokeLinecap="round" />
            ) : mood === 'ANGRY' ? (
              <path d="M76 70 L83 65 L90 71 L97 65 L104 70" fill="none" stroke={accentLight} strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" />
            ) : mood === 'HAPPY' || mood === 'CARING' || mood === 'PLAYFUL' ? (
              <path d="M77 65 Q90 75 103 65" fill="none" stroke={accentLight} strokeWidth="3" strokeLinecap="round" />
            ) : (
              <line x1="80" y1="68" x2="100" y2="68" stroke={accentLight} strokeWidth="2.8" strokeLinecap="round" />
            )}
          </svg>

          <span className="-mt-1 text-[11px] font-medium text-slate-300">
            {mood !== 'NORMAL' ? MOOD_VISUALS[mood].label : state === 'listening' ? 'اضغط للإيقاف' : 'اضغط للتحدث'}
          </span>
        </button>
      )}

      {/* Variant 2: Living Glowing Orb */}
      {effectiveStyle === 'orb' && (
        <div
          className={`relative flex items-center justify-center w-[196px] h-[196px] sm:w-[218px] sm:h-[218px] rounded-full ${moodAnimClass}`}
          style={{
            background: coreGradient,
            boxShadow: `0 24px ${mood === 'ANGRY' ? '92px' : '74px'} ${accentHex}${mood === 'SAD' ? '33' : '66'}, inset 0 1px 32px rgba(255, 255, 255, 0.3)`,
          }}
        >
          <div className="absolute inset-[10px] rounded-full border border-white/20 pointer-events-none" aria-hidden="true" />
          <button
            type="button"
            onClick={onPress}
            disabled={disabled}
            aria-label={basePalette.ariaLabel}
            className="group relative z-10 flex items-center justify-center w-[88px] h-[88px] sm:w-[96px] sm:h-[96px] rounded-full bg-[#070A12]/45 hover:bg-[#070A12]/60 active:scale-95 backdrop-blur-md border border-white/25 text-white transition-all duration-200 cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 disabled:opacity-60"
          >
            {state === 'idle' && <Mic className="w-8 h-8 stroke-[1.75] text-white group-hover:scale-105 transition-transform" />}
            {state === 'listening' && <Square className="w-6 h-6 stroke-[2] fill-emerald-200 text-emerald-100" />}
            {state === 'thinking' && <div className="w-7 h-7 rounded-full border-2 border-amber-200/30 border-t-amber-100 animate-spin" />}
            {state === 'speaking' && <Volume2 className="w-8 h-8 stroke-[1.75] text-sky-100 group-hover:scale-105 transition-transform" />}
          </button>
        </div>
      )}

      {/* Variant 3: Living Neon Wave */}
      {effectiveStyle === 'wave' && (
        <button
          type="button"
          onClick={onPress}
          disabled={disabled}
          aria-label={basePalette.ariaLabel}
          className={`relative z-10 flex items-center justify-center w-[114px] h-[114px] rounded-full bg-[#0B1120]/90 border-2 backdrop-blur-md active:scale-95 cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 ${moodAnimClass}`}
          style={{
            borderColor: accentLight,
            boxShadow: `0 0 ${mood === 'ANGRY' ? '58px' : '42px'} ${accentHex}${mood === 'SAD' ? '33' : '70'}, inset 0 0 26px ${accentHex}38`,
          }}
        >
          {state === 'idle' && <Mic className="w-9 h-9 stroke-[1.7]" style={{ color: accentLight }} />}
          {state === 'listening' && <Square className="w-7 h-7 stroke-[2] fill-emerald-200 text-emerald-100" />}
          {state === 'thinking' && <div className="w-8 h-8 rounded-full border-2 border-amber-200/30 border-t-amber-100 animate-spin" />}
          {state === 'speaking' && <Volume2 className="w-9 h-9 stroke-[1.7] text-sky-100" />}
        </button>
      )}

      {/* Variant 4: Living Smart Core */}
      {effectiveStyle === 'core' && (
        <button
          type="button"
          onClick={onPress}
          disabled={disabled}
          aria-label={basePalette.ariaLabel}
          className={`relative z-10 flex items-center justify-center w-[198px] h-[198px] active:scale-95 transition-transform duration-200 cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 rounded-full ${moodAnimClass}`}
        >
          <svg viewBox="0 0 180 180" className="w-full h-full drop-shadow-2xl" aria-hidden="true">
            <defs>
              <linearGradient id="smart-core-grad" x1="0%" y1="0%" x2="100%" y2="100%">
                <stop offset="0%" stopColor={accentLight} />
                <stop offset="100%" stopColor={accentHex} />
              </linearGradient>
            </defs>
            <path
              d="M90 12 L114 66 L168 90 L114 114 L90 168 L66 114 L12 90 L66 66 Z"
              fill="#0B1224"
              stroke="url(#smart-core-grad)"
              strokeWidth="4.5"
              strokeLinejoin="round"
              style={{ filter: `drop-shadow(0 0 ${mood === 'ANGRY' ? '30px' : '22px'} ${accentHex}aa)` }}
            />
            <path
              d="M90 42 L103 77 L138 90 L103 103 L90 138 L77 103 L42 90 L77 77 Z"
              fill={`${accentHex}38`}
              stroke={accentLight}
              strokeWidth="1.8"
              strokeLinejoin="round"
            />
          </svg>
          <span className="absolute flex items-center justify-center text-white">
            {state === 'idle' && <Mic className="w-8 h-8 stroke-[1.8]" />}
            {state === 'listening' && <Square className="w-6 h-6 stroke-[2] fill-emerald-200 text-emerald-100" />}
            {state === 'thinking' && <div className="w-7 h-7 rounded-full border-2 border-amber-200/30 border-t-amber-100 animate-spin" />}
            {state === 'speaking' && <Volume2 className="w-8 h-8 stroke-[1.8] text-sky-100" />}
          </span>
        </button>
      )}

      {/* Variant 5: Sculpted 3D Crystal Avatar Sphere with Parallax Tilt, Glass Highlights & Reactive Neon Ring */}
      {effectiveStyle === 'custom' && customImage && !customImgFailed && (
        <button
          type="button"
          onClick={onPress}
          disabled={disabled}
          aria-label={basePalette.ariaLabel}
          className={`group relative z-10 flex items-center justify-center w-[212px] h-[212px] sm:w-[232px] sm:h-[232px] rounded-full cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 disabled:opacity-60 ${
            securityAlert ? 'animate-orb-angry' : mood === 'ANGRY' ? moodAnimClass : ''
          }`}
        >
          <CrystalAvatarOrb
            src={customImage}
            alt="صورة أَمْرِي المخصصة ثلاثية الأبعاد"
            accentHex={accentHex}
            accentLight={accentLight}
            state={state}
            mood={mood}
            securityAlert={securityAlert}
            pulseTick={state === 'listening' ? userVoiceTick : speechTick}
            interactive={true}
            size="lg"
            onError={() => setCustomImgFailed(true)}
            className="w-full h-full"
            overlay={
              <span
                className="pointer-events-none absolute inset-x-0 bottom-0 h-16 bg-gradient-to-t from-black/82 via-black/32 to-transparent flex items-end justify-center pb-3 text-white"
                aria-hidden="true"
              >
                {state === 'idle' && <Mic className="w-6 h-6 stroke-[1.9] drop-shadow" />}
                {state === 'listening' && <Square className="w-5 h-5 stroke-[2] fill-emerald-200 text-emerald-100 drop-shadow" />}
                {state === 'thinking' && <span className="w-5 h-5 rounded-full border-2 border-amber-200/30 border-t-amber-100 animate-spin" />}
                {state === 'speaking' && <Volume2 className="w-6 h-6 stroke-[1.9] text-sky-100 drop-shadow" />}
              </span>
            }
          />
        </button>
      )}
    </div>
  );
}
