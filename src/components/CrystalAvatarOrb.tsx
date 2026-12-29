import { ReactNode, useEffect, useRef, useState } from 'react';
import { AvatarMood, OrbState } from '../types/amri';

interface CrystalAvatarOrbProps {
  src: string;
  alt: string;
  accentHex: string;
  accentLight: string;
  state?: OrbState;
  mood?: AvatarMood;
  securityAlert?: boolean;
  /** Incrementing tick fired by real word boundaries (speaking) or interim speech (listening) */
  pulseTick?: number;
  /** Enables autonomous floating tilt + interactive pointer/touch parallax */
  interactive?: boolean;
  /** Controls ring thickness & shadow scale cleanly across thumbnail / mini / main orb */
  size?: 'xs' | 'sm' | 'md' | 'lg';
  className?: string;
  onError?: () => void;
  /** Optional overlay icon/scrim rendered near the lower rim of the glass sphere */
  overlay?: ReactNode;
}

const SIZE_STYLES: Record<
  NonNullable<CrystalAvatarOrbProps['size']>,
  {
    ringPadding: string;
    specularTop: string;
    causticSize: string;
    rimBorder: string;
    maxTilt: number;
    parallaxPx: number;
    shadowDepth: string;
  }
> = {
  xs: {
    ringPadding: 'p-[2px]',
    specularTop: 'w-[58%] h-[30%] top-[6%] left-[12%]',
    causticSize: 'w-[12%] h-[7%] top-[16%] left-[21%]',
    rimBorder: 'border',
    maxTilt: 0,
    parallaxPx: 0,
    shadowDepth: '0 6px 16px',
  },
  sm: {
    ringPadding: 'p-[2.5px]',
    specularTop: 'w-[60%] h-[31%] top-[6%] left-[12%]',
    causticSize: 'w-[12%] h-[7%] top-[15%] left-[20%]',
    rimBorder: 'border',
    maxTilt: 10,
    parallaxPx: 3,
    shadowDepth: '0 10px 26px',
  },
  md: {
    ringPadding: 'p-[3px]',
    specularTop: 'w-[62%] h-[32%] top-[5%] left-[12%]',
    causticSize: 'w-[11%] h-[6.5%] top-[14%] left-[20%]',
    rimBorder: 'border-[1.5px]',
    maxTilt: 14,
    parallaxPx: 5,
    shadowDepth: '0 14px 36px',
  },
  lg: {
    ringPadding: 'p-[5px]',
    specularTop: 'w-[64%] h-[34%] top-[5%] left-[11%]',
    causticSize: 'w-[10%] h-[6%] top-[14%] left-[20%]',
    rimBorder: 'border-[1.5px]',
    maxTilt: 17,
    parallaxPx: 9,
    shadowDepth: '0 22px 68px',
  },
};

/**
 * 100% offline, GPU-composited 3D Crystal Sphere container for custom avatar photos.
 * Uses direct ref transform interpolation in rAF (zero React re-renders per frame)
 * so parallax depth, specular highlights, and neon voice pulses stay silky smooth
 * even on budget Android devices like Redmi 9A.
 */
export function CrystalAvatarOrb({
  src,
  alt,
  accentHex,
  accentLight,
  state = 'idle',
  mood = 'NORMAL',
  securityAlert = false,
  pulseTick = 0,
  interactive = true,
  size = 'lg',
  className = '',
  onError,
  overlay,
}: CrystalAvatarOrbProps) {
  const [imgFailed, setImgFailed] = useState(false);
  useEffect(() => {
    setImgFailed(false);
  }, [src]);

  const cfg = SIZE_STYLES[size];
  const containerRef = useRef<HTMLDivElement | null>(null);
  const sphereRef = useRef<HTMLDivElement | null>(null);
  const photoRef = useRef<HTMLImageElement | null>(null);
  const specularRef = useRef<HTMLSpanElement | null>(null);
  const haloRef = useRef<HTMLSpanElement | null>(null);

  const pointerTargetRef = useRef<{ x: number; y: number; active: boolean }>({
    x: 0,
    y: 0,
    active: false,
  });
  const currentTiltRef = useRef<{ x: number; y: number }>({ x: 0, y: 0 });
  const audioEnergyRef = useRef<number>(0);

  const stateRef = useRef<OrbState>(state);
  const moodRef = useRef<AvatarMood>(mood);
  const alertRef = useRef<boolean>(securityAlert);
  stateRef.current = state;
  moodRef.current = mood;
  alertRef.current = securityAlert;

  // Boost audio-reactive energy on real speech boundary or user interim speech impulses
  useEffect(() => {
    if (pulseTick === 0) return;
    audioEnergyRef.current = 1.0;
  }, [pulseTick]);

  // Unified rAF loop for autonomous floating 3D drift + interactive pointer parallax + voice pulse
  useEffect(() => {
    if (!interactive || cfg.maxTilt === 0) return;

    const prefersReduced =
      typeof window !== 'undefined' &&
      window.matchMedia &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (prefersReduced) return;

    let rafId = 0;
    const startTime = performance.now();

    const tick = (now: number) => {
      const elapsed = (now - startTime) * 0.001;
      const curState = stateRef.current;
      const curMood = moodRef.current;
      const isAlert = alertRef.current || curMood === 'ANGRY';

      // Smoothly decay impulse energy and blend with live state cadence
      audioEnergyRef.current *= 0.88;
      let basePulse = 0;
      if (isAlert) {
        basePulse = 0.52 + Math.sin(elapsed * 8.2) * 0.34;
      } else if (curState === 'listening') {
        basePulse = 0.36 + Math.sin(elapsed * 5.0) * 0.22;
      } else if (curState === 'speaking') {
        basePulse = 0.42 + Math.sin(elapsed * 6.8) * 0.24;
      } else if (curState === 'thinking') {
        basePulse = 0.24 + Math.sin(elapsed * 3.6) * 0.14;
      } else {
        basePulse = 0.08 + Math.sin(elapsed * 1.6) * 0.06;
      }
      const energy = Math.min(1, Math.max(basePulse, audioEnergyRef.current));

      // Compute target tilt: finger/cursor when hovering/touching, calm orbital drift otherwise
      let targetX = 0;
      let targetY = 0;
      if (pointerTargetRef.current.active) {
        targetX = pointerTargetRef.current.x;
        targetY = pointerTargetRef.current.y;
      } else {
        const driftAmp = isAlert ? 0.55 : curState === 'idle' ? 0.42 : 0.48;
        const driftSpeed = isAlert ? 1.8 : 0.72;
        targetX = Math.sin(elapsed * driftSpeed) * driftAmp;
        targetY = Math.cos(elapsed * driftSpeed * 0.78) * driftAmp * 0.75;
      }

      // Smooth spring-like damping
      currentTiltRef.current.x += (targetX - currentTiltRef.current.x) * 0.095;
      currentTiltRef.current.y += (targetY - currentTiltRef.current.y) * 0.095;

      const tx = currentTiltRef.current.x;
      const ty = currentTiltRef.current.y;
      const rotY = tx * cfg.maxTilt;
      const rotX = -ty * cfg.maxTilt * 0.9;
      const scaleBoost = 1 + energy * (size === 'lg' ? 0.045 : 0.03);

      if (sphereRef.current) {
        sphereRef.current.style.transform = `perspective(760px) rotateX(${rotX.toFixed(2)}deg) rotateY(${rotY.toFixed(2)}deg) scale(${scaleBoost.toFixed(3)})`;
      }

      if (photoRef.current) {
        const px = -tx * cfg.parallaxPx;
        const py = -ty * cfg.parallaxPx;
        photoRef.current.style.transform = `translate3d(${px.toFixed(2)}px, ${py.toFixed(2)}px, 0) scale(1.16)`;
      }

      if (specularRef.current) {
        const sx = tx * cfg.parallaxPx * 1.6;
        const sy = ty * cfg.parallaxPx * 1.4;
        specularRef.current.style.transform = `translate3d(${sx.toFixed(2)}px, ${sy.toFixed(2)}px, 0) rotate(-24deg)`;
      }

      if (haloRef.current) {
        const haloScale = 1 + energy * (isAlert ? 0.20 : 0.14);
        const haloOpacity = (isAlert ? 0.52 : 0.28) + energy * 0.48;
        haloRef.current.style.transform = `scale(${haloScale.toFixed(3)})`;
        haloRef.current.style.opacity = Math.min(1, haloOpacity).toFixed(2);
      }

      rafId = window.requestAnimationFrame(tick);
    };

    rafId = window.requestAnimationFrame(tick);
    return () => {
      if (rafId) window.cancelAnimationFrame(rafId);
    };
  }, [interactive, cfg.maxTilt, cfg.parallaxPx, size]);

  const updatePointer = (clientX: number, clientY: number) => {
    const el = containerRef.current;
    if (!el || !interactive) return;
    const rect = el.getBoundingClientRect();
    if (!rect.width || !rect.height) return;
    const nx = ((clientX - rect.left) / rect.width) * 2 - 1;
    const ny = ((clientY - rect.top) / rect.height) * 2 - 1;
    pointerTargetRef.current = {
      x: Math.max(-1, Math.min(1, nx)),
      y: Math.max(-1, Math.min(1, ny)),
      active: true,
    };
  };

  const resetPointer = () => {
    pointerTargetRef.current.active = false;
  };

  // Resolve neon ring colors dynamically by Security Alert -> Mood -> Voice State
  const isDanger = securityAlert || mood === 'ANGRY';
  const ringPrimary = isDanger ? '#EF4444' : accentHex;
  const ringLight = isDanger ? '#FB923C' : accentLight;
  const rimSpinDuration = isDanger
    ? '1.9s'
    : state === 'listening'
      ? '3.2s'
      : state === 'speaking'
        ? '2.8s'
        : state === 'thinking'
          ? '2.2s'
          : '9s';

  const outerShadowAlpha = isDanger ? 'aa' : state === 'idle' && mood === 'NORMAL' ? '66' : '99';

  return (
    <div
      ref={containerRef}
      onPointerMove={(e) => updatePointer(e.clientX, e.clientY)}
      onPointerDown={(e) => updatePointer(e.clientX, e.clientY)}
      onPointerLeave={resetPointer}
      onPointerUp={resetPointer}
      onPointerCancel={resetPointer}
      className={`relative flex items-center justify-center rounded-full ${className}`}
      style={{ transformStyle: 'preserve-3d' }}
    >
      {/* Dynamic Neon Outer Pulse Halo */}
      <span
        ref={haloRef}
        className={`pointer-events-none absolute -inset-2 rounded-full ${
          isDanger ? 'animate-crystal-alert' : ''
        }`}
        style={{
          background: `radial-gradient(circle, ${ringPrimary}${isDanger ? '66' : '44'} 0%, ${ringLight}22 46%, transparent 72%)`,
          filter: size === 'xs' ? 'blur(6px)' : size === 'sm' ? 'blur(10px)' : 'blur(18px)',
          opacity: isDanger ? 0.85 : 0.45,
          transition: 'opacity 300ms ease, background 900ms ease',
        }}
        aria-hidden="true"
      />

      {/* Secondary alert wave ring for immediate security visibility */}
      {isDanger && size !== 'xs' && (
        <span
          className="pointer-events-none absolute -inset-3 rounded-full border border-rose-400/60 animate-halo-ripple"
          aria-hidden="true"
        />
      )}

      {/* 3D Tilting Crystal Sphere Assembly */}
      <div
        ref={sphereRef}
        className={`relative w-full h-full rounded-full ${cfg.ringPadding} will-change-transform`}
        style={{
          transformStyle: 'preserve-3d',
          boxShadow: `${cfg.shadowDepth} ${ringPrimary}${outerShadowAlpha}, 0 0 ${
            size === 'lg' ? '26px' : '12px'
          } ${ringLight}55`,
          transition: 'box-shadow 900ms ease-in-out',
        }}
      >
        {/* Rotating Neon Conic Rim Ring */}
        <span
          className="pointer-events-none absolute inset-0 rounded-full overflow-hidden"
          aria-hidden="true"
        >
          <span
            className="absolute -inset-[25%] animate-crystal-rim"
            style={{
              background: isDanger
                ? 'conic-gradient(from 0deg, #EF4444, #FB923C, #7F1D1D, #F87171, #EF4444)'
                : `conic-gradient(from 0deg, ${ringLight}, ${ringPrimary}, rgba(15,23,42,0.55), ${ringLight}, ${ringPrimary})`,
              animationDuration: rimSpinDuration,
            }}
          />
        </span>

        {/* Solid Crystal Sphere Inner Shell */}
        <div
          className={`relative w-full h-full rounded-full overflow-hidden bg-[#070B16] ${cfg.rimBorder}`}
          style={{
            borderColor: isDanger ? 'rgba(253,186,116,0.75)' : 'rgba(255,255,255,0.42)',
          }}
        >
          {/* Sculpted Parallax Photo */}
          {!imgFailed ? (
            <img
              ref={photoRef}
              src={src}
              alt={alt}
              referrerPolicy="no-referrer"
              onError={() => {
                setImgFailed(true);
                onError?.();
              }}
              className="w-full h-full object-cover will-change-transform select-none pointer-events-none"
              style={{
                transform: 'scale(1.14)',
                filter: 'contrast(1.07) saturate(1.12)',
              }}
              draggable={false}
            />
          ) : (
            <div className="w-full h-full bg-gradient-to-br from-slate-800 to-slate-950" />
          )}

          {/* Spherical lens curvature edge vignette (gives deep sculpted volume) */}
          <span
            className="pointer-events-none absolute inset-0 rounded-full"
            style={{
              background:
                'radial-gradient(circle at 46% 42%, transparent 46%, rgba(2, 6, 23, 0.34) 76%, rgba(2, 6, 23, 0.82) 100%)',
            }}
            aria-hidden="true"
          />

          {/* Deep Inner Crystal Shadows + Colored Caustic Rim Bounce */}
          <span
            className="pointer-events-none absolute inset-0 rounded-full"
            style={{
              boxShadow:
                size === 'lg'
                  ? `inset 0 18px 34px -10px rgba(255, 255, 255, 0.42), inset 0 -28px 46px -8px rgba(2, 6, 23, 0.92), inset -18px -6px 32px -12px rgba(2, 6, 23, 0.65), inset 0 0 26px ${ringPrimary}66`
                  : `inset 0 8px 14px -6px rgba(255, 255, 255, 0.45), inset 0 -10px 18px -4px rgba(2, 6, 23, 0.9), inset 0 0 12px ${ringPrimary}66`,
              transition: 'box-shadow 900ms ease-in-out',
            }}
            aria-hidden="true"
          />

          {/* Subtle Lower Caustic Glass Refraction Crescent */}
          <span
            className="pointer-events-none absolute inset-x-[18%] bottom-[4%] h-[22%] rounded-full"
            style={{
              background: `radial-gradient(ellipse at 50% 88%, ${ringLight}66 0%, ${ringPrimary}1f 52%, transparent 80%)`,
              filter: size === 'xs' ? 'blur(2px)' : 'blur(4px)',
            }}
            aria-hidden="true"
          />

          {/* Primary Curved Glass Specular Highlight (sweeps opposite tilt angle) */}
          <span
            ref={specularRef}
            className={`pointer-events-none absolute rounded-full ${cfg.specularTop}`}
            style={{
              background:
                'linear-gradient(165deg, rgba(255,255,255,0.68) 0%, rgba(255,255,255,0.24) 48%, rgba(255,255,255,0) 82%)',
              transform: 'rotate(-24deg)',
              filter: size === 'xs' ? 'blur(0.4px)' : 'blur(1px)',
            }}
            aria-hidden="true"
          />

          {/* Crisp Crystal Pinpoint Gleam */}
          <span
            className={`pointer-events-none absolute rounded-full bg-white/85 ${cfg.causticSize}`}
            style={{
              transform: 'rotate(-26deg)',
              filter: size === 'xs' ? 'blur(0.3px)' : 'blur(0.8px)',
            }}
            aria-hidden="true"
          />

          {/* Fine Internal Glass Rim Edge */}
          <span
            className="pointer-events-none absolute inset-[3px] rounded-full border border-white/18"
            aria-hidden="true"
          />

          {overlay}
        </div>
      </div>
    </div>
  );
}
