import { FormEvent, useCallback, useEffect, useRef, useState } from 'react';
import { ArrowUp, Camera, Check, Settings, ShieldAlert, X, Zap } from 'lucide-react';
import {
  INITIAL_CONTEXT,
  INITIAL_DEVICE_STATE,
  processUtteranceAsync,
} from './engine/HumanIntentEngine';
import { pickResponse } from './engine/responses';
import {
  humanPause,
  RecognitionSession,
  speakArabic,
  startListening,
  stopSpeaking,
} from './services/speechController';
import {
  AmriSettings,
  AvatarMood,
  BlockedThreatInfo,
  ConversationContext,
  DeviceState,
  OrbState,
  QuickNote,
  RoutineType,
} from './types/amri';
import { AmriAppIcon } from './components/AmriAppIcon';
import { AppInfoSheet } from './components/AppInfoSheet';
import { DeviceStatusBar } from './components/DeviceStatusBar';
import { QuickRoutinesSheet } from './components/QuickRoutinesSheet';
import { SettingsSheet } from './components/SettingsSheet';
import { FloatingMiniAvatar, getStateLabel, VoiceOrb } from './components/VoiceOrb';

const SETTINGS_STORAGE_KEY = 'amri_local_settings_v1';
const NOTES_STORAGE_KEY = 'amri_local_notes_v1';
const CLIPBOARD_STORAGE_KEY = 'amri_local_clipboard_v1';

interface BatteryManagerLike {
  level: number;
  charging: boolean;
  addEventListener: (type: string, listener: () => void) => void;
  removeEventListener: (type: string, listener: () => void) => void;
}

function loadSavedNotes(): QuickNote[] {
  try {
    const raw = window.localStorage.getItem(NOTES_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed
      .filter(
        (n): n is QuickNote =>
          n &&
          typeof n.id === 'string' &&
          typeof n.text === 'string' &&
          typeof n.createdAt === 'number'
      )
      .slice(0, 30);
  } catch {
    return [];
  }
}

function loadSavedClipboard(): string | null {
  try {
    const raw = window.localStorage.getItem(CLIPBOARD_STORAGE_KEY);
    return raw && raw.length > 0 ? raw : null;
  } catch {
    return null;
  }
}

function checkIsLateNight(): boolean {
  const h = new Date().getHours();
  return h >= 22 || h < 5;
}

const DEFAULT_SETTINGS: AmriSettings = {
  langMode: 'auto',
  voiceEnabled: true,
  voiceRate: 1.0,
  recognitionLang: 'ar-PS',
  avatarEnabled: false,
  avatarStyle: 'robot',
  avatarCustomImage: null,
  avatarSize: 'medium',
  avatarAutoShow: true,
  avatarSide: 'right',
  companionCaringEnabled: true,
  moveDurationMs: 480,
};

function loadSettings(): AmriSettings {
  try {
    const raw = window.localStorage.getItem(SETTINGS_STORAGE_KEY);
    if (!raw) return DEFAULT_SETTINGS;
    const parsed = JSON.parse(raw) as Partial<AmriSettings>;
    const langMode =
      parsed.langMode === 'auto' || parsed.langMode === 'en' || parsed.langMode === 'other'
        ? parsed.langMode
        : DEFAULT_SETTINGS.langMode;
    const avatarStyle =
      parsed.avatarStyle === 'robot' ||
      parsed.avatarStyle === 'orb' ||
      parsed.avatarStyle === 'wave' ||
      parsed.avatarStyle === 'core' ||
      parsed.avatarStyle === 'custom'
        ? parsed.avatarStyle
        : DEFAULT_SETTINGS.avatarStyle;
    const avatarSize =
      parsed.avatarSize === 'small' ||
      parsed.avatarSize === 'medium' ||
      parsed.avatarSize === 'large'
        ? parsed.avatarSize
        : DEFAULT_SETTINGS.avatarSize;
    const avatarSide =
      parsed.avatarSide === 'right' || parsed.avatarSide === 'left'
        ? parsed.avatarSide
        : DEFAULT_SETTINGS.avatarSide;
    return {
      langMode,
      voiceEnabled:
        typeof parsed.voiceEnabled === 'boolean'
          ? parsed.voiceEnabled
          : DEFAULT_SETTINGS.voiceEnabled,
      voiceRate:
        typeof parsed.voiceRate === 'number' && parsed.voiceRate >= 0.85 && parsed.voiceRate <= 1.25
          ? parsed.voiceRate
          : DEFAULT_SETTINGS.voiceRate,
      recognitionLang:
        typeof parsed.recognitionLang === 'string' && parsed.recognitionLang.startsWith('ar')
          ? parsed.recognitionLang === 'ar-JO'
            ? 'ar-PS'
            : parsed.recognitionLang
          : DEFAULT_SETTINGS.recognitionLang,
      avatarEnabled:
        typeof parsed.avatarEnabled === 'boolean'
          ? parsed.avatarEnabled
          : DEFAULT_SETTINGS.avatarEnabled,
      avatarStyle,
      avatarCustomImage:
        typeof parsed.avatarCustomImage === 'string' &&
        parsed.avatarCustomImage.startsWith('data:image/')
          ? parsed.avatarCustomImage
          : null,
      avatarSize,
      avatarAutoShow:
        typeof parsed.avatarAutoShow === 'boolean'
          ? parsed.avatarAutoShow
          : DEFAULT_SETTINGS.avatarAutoShow,
      avatarSide,
      companionCaringEnabled:
        typeof parsed.companionCaringEnabled === 'boolean'
          ? parsed.companionCaringEnabled
          : DEFAULT_SETTINGS.companionCaringEnabled,
      moveDurationMs:
        typeof parsed.moveDurationMs === 'number' &&
        parsed.moveDurationMs >= 150 &&
        parsed.moveDurationMs <= 1200
          ? parsed.moveDurationMs
          : DEFAULT_SETTINGS.moveDurationMs,
    };
  } catch {
    return DEFAULT_SETTINGS;
  }
}

const SHY_LINES = [
  'إيه ده، فاجأتني!',
  'هيي، خلّيتني أخجل!',
  'والله ما لقطتها منيح، عيدلي إياها!',
];
const CARING_LINES = [
  'لسّا هنا؟ اشتقت أسمع صوتك!',
  'لا تنسى تشرب ميّه!',
  'ريّح عيونك شوي، أنا حارسلك.',
];
const HAPPY_LINES = [
  'تم يا صاحبي!',
  'أمرك، جاهز لأي شيء ثاني!',
];

export default function App() {
  const [orbState, setOrbState] = useState<OrbState>('idle');
  const [avatarMood, setAvatarMood] = useState<AvatarMood>('NORMAL');
  const [moodBubble, setMoodBubble] = useState<string>('');
  const [settings, setSettings] = useState<AmriSettings>(() => loadSettings());
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [routinesOpen, setRoutinesOpen] = useState(false);
  const [activeThreatAlert, setActiveThreatAlert] = useState<BlockedThreatInfo | null>(null);
  const [inspectedThreat, setInspectedThreat] = useState<BlockedThreatInfo | null>(null);
  const [packageStatuses, setPackageStatuses] = useState<Record<string, 'stopped' | 'uninstalled'>>({});
  const [screenshotFlash, setScreenshotFlash] = useState(false);
  const [isLateNight, setIsLateNight] = useState<boolean>(() => checkIsLateNight());
  const [pomodoroText, setPomodoroText] = useState<string | null>(null);
  const [isOnline, setIsOnline] = useState<boolean>(
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );

  const [deviceState, setDeviceState] = useState<DeviceState>(() => ({
    ...INITIAL_DEVICE_STATE,
    notes: loadSavedNotes(),
    lastClipboard: loadSavedClipboard(),
  }));
  const [context, setContext] = useState<ConversationContext>(INITIAL_CONTEXT);

  const [heardText, setHeardText] = useState<string>('');
  const [replyText, setReplyText] = useState<string>('اضغط على الدائرة واحكي معي عادي.');
  const [draftInput, setDraftInput] = useState<string>('');
  const [speechTick, setSpeechTick] = useState<number>(0);
  const [userVoiceTick, setUserVoiceTick] = useState<number>(0);

  const recognitionRef = useRef<RecognitionSession | null>(null);
  const moodTimerRef = useRef<number>(0);
  const lowBatteryNotifiedRef = useRef<boolean>(false);
  const deviceRef = useRef<DeviceState>(deviceState);
  const contextRef = useRef<ConversationContext>(context);
  const settingsRef = useRef<AmriSettings>(settings);
  const turnTokenRef = useRef<number>(0);

  const orbStateRef = useRef<OrbState>(orbState);
  const settingsOpenRef = useRef<boolean>(settingsOpen);
  const routinesOpenRef = useRef<boolean>(routinesOpen);
  const avatarMoodRef = useRef<AvatarMood>(avatarMood);
  const lastMoodChangeRef = useRef<number>(Date.now());

  deviceRef.current = deviceState;
  contextRef.current = context;
  settingsRef.current = settings;
  orbStateRef.current = orbState;
  settingsOpenRef.current = settingsOpen;
  routinesOpenRef.current = routinesOpen;
  avatarMoodRef.current = avatarMood;

  // Persist user preferences, quick notes, and local clipboard fallback
  useEffect(() => {
    try {
      window.localStorage.setItem(SETTINGS_STORAGE_KEY, JSON.stringify(settings));
    } catch {
      // ignore storage errors
    }
  }, [settings]);

  useEffect(() => {
    try {
      window.localStorage.setItem(NOTES_STORAGE_KEY, JSON.stringify(deviceState.notes));
    } catch {
      // ignore storage errors
    }
  }, [deviceState.notes]);

  useEffect(() => {
    try {
      if (deviceState.lastClipboard) {
        window.localStorage.setItem(CLIPBOARD_STORAGE_KEY, deviceState.lastClipboard);
      } else {
        window.localStorage.removeItem(CLIPBOARD_STORAGE_KEY);
      }
    } catch {
      // ignore storage errors
    }
  }, [deviceState.lastClipboard]);

  // Track real browser connectivity for the Hybrid Voice System status display
  useEffect(() => {
    const handleOnline = () => setIsOnline(true);
    const handleOffline = () => setIsOnline(false);
    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);
    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
    };
  }, []);

  // Refresh late-night calm context periodically
  useEffect(() => {
    const id = window.setInterval(() => {
      setIsLateNight(checkIsLateNight());
    }, 60_000);
    return () => window.clearInterval(id);
  }, []);

  // Read real device battery level when browser supports Battery Status API
  useEffect(() => {
    const nav = navigator as Navigator & { getBattery?: () => Promise<BatteryManagerLike> };
    if (typeof nav.getBattery !== 'function') return;
    let battery: BatteryManagerLike | null = null;
    let active = true;

    const updateBattery = () => {
      if (!active || !battery) return;
      const pct = Math.max(1, Math.min(100, Math.round(battery.level * 100)));
      setDeviceState((prev) => (prev.batteryLevel === pct ? prev : { ...prev, batteryLevel: pct }));
    };

    nav
      .getBattery()
      .then((b) => {
        if (!active) return;
        battery = b;
        updateBattery();
        b.addEventListener('levelchange', updateBattery);
        b.addEventListener('chargingchange', updateBattery);
      })
      .catch(() => {
        // graceful fallback to default simulated battery level
      });

    return () => {
      active = false;
      if (battery) {
        battery.removeEventListener('levelchange', updateBattery);
        battery.removeEventListener('chargingchange', updateBattery);
      }
    };
  }, []);

  const triggerMood = useCallback((mood: AvatarMood, durationMs = 14000, bubble = '') => {
    window.clearTimeout(moodTimerRef.current);
    lastMoodChangeRef.current = Date.now();
    setAvatarMood(mood);
    if (bubble) setMoodBubble(bubble);
    else if (mood === 'NORMAL') setMoodBubble('');
    if (mood !== 'NORMAL') {
      moodTimerRef.current = window.setTimeout(() => {
        lastMoodChangeRef.current = Date.now();
        setAvatarMood('NORMAL');
        setMoodBubble('');
      }, durationMs);
    }
  }, []);

  // Proactive Battery Awareness: smoothly ease into SAD (< 15%) or ANGRY (< 8%) once per low transition
  useEffect(() => {
    const pct = deviceState.batteryLevel;
    if (pct < 15 && !lowBatteryNotifiedRef.current) {
      lowBatteryNotifiedRef.current = true;
      const mood: AvatarMood = pct < 8 ? 'ANGRY' : 'SAD';
      const line = pickResponse('battery_low', { pct }, settingsRef.current.recognitionLang);
      triggerMood(mood, 14000, line);
    } else if (pct >= 20 && lowBatteryNotifiedRef.current) {
      lowBatteryNotifiedRef.current = false;
    }
  }, [deviceState.batteryLevel, triggerMood]);

  // Live Pomodoro countdown timer for Study/Work Routine
  useEffect(() => {
    if (!deviceState.pomodoroEndsAt) {
      setPomodoroText(null);
      return;
    }
    const updateTimer = () => {
      const end = deviceRef.current.pomodoroEndsAt;
      if (!end) {
        setPomodoroText(null);
        return;
      }
      const remaining = Math.max(0, end - Date.now());
      if (remaining === 0) {
        setPomodoroText(null);
        setDeviceState((prev) => ({
          ...prev,
          pomodoroEndsAt: null,
          activeRoutine: prev.activeRoutine === 'study' ? null : prev.activeRoutine,
          dndOn: prev.activeRoutine === 'study' ? false : prev.dndOn,
        }));
        const msg = 'يعطيك العافية! خلصت جلسة التركيز (25 دقيقة)، خذ استراحة خفيفة.';
        setReplyText(msg);
        triggerMood('HAPPY', 14000, msg);
        return;
      }
      const totalSec = Math.ceil(remaining / 1000);
      const mm = String(Math.floor(totalSec / 60)).padStart(2, '0');
      const ss = String(totalSec % 60).padStart(2, '0');
      setPomodoroText(`${mm}:${ss}`);
    };
    updateTimer();
    const id = window.setInterval(updateTimer, 1000);
    return () => window.clearInterval(id);
  }, [deviceState.pomodoroEndsAt, triggerMood]);

  // Calm Autonomous Mood AI: stays stable for 14–24s minimum before gently easing to another idle mood
  useEffect(() => {
    let timer = 0;
    const PLAYFUL_LINES = [
      'أهلاً! حاسس إني نشيط اليوم، آمرني!',
      'شو رأيك نحكي شوي أو نخلّص شغلة؟',
    ];
    const LATE_NIGHT_LINES = [
      'الجو هادي بالليل، ريّح عيونك شوي لو سهرت.',
      'أنا معك بهدوء لو احتجت أي شيء قبل النوم.',
    ];
    const scheduleNext = () => {
      const waitMs = 14000 + Math.random() * 10000; // 14s–24s calm cooldown
      timer = window.setTimeout(() => {
        const elapsed = Date.now() - lastMoodChangeRef.current;
        if (
          orbStateRef.current === 'idle' &&
          !settingsOpenRef.current &&
          !routinesOpenRef.current &&
          avatarMoodRef.current === 'NORMAL' &&
          elapsed >= 12000
        ) {
          if (checkIsLateNight()) {
            const line = settingsRef.current.companionCaringEnabled
              ? LATE_NIGHT_LINES[Math.floor(Math.random() * LATE_NIGHT_LINES.length)]
              : '';
            triggerMood('CARING', 14000, line);
          } else {
            const roll = Math.random();
            if (roll < 0.36) {
              const line = settingsRef.current.companionCaringEnabled
                ? CARING_LINES[Math.floor(Math.random() * CARING_LINES.length)]
                : '';
              triggerMood('CARING', 14000, line);
            } else if (roll < 0.70) {
              const line = settingsRef.current.companionCaringEnabled
                ? PLAYFUL_LINES[Math.floor(Math.random() * PLAYFUL_LINES.length)]
                : '';
              triggerMood('PLAYFUL', 14000, line);
            } else {
              triggerMood('HAPPY', 13000, '');
            }
          }
        }
        scheduleNext();
      }, waitMs);
    };
    scheduleNext();
    return () => window.clearTimeout(timer);
  }, [triggerMood]);

  // Warm up browser Arabic voices list
  useEffect(() => {
    if (typeof window === 'undefined' || !('speechSynthesis' in window)) return;
    const warmVoices = () => {
      window.speechSynthesis.getVoices();
    };
    warmVoices();
    window.speechSynthesis.addEventListener?.('voiceschanged', warmVoices);
    return () => {
      window.speechSynthesis.removeEventListener?.('voiceschanged', warmVoices);
      window.clearTimeout(moodTimerRef.current);
      recognitionRef.current?.abort();
      stopSpeaking();
    };
  }, []);

  const deliverReply = useCallback(
    async (text: string, token: number) => {
      // Natural human pause (180–250ms) so responses never feel abrupt or robotic
      await humanPause(180, 250);
      if (turnTokenRef.current !== token) return;

      setReplyText(text);

      if (settingsRef.current.voiceEnabled) {
        setOrbState('speaking');
        speakArabic({
          text,
          rate: settingsRef.current.voiceRate,
          lang:
            settingsRef.current.langMode === 'en'
              ? 'en-US'
              : settingsRef.current.recognitionLang,
          onStart: () => {
            if (turnTokenRef.current === token) {
              setOrbState('speaking');
            }
          },
          onBoundary: () => {
            if (turnTokenRef.current === token) {
              setSpeechTick((n) => n + 1);
            }
          },
          onEnd: () => {
            if (turnTokenRef.current === token) {
              setOrbState('idle');
            }
          },
          onError: () => {
            if (turnTokenRef.current === token) {
              setOrbState('idle');
            }
          },
        });
      } else {
        // Brief calm visual speaking pulse when voice output is muted in settings
        setOrbState('speaking');
        const holdMs = Math.max(1100, Math.min(2800, text.length * 42));
        window.setTimeout(() => {
          if (turnTokenRef.current === token) {
            setOrbState('idle');
          }
        }, holdMs);
      }
    },
    []
  );

  const handleUserUtterance = useCallback(
    async (rawText: string) => {
      const cleaned = rawText.trim();
      if (!cleaned) {
        setOrbState('idle');
        return;
      }

      const token = ++turnTokenRef.current;
      stopSpeaking();
      setHeardText(cleaned);
      setOrbState('thinking');

      const result = await processUtteranceAsync(
        cleaned,
        deviceRef.current,
        contextRef.current,
        settingsRef.current
      );
      if (turnTokenRef.current !== token) return;

      setDeviceState(result.nextDeviceState);
      setContext(result.nextContext);

      if (result.openSettings) {
        setSettingsOpen(true);
      }

      if (result.openRoutines) {
        setRoutinesOpen(true);
      }

      // Execute Accessibility Screen Actions inside the Web Preview
      let finalReply = result.reply;
      if (result.screenAction === 'scroll_down') {
        window.scrollBy({ top: Math.round(window.innerHeight * 0.55), behavior: 'smooth' });
      } else if (result.screenAction === 'scroll_up') {
        window.scrollBy({ top: -Math.round(window.innerHeight * 0.55), behavior: 'smooth' });
      } else if (result.screenAction === 'back') {
        if (settingsOpenRef.current) setSettingsOpen(false);
        else if (routinesOpenRef.current) setRoutinesOpen(false);
        else if (result.nextDeviceState.cameraOpen) {
          setDeviceState((prev) => ({ ...prev, cameraOpen: false }));
        }
      } else if (result.screenAction === 'home') {
        setSettingsOpen(false);
        setRoutinesOpen(false);
        setDeviceState((prev) => ({ ...prev, cameraOpen: false }));
        window.scrollTo({ top: 0, behavior: 'smooth' });
      } else if (result.screenAction === 'screenshot') {
        setScreenshotFlash(true);
        window.setTimeout(() => setScreenshotFlash(false), 240);
      } else if (result.screenAction === 'read_screen') {
        const d = result.nextDeviceState;
        const routineLabel =
          d.activeRoutine === 'sleep'
            ? 'وضع النوم'
            : d.activeRoutine === 'study'
              ? 'وضع الدراسة'
              : d.activeRoutine === 'saver'
                ? 'وضع التوفير'
                : 'الوضع العادي';
        finalReply = `على الشاشة حالياً: ${routineLabel}، الصوت ${d.isMuted ? 'صامت' : `${d.volume}%`}، البطارية ${d.batteryLevel}%، وعندك ${d.notes.length} ملاحظات محفوظة.`;
      }

      // Handle Clipboard read/write safely (fallback to localStorage when iframe blocks Clipboard API)
      if (result.clipboardRequest === 'write' && result.clipboardText) {
        try {
          await navigator.clipboard?.writeText(result.clipboardText);
        } catch {
          // already saved inside deviceState.lastClipboard & localStorage
        }
      } else if (result.clipboardRequest === 'read') {
        try {
          const text = await navigator.clipboard?.readText();
          if (text && text.trim()) {
            const trimmed = text.trim();
            setDeviceState((prev) => ({ ...prev, lastClipboard: trimmed }));
            finalReply = `محتوى الحافظة هو: «${trimmed}».`;
          } else if (!result.nextDeviceState.lastClipboard) {
            finalReply = 'الحافظة فاضية حالياً. فيك تقولي: «احفظ بالحافظة كذا».';
          }
        } catch {
          if (!result.nextDeviceState.lastClipboard) {
            finalReply = 'المتصفح منع قراءة الحافظة مباشرة، بس فيك تحفظ نص محلياً بقول: «احفظ بالحافظة كذا».';
          }
        }
      }

      if (result.blockedThreat) {
        setActiveThreatAlert(result.blockedThreat);
        triggerMood('ANGRY', 12000, '');
      } else if (result.isRefusal) {
        setActiveThreatAlert(null);
        triggerMood(
          result.mood ?? 'SAD',
          result.mood === 'ANGRY' ? 8500 : 9500,
          ''
        );
      } else if (result.intent === 'not_understood') {
        setActiveThreatAlert(null);
        // Gentle SHY step-back recoil & blush instead of harsh error
        triggerMood('SHY', 6500, '');
      } else if (result.intent === 'battery_low') {
        setActiveThreatAlert(null);
        triggerMood(
          result.mood ?? (result.nextDeviceState.batteryLevel < 8 ? 'ANGRY' : 'SAD'),
          10000,
          finalReply
        );
      } else if (result.requiresConfirmation) {
        setActiveThreatAlert(null);
        triggerMood(result.mood ?? 'CARING', 9000, '');
      } else {
        setActiveThreatAlert(null);
        const nextMood = result.mood ?? 'HAPPY';
        const showBubble = nextMood === 'HAPPY' && !['good_morning', 'how_are_you', 'thanks', 'open_youtube', 'open_whatsapp'].includes(result.intent);
        triggerMood(
          nextMood,
          nextMood === 'PLAYFUL' || nextMood === 'CARING' || nextMood === 'SHY' ? 8500 : 6500,
          showBubble ? HAPPY_LINES[Math.floor(Math.random() * HAPPY_LINES.length)] : ''
        );
      }

      await deliverReply(finalReply, token);
    },
    [deliverReply, triggerMood]
  );

  const handleOpenAppInfo = useCallback(() => {
    if (!activeThreatAlert) return;
    setInspectedThreat(activeThreatAlert);
  }, [activeThreatAlert]);

  const handleDismissThreatAlert = useCallback(() => {
    setActiveThreatAlert(null);
  }, []);

  const handleForceStopThreat = useCallback(
    (threat: BlockedThreatInfo) => {
      setPackageStatuses((prev) => ({
        ...prev,
        [threat.packageName]: 'stopped',
      }));
      const msg = `تمام، أوقفت «${threat.appLabel}» مؤقتاً. لو بدك أمان كامل احذفه من زر الحذف.`;
      setReplyText(msg);
      triggerMood('CARING', 8000, '');
    },
    [triggerMood]
  );

  const handleUninstallThreat = useCallback(
    (threat: BlockedThreatInfo) => {
      setPackageStatuses((prev) => ({
        ...prev,
        [threat.packageName]: 'uninstalled',
      }));
      setActiveThreatAlert(null);
      const msg = `تمام التمام! تمت محاكاة حذف «${threat.appLabel}» بالكامل، هيك جهازك بأمان.`;
      setReplyText(msg);
      triggerMood('HAPPY', 8000, 'انجزناها، أمانك أولوية!');
    },
    [triggerMood]
  );

  const handleToggleMute = useCallback(() => {
    setDeviceState((prev) => {
      const nextMuted = !prev.isMuted;
      const msg = nextMuted ? 'أبشر، كتمت الصوت بسرعة.' : `رجّعتلك الصوت (${prev.volume}%).`;
      setReplyText(msg);
      triggerMood(nextMuted ? 'CARING' : 'HAPPY', 6000, msg);
      return {
        ...prev,
        isMuted: nextMuted,
        previousVolume: nextMuted ? prev.volume || 50 : prev.previousVolume,
      };
    });
  }, [triggerMood]);

  const handleActivateRoutine = useCallback(
    (routine: RoutineType | 'off') => {
      const cmd =
        routine === 'sleep'
          ? 'وضع النوم'
          : routine === 'study'
            ? 'وضع الدراسة'
            : routine === 'saver'
              ? 'وضع التوفير'
              : 'الغ الوضع';
      void handleUserUtterance(cmd);
    },
    [handleUserUtterance]
  );

  const handleAddNote = useCallback(
    (text: string) => {
      const note: QuickNote = {
        id: `n-${Date.now()}-${Math.floor(Math.random() * 1000)}`,
        text,
        createdAt: Date.now(),
      };
      setDeviceState((prev) => ({
        ...prev,
        notes: [note, ...prev.notes].slice(0, 30),
      }));
      triggerMood('HAPPY', 6000, `سجّلتلك: «${text}»`);
    },
    [triggerMood]
  );

  const handleDeleteNote = useCallback((id: string) => {
    setDeviceState((prev) => ({
      ...prev,
      notes: prev.notes.filter((n) => n.id !== id),
    }));
  }, []);

  const handleClearNotes = useCallback(() => {
    setDeviceState((prev) => ({ ...prev, notes: [] }));
    triggerMood('CARING', 5000, 'مسحتلك جميع الملاحظات.');
  }, [triggerMood]);

  const handleToggleTestLowBattery = useCallback(() => {
    setDeviceState((prev) => ({
      ...prev,
      batteryLevel: prev.batteryLevel < 15 ? 85 : 10,
    }));
  }, []);

  const handleMicPress = useCallback(() => {
    // If currently listening, stop softly
    if (orbState === 'listening') {
      recognitionRef.current?.stop();
      recognitionRef.current = null;
      setOrbState('idle');
      return;
    }

    // If currently speaking, interrupt warmly and listen immediately
    if (orbState === 'speaking') {
      turnTokenRef.current += 1;
      stopSpeaking();
      setOrbState('idle');
    }

    if (orbState === 'thinking') {
      return;
    }

    turnTokenRef.current += 1;
    const token = turnTokenRef.current;
    let receivedFinal = false;

    const session = startListening({
      lang:
        settingsRef.current.langMode === 'en'
          ? 'en-US'
          : settingsRef.current.recognitionLang,
      onStart: () => {
        if (turnTokenRef.current === token) {
          setHeardText('');
          setOrbState('listening');
        }
      },
      onInterim: (text) => {
        if (turnTokenRef.current === token) {
          setHeardText(text);
          setUserVoiceTick((n) => n + 1);
        }
      },
      onFinal: (finalText) => {
        if (turnTokenRef.current === token) {
          receivedFinal = true;
          recognitionRef.current = null;
          void handleUserUtterance(finalText);
        }
      },
      onPermissionDenied: () => {
        if (turnTokenRef.current === token) {
          receivedFinal = true;
          recognitionRef.current = null;
          setHeardText('');
          const msg = pickResponse('mic_denied');
          setReplyText(msg);
          setOrbState('idle');
        }
      },
      onNoSpeech: () => {
        if (turnTokenRef.current === token && !receivedFinal) {
          receivedFinal = true;
          recognitionRef.current = null;
          const msg = pickResponse('mic_no_speech');
          setReplyText(msg);
          setOrbState('idle');
        }
      },
      onUnsupported: () => {
        if (turnTokenRef.current === token) {
          receivedFinal = true;
          recognitionRef.current = null;
          const msg = pickResponse('mic_unsupported');
          setReplyText(msg);
          setOrbState('idle');
        }
      },
      onError: () => {
        if (turnTokenRef.current === token && !receivedFinal) {
          receivedFinal = true;
          recognitionRef.current = null;
          setReplyText(pickResponse('not_understood'));
          triggerMood('SHY', 6500, SHY_LINES[Math.floor(Math.random() * SHY_LINES.length)]);
          setOrbState('idle');
        }
      },
      onEnd: () => {
        if (turnTokenRef.current === token && !receivedFinal) {
          recognitionRef.current = null;
          setOrbState('idle');
        }
      },
    });

    recognitionRef.current = session;
  }, [handleUserUtterance, orbState, triggerMood]);

  const handleTextSubmit = (e: FormEvent) => {
    e.preventDefault();
    const text = draftInput.trim();
    if (!text) return;
    setDraftInput('');
    if (orbState === 'listening') {
      recognitionRef.current?.abort();
      recognitionRef.current = null;
    }
    void handleUserUtterance(text);
  };

  const handleResetSession = () => {
    turnTokenRef.current += 1;
    recognitionRef.current?.abort();
    recognitionRef.current = null;
    stopSpeaking();
    setDeviceState((prev) => ({
      ...INITIAL_DEVICE_STATE,
      batteryLevel: prev.batteryLevel,
    }));
    setContext(INITIAL_CONTEXT);
    setHeardText('');
    setReplyText('رجعنا من جديد، آمرني.');
    setOrbState('idle');
    setSettingsOpen(false);
    setRoutinesOpen(false);
    setActiveThreatAlert(null);
    setInspectedThreat(null);
    setPackageStatuses({});
  };

  const handleCloseCamera = () => {
    setDeviceState((prev) => ({ ...prev, cameraOpen: false }));
  };

  return (
    <div className="relative min-h-screen w-full flex flex-col justify-between bg-[#070A12] text-[#EDF2F7] overflow-hidden">
      {/* Subtle atmospheric flashlight glow when user says "ولّع الضو" */}
      <div
        className="pointer-events-none fixed inset-x-0 top-0 h-[55vh] transition-opacity duration-700"
        style={{
          opacity: deviceState.flashlightOn ? 1 : 0,
          background:
            'radial-gradient(ellipse 68% 58% at 50% -8%, rgba(254, 243, 199, 0.22) 0%, rgba(251, 191, 36, 0.08) 42%, transparent 76%)',
        }}
        aria-hidden="true"
      />

      {/* Subtle brightness dimming veil driven by smart routines */}
      <div
        className="pointer-events-none fixed inset-0 z-30 bg-black transition-opacity duration-700"
        style={{
          opacity: Math.max(0, Math.min(0.5, (100 - deviceState.brightness) * 0.0055)),
        }}
        aria-hidden="true"
      />

      {/* Brief screenshot camera flash feedback */}
      <div
        className={`pointer-events-none fixed inset-0 z-50 bg-white transition-opacity duration-200 ${
          screenshotFlash ? 'opacity-80' : 'opacity-0'
        }`}
        aria-hidden="true"
      />

      {/* Quiet radial depth vignette (softens subtly late at night) */}
      <div
        className="pointer-events-none fixed inset-0 transition-opacity duration-1000"
        style={{
          background: isLateNight
            ? 'radial-gradient(circle at 50% 44%, rgba(15, 23, 42, 0.34) 0%, rgba(5, 8, 16, 0) 64%)'
            : 'radial-gradient(circle at 50% 44%, rgba(30, 41, 59, 0.26) 0%, rgba(7, 10, 18, 0) 64%)',
        }}
        aria-hidden="true"
      />

      {/* Minimal Top Bar */}
      <header className="relative z-20 flex items-center justify-between w-full max-w-5xl mx-auto px-5 sm:px-8 pt-5 pb-3">
        <div className="flex items-center gap-2.5 whitespace-nowrap shrink-0">
          <AmriAppIcon size={28} className="shrink-0 rounded-lg" />
          <span
            dir="ltr"
            className="font-display text-lg font-medium tracking-tight text-slate-100"
          >
            Amri <span className="text-slate-600 mx-1 font-light">|</span>{' '}
            <span className="font-display">أَمْرِي</span>
          </span>
        </div>

        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={() => setRoutinesOpen(true)}
            aria-label="الأوضاع الذكية والملاحظات السريعة"
            className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-full text-slate-400 hover:text-sky-300 hover:bg-white/[0.06] transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
          >
            <Zap className="w-5 h-5 stroke-[1.75]" />
          </button>
          <button
            type="button"
            onClick={() => setSettingsOpen(true)}
            aria-label="فتح الإعدادات"
            className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-full text-slate-400 hover:text-white hover:bg-white/[0.06] transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
          >
            <Settings className="w-5 h-5 stroke-[1.75]" />
          </button>
        </div>
      </header>

      {/* Main Calm Centered Voice Stage */}
      <main className="relative z-10 flex-1 flex flex-col items-center justify-center w-full max-w-2xl mx-auto px-5 py-6 text-center">
        {moodBubble && (
          <div
            className="mb-3 px-4 py-2 rounded-2xl bg-[#0E1428]/95 border border-white/15 text-xs sm:text-sm text-slate-100 shadow-lg animate-soft-fade-in"
            role="status"
          >
            {moodBubble}
          </div>
        )}

        <VoiceOrb
          state={orbState}
          mood={avatarMood}
          styleVariant={settings.avatarStyle}
          sizeVariant={settings.avatarSize}
          customImage={settings.avatarCustomImage}
          speechTick={speechTick}
          userVoiceTick={userVoiceTick}
          securityAlert={Boolean(activeThreatAlert)}
          onPress={handleMicPress}
        />

        {/* Quiet unboxed status line */}
        <p
          className={`mt-6 text-xs font-medium tracking-wide transition-colors duration-300 ${
            orbState === 'listening'
              ? 'text-emerald-300'
              : orbState === 'thinking'
                ? 'text-amber-300'
                : orbState === 'speaking'
                  ? 'text-violet-300'
                  : 'text-slate-400'
          }`}
          aria-live="polite"
        >
          {getStateLabel(orbState)}
        </p>

        {/* Minimal dialogue lines: what was heard & Amri's warm reply */}
        <div className="mt-5 w-full max-w-lg min-h-[96px] flex flex-col items-center justify-start gap-2.5">
          {heardText ? (
            <p
              key={`heard-${heardText}`}
              className="text-sm text-slate-400 leading-relaxed animate-soft-fade-in"
            >
              «{heardText}»
            </p>
          ) : (
            <p className="text-xs text-slate-500 h-5" aria-hidden="true">
              {' '}
            </p>
          )}

          <p
            key={`reply-${replyText}`}
            className="text-lg sm:text-[21px] font-normal text-slate-100 leading-relaxed max-w-[38ch] animate-soft-fade-in"
            style={{ textWrap: 'balance' }}
            aria-live="polite"
          >
            {replyText}
          </p>

          {/* One-Tap Guidance card shown ONLY after a confirmed malicious app block */}
          {activeThreatAlert && orbState !== 'thinking' && (
            <div
              className="w-full max-w-md mt-2 rounded-2xl bg-rose-500/[0.08] border border-rose-400/30 p-4 text-center space-y-3 animate-soft-fade-in"
              role="alert"
            >
              <div className="flex items-center justify-center gap-2 text-xs text-rose-200 font-medium">
                <ShieldAlert className="w-4 h-4 shrink-0" aria-hidden="true" />
                <span>
                  المصدر: «{activeThreatAlert.appLabel}» · خطر مؤكد: {activeThreatAlert.threatTypeAr}
                </span>
              </div>

              <p className="text-xs text-slate-300 leading-relaxed">
                اضغط هنا لتروح لصفحة التطبيق وتوقفه أو تحذفه فوراً.
              </p>

              <div className="flex flex-col sm:flex-row items-center justify-center gap-2.5 pt-0.5">
                <button
                  type="button"
                  onClick={handleOpenAppInfo}
                  className="w-full sm:w-auto inline-flex items-center justify-center gap-2 min-h-[44px] px-5 py-2.5 rounded-full bg-rose-500/85 hover:bg-rose-400 text-[#070A12] text-sm font-semibold transition-colors cursor-pointer whitespace-nowrap focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-300"
                >
                  <ShieldAlert className="w-4 h-4 shrink-0" aria-hidden="true" />
                  <span>إيقاف أو حذف التطبيق</span>
                </button>
                <button
                  type="button"
                  onClick={handleDismissThreatAlert}
                  className="w-full sm:w-auto inline-flex items-center justify-center gap-1.5 min-h-[44px] px-5 py-2.5 rounded-full bg-white/[0.06] hover:bg-white/[0.11] border border-white/15 text-slate-200 text-sm font-medium transition-colors cursor-pointer whitespace-nowrap focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-slate-300"
                >
                  <span>إغلاق التنبيه</span>
                </button>
              </div>
            </div>
          )}

          {/* Subtle quick-confirm buttons only when a sensitive command awaits confirmation */}
          {context.pendingAction && orbState !== 'thinking' && !activeThreatAlert && (
            <div className="flex items-center justify-center gap-3 mt-2 animate-soft-fade-in">
              <button
                type="button"
                onClick={() => void handleUserUtterance('آه')}
                className="inline-flex items-center gap-1.5 min-h-[42px] px-5 py-2 rounded-full bg-emerald-500/20 hover:bg-emerald-500/30 border border-emerald-400/40 text-emerald-100 text-sm font-medium transition-colors cursor-pointer whitespace-nowrap focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
              >
                <Check className="w-4 h-4" aria-hidden="true" />
                <span>آه</span>
              </button>
              <button
                type="button"
                onClick={() => void handleUserUtterance('لا')}
                className="inline-flex items-center gap-1.5 min-h-[42px] px-5 py-2 rounded-full bg-white/[0.06] hover:bg-white/[0.11] border border-white/15 text-slate-200 text-sm font-medium transition-colors cursor-pointer whitespace-nowrap focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-slate-300"
              >
                <X className="w-4 h-4" aria-hidden="true" />
                <span>لا</span>
              </button>
            </div>
          )}
        </div>

        {/* Quiet unboxed local device state strip */}
        <div className="mt-7">
          <DeviceStatusBar device={deviceState} pomodoroText={pomodoroText} />
        </div>
      </main>

      {/* Quiet Optional Text Input Line (works seamlessly without mic permission) */}
      <footer className="relative z-20 w-full max-w-md mx-auto px-5 pb-6 pt-2">
        <form
          onSubmit={handleTextSubmit}
          className="flex items-center gap-2 rounded-full bg-white/[0.04] border border-white/[0.09] px-4 py-1.5 focus-within:border-sky-400/45 focus-within:bg-white/[0.06] transition-colors"
        >
          <input
            type="text"
            value={draftInput}
            onChange={(e) => setDraftInput(e.target.value)}
            placeholder="أو اكتب لي هون..."
            aria-label="اكتب أمراً لأَمْرِي"
            className="flex-1 bg-transparent text-sm text-slate-100 placeholder:text-slate-500 py-2 focus:outline-none"
          />
          <button
            type="submit"
            disabled={!draftInput.trim()}
            aria-label="إرسال"
            className="min-w-[38px] min-h-[38px] flex items-center justify-center rounded-full bg-sky-500/85 hover:bg-sky-400 text-[#070A12] disabled:bg-white/[0.06] disabled:text-slate-600 transition-colors cursor-pointer disabled:cursor-default focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-300"
          >
            <ArrowUp className="w-4 h-4 stroke-[2.25]" />
          </button>
        </form>
        <p className="mt-3 text-[11px] text-slate-500 text-center">
          تطوير: يزن نزار فايز أبو سنيمة © 2026
        </p>
      </footer>

      {/* Simulated Camera Preview Overlay (no extra camera permission requested) */}
      {deviceState.cameraOpen && (
        <div
          className="fixed inset-0 z-40 flex items-center justify-center bg-black/80 backdrop-blur-md p-5 animate-soft-fade-in"
          role="dialog"
          aria-modal="true"
          aria-label="معاينة الكاميرا"
          onClick={handleCloseCamera}
        >
          <div
            className="relative w-full max-w-sm aspect-[3/4] rounded-3xl bg-[#0B0F1A] border border-white/15 overflow-hidden flex flex-col items-center justify-center p-6 text-center shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            {/* Subtle viewfinder corner brackets */}
            <div className="absolute top-6 right-6 w-7 h-7 border-t-2 border-r-2 border-white/30 rounded-tr-lg" aria-hidden="true" />
            <div className="absolute top-6 left-6 w-7 h-7 border-t-2 border-l-2 border-white/30 rounded-tl-lg" aria-hidden="true" />
            <div className="absolute bottom-6 right-6 w-7 h-7 border-b-2 border-r-2 border-white/30 rounded-br-lg" aria-hidden="true" />
            <div className="absolute bottom-6 left-6 w-7 h-7 border-b-2 border-l-2 border-white/30 rounded-bl-lg" aria-hidden="true" />

            <Camera className="w-10 h-10 text-slate-400 stroke-[1.4] mb-4" aria-hidden="true" />
            <p className="text-base font-medium text-slate-100">الكاميرا جاهزة</p>
            <p className="text-xs text-slate-400 mt-2 max-w-[26ch] leading-relaxed">
              هذا نموذج أولي، ما طلبنا إذن الكاميرا حفاظاً على خصوصيتك.
            </p>
            <button
              type="button"
              onClick={handleCloseCamera}
              className="mt-8 min-h-[44px] px-6 py-2 rounded-full bg-white/[0.1] hover:bg-white/[0.16] text-sm text-white font-medium transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/70"
            >
              إغلاق الكاميرا
            </button>
          </div>
        </div>
      )}

      {/* Living Floating Mini Avatar with single tap, swipe up mute, and long press quick menu */}
      {settings.avatarEnabled && (
        <FloatingMiniAvatar
          styleVariant={settings.avatarStyle}
          mood={avatarMood}
          state={orbState}
          sizeVariant={settings.avatarSize}
          side={settings.avatarSide}
          customImage={settings.avatarCustomImage}
          securityAlert={Boolean(activeThreatAlert)}
          onPress={handleMicPress}
          onSwipeUp={handleToggleMute}
          onLongPress={() => setRoutinesOpen(true)}
        />
      )}

      {/* Quick Routines & Offline Notes Sheet */}
      <QuickRoutinesSheet
        open={routinesOpen}
        device={deviceState}
        pomodoroText={pomodoroText}
        isLateNight={isLateNight}
        onActivateRoutine={handleActivateRoutine}
        onAddNote={handleAddNote}
        onDeleteNote={handleDeleteNote}
        onClearNotes={handleClearNotes}
        onToggleTestLowBattery={handleToggleTestLowBattery}
        onClose={() => setRoutinesOpen(false)}
      />

      {/* Simulated Android App Info / Uninstall Sheet */}
      <AppInfoSheet
        threat={inspectedThreat}
        status={inspectedThreat ? packageStatuses[inspectedThreat.packageName] ?? 'active' : 'active'}
        onForceStop={handleForceStopThreat}
        onUninstall={handleUninstallThreat}
        onClose={() => setInspectedThreat(null)}
      />

      {/* Minimal Settings Sheet (no manual mood buttons — Amri decides autonomously) */}
      <SettingsSheet
        open={settingsOpen}
        isOnline={isOnline}
        settings={settings}
        onChange={setSettings}
        onResetSession={handleResetSession}
        onClose={() => setSettingsOpen(false)}
      />
    </div>
  );
}
