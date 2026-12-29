/**
 * Browser-local SpeechRecognition & SpeechSynthesis helper.
 * Zero external APIs, respects microphone permissions warmly.
 */

interface SpeechRecognitionAlternativeLike {
  transcript: string;
  confidence: number;
}

interface SpeechRecognitionResultLike {
  isFinal: boolean;
  length: number;
  [index: number]: SpeechRecognitionAlternativeLike;
}

interface SpeechRecognitionResultListLike {
  length: number;
  [index: number]: SpeechRecognitionResultLike;
}

interface SpeechRecognitionEventLike extends Event {
  resultIndex: number;
  results: SpeechRecognitionResultListLike;
}

interface SpeechRecognitionErrorEventLike extends Event {
  error: string;
  message?: string;
}

export interface SpeechRecognitionLike extends EventTarget {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  maxAlternatives: number;
  onstart: ((this: SpeechRecognitionLike, ev: Event) => unknown) | null;
  onresult: ((this: SpeechRecognitionLike, ev: SpeechRecognitionEventLike) => unknown) | null;
  onerror: ((this: SpeechRecognitionLike, ev: SpeechRecognitionErrorEventLike) => unknown) | null;
  onend: ((this: SpeechRecognitionLike, ev: Event) => unknown) | null;
  start: () => void;
  stop: () => void;
  abort: () => void;
}

type SpeechRecognitionConstructor = new () => SpeechRecognitionLike;

declare global {
  interface Window {
    SpeechRecognition?: SpeechRecognitionConstructor;
    webkitSpeechRecognition?: SpeechRecognitionConstructor;
  }
}

export function getSpeechRecognitionCtor(): SpeechRecognitionConstructor | null {
  if (typeof window === 'undefined') return null;
  return window.SpeechRecognition ?? window.webkitSpeechRecognition ?? null;
}

export function isSpeechRecognitionSupported(): boolean {
  return getSpeechRecognitionCtor() !== null;
}

export function isSpeechSynthesisSupported(): boolean {
  return typeof window !== 'undefined' && 'speechSynthesis' in window;
}

/**
 * Natural human hesitation before responding (180ms–250ms).
 */
export function humanPause(minMs = 180, maxMs = 250): Promise<void> {
  const delay = Math.round(minMs + Math.random() * (maxMs - minMs));
  return new Promise((resolve) => window.setTimeout(resolve, delay));
}

/**
 * Selects the warmest, most natural available Arabic browser voice.
 */
export function getPreferredArabicVoice(preferredLang = 'ar-PS'): SpeechSynthesisVoice | null {
  if (!isSpeechSynthesisSupported()) return null;
  const voices = window.speechSynthesis.getVoices();
  if (!voices.length) return null;

  const exactMatch = voices.find((v) => v.lang.toLowerCase() === preferredLang.toLowerCase());
  if (exactMatch) return exactMatch;

  // Prefer natural/neural/Google/Microsoft Levantine or standard Arabic voices
  const arabicVoices = voices.filter((v) => v.lang.toLowerCase().startsWith('ar'));
  if (!arabicVoices.length) return null;

  const priority = ['ar-ps', 'ar-jo', 'ar-lb', 'ar-sy', 'ar-sa', 'ar-ae', 'ar-eg', 'ar'];
  for (const code of priority) {
    const found = arabicVoices.find(
      (v) => v.lang.toLowerCase().startsWith(code) && /natural|neural|online|google|tarik|hamed|salma|laila|zeina|fatima/i.test(v.name)
    );
    if (found) return found;
  }

  for (const code of priority) {
    const found = arabicVoices.find((v) => v.lang.toLowerCase().startsWith(code));
    if (found) return found;
  }

  return arabicVoices[0];
}

export function listArabicVoices(): SpeechSynthesisVoice[] {
  if (!isSpeechSynthesisSupported()) return [];
  return window.speechSynthesis.getVoices().filter((v) => v.lang.toLowerCase().startsWith('ar'));
}

export function stopSpeaking(): void {
  if (!isSpeechSynthesisSupported()) return;
  try {
    window.speechSynthesis.cancel();
  } catch {
    // ignore browser quirks
  }
}

export interface SpeakOptions {
  text: string;
  rate?: number;
  lang?: string;
  onStart?: () => void;
  onBoundary?: () => void;
  onEnd?: () => void;
  onError?: () => void;
}

/**
 * Speaks a reply using the browser's built-in SpeechSynthesis.
 * Guarantees onEnd/fallback callback fires even if a browser drops the utterance end event.
 */
export function speakArabic({
  text,
  rate = 1.0,
  lang = 'ar-PS',
  onStart,
  onBoundary,
  onEnd,
  onError,
}: SpeakOptions): void {
  if (!isSpeechSynthesisSupported() || !text.trim()) {
    onStart?.();
    const fallbackMs = Math.max(1200, Math.min(3400, text.length * 55));
    window.setTimeout(() => onEnd?.(), fallbackMs);
    return;
  }

  stopSpeaking();

  const utterance = new SpeechSynthesisUtterance(text);
  const voice = getPreferredArabicVoice(lang);
  if (voice) {
    utterance.voice = voice;
    utterance.lang = voice.lang;
  } else {
    utterance.lang = lang;
  }

  // Slightly warm pitch & natural pacing
  utterance.rate = Math.max(0.85, Math.min(1.25, rate));
  utterance.pitch = 1.03;
  utterance.volume = 1;

  let finished = false;
  const finishOnce = (isErr = false) => {
    if (finished) return;
    finished = true;
    window.clearTimeout(safetyTimer);
    if (isErr) onError?.();
    else onEnd?.();
  };

  // Fallback timer in case a browser silently stalls synthesis
  const estimatedMs = Math.max(2200, text.length * 140 + 1800);
  const safetyTimer = window.setTimeout(() => finishOnce(false), estimatedMs);

  utterance.onstart = () => {
    onStart?.();
  };
  utterance.onboundary = () => {
    onBoundary?.();
  };
  utterance.onend = () => finishOnce(false);
  utterance.onerror = () => finishOnce(true);

  try {
    onStart?.();
    window.speechSynthesis.speak(utterance);
  } catch {
    finishOnce(true);
  }
}

export interface RecognitionSession {
  stop: () => void;
  abort: () => void;
}

export interface StartListeningOptions {
  lang: string;
  onStart?: () => void;
  onInterim?: (text: string) => void;
  onFinal?: (text: string) => void;
  onPermissionDenied?: () => void;
  onNoSpeech?: () => void;
  onUnsupported?: () => void;
  onError?: (code: string) => void;
  onEnd?: () => void;
}

/**
 * Starts a single-utterance Arabic voice recognition session.
 */
export function startListening(opts: StartListeningOptions): RecognitionSession | null {
  const Ctor = getSpeechRecognitionCtor();
  if (!Ctor) {
    opts.onUnsupported?.();
    return null;
  }

  const recognition = new Ctor();
  recognition.lang = opts.lang || 'ar-PS';
  recognition.continuous = false;
  recognition.interimResults = true;
  recognition.maxAlternatives = 1;

  let finalTranscript = '';
  let deliveredFinal = false;

  recognition.onstart = () => {
    opts.onStart?.();
  };

  recognition.onresult = (event) => {
    let interim = '';
    for (let i = event.resultIndex; i < event.results.length; i++) {
      const result = event.results[i];
      const transcript = result[0]?.transcript ?? '';
      if (result.isFinal) {
        finalTranscript += ` ${transcript}`;
      } else {
        interim += transcript;
      }
    }

    const combinedInterim = `${finalTranscript} ${interim}`.trim();
    if (combinedInterim) {
      opts.onInterim?.(combinedInterim);
    }

    if (finalTranscript.trim() && !deliveredFinal) {
      // Wait for onend if browser keeps refining, or fire if strictly final
      const lastResult = event.results[event.results.length - 1];
      if (lastResult?.isFinal) {
        deliveredFinal = true;
        opts.onFinal?.(finalTranscript.trim());
      }
    }
  };

  recognition.onerror = (event) => {
    const code = event.error;
    if (code === 'not-allowed' || code === 'service-not-allowed' || code === 'audio-capture') {
      opts.onPermissionDenied?.();
    } else if (code === 'no-speech') {
      opts.onNoSpeech?.();
    } else if (code === 'aborted') {
      // silent user abort
    } else {
      opts.onError?.(code);
    }
  };

  recognition.onend = () => {
    if (!deliveredFinal && finalTranscript.trim()) {
      deliveredFinal = true;
      opts.onFinal?.(finalTranscript.trim());
    }
    opts.onEnd?.();
  };

  try {
    recognition.start();
  } catch {
    opts.onPermissionDenied?.();
    return null;
  }

  return {
    stop: () => {
      try {
        recognition.stop();
      } catch {
        // ignore
      }
    },
    abort: () => {
      try {
        recognition.abort();
      } catch {
        // ignore
      }
    },
  };
}
