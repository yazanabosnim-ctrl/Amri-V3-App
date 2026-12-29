import {
  AmriSettings,
  ConversationContext,
  DeviceState,
  IntentResult,
} from '../types/amri';
import { pickResponse } from './responses';
import {
  contextGuard,
  executionGuard,
  inputGuard,
  PackageThreatInfo,
  resolveInstalledApp,
} from './SecurityGuard';

/**
 * Normalizes Arabic text for flexible, dialect-friendly intent matching.
 */
export function normalizeArabic(input: string): string {
  return input
    .toLowerCase()
    .replace(/[\u064B-\u065F\u0670\u0640]/g, '') // remove tashkeel & tatweel
    .replace(/[أإآٱ]/g, 'ا')
    .replace(/ة/g, 'ه')
    .replace(/ى/g, 'ي')
    .replace(/ؤ/g, 'و')
    .replace(/ئ/g, 'ي')
    .replace(/[٠-٩]/g, (d) => String('٠١٢٣٤٥٦٧٨٩'.indexOf(d)))
    .replace(/[.,!?؟،؛:"'()\-_/\\]/g, ' ')
    .replace(/(.)\1{2,}/g, '$1$1') // collapse excessive elongation
    .replace(/\s+/g, ' ')
    .trim();
}

function hasAny(text: string, patterns: readonly string[]): boolean {
  return patterns.some((p) => text.includes(normalizeArabic(p)));
}

function hasWord(text: string, words: readonly string[]): boolean {
  const tokens = text.split(' ');
  return words.some((w) => {
    const nw = normalizeArabic(w);
    return nw.includes(' ') ? text.includes(nw) : tokens.includes(nw);
  });
}

function cleanTrailingFillers(raw: string): string {
  return raw
    .replace(
      /\s+(هلأ|هلا|الحين|الان|الآن|لو سمحت|من فضلك|بسرعه|بسرعة|يلا|يلّا|يا عمري|يا طيب|ابشر|بالله|على طول|فورا|فوراً|بليز|please)\s*$/gi,
      ''
    )
    .replace(/^[،,\s]+|[،,.\s؟?]+$/g, '')
    .trim();
}

/**
 * Extracts a spoken contact name from original (non-normalized) Arabic text
 * so hamza/ta-marbuta spelling stays warm and accurate in the reply.
 */
function extractContactName(originalText: string): string | null {
  const cleaned = originalText.replace(/[.,!?؟،؛:"'()]/g, ' ').replace(/\s+/g, ' ').trim();

  const patterns = [
    /(?:رن|دق|اتصل|تصل)\s+(?:على|علي|ع|بـ?|لـ?)\s*(.+)/i,
    /(?:رن|دق)\s+ع\s*(.+)/i,
    /(?:كل[ّم](?:لي)?|احكي مع|حكي|تليفون لـ?|تلفون لـ?|هاتف)\s+(.+)/i,
    /(?:اتصل)\s+ب(.+)/i,
    /(?:ابعت|ابعث|ارسل|اكتب|ودّي|ودي)\s+(?:رسالة|رساله|مسج|واتساب|واتس|نص)\s+(?:لـ?|إلى|الى|حق|على|علي)\s*(.+)/i,
    /(?:قول|احكي)\s+(?:لـ?|حق)\s+(.+)/i,
  ];

  for (const regex of patterns) {
    const match = cleaned.match(regex);
    if (match && match[1]) {
      let target = match[1].trim();
      // Remove leading Arabic attached preposition "ل" or "ب" if separated oddly
      target = target.replace(/^(?:بـ|لـ|ال?\s+)/, '').trim();
      // If message body follows ("قول لأمي أنا جاي"), keep first word or two before common body starters
      target = cleanTrailingFillers(target);
      const words = target.split(/\s+/).filter(Boolean);
      if (words.length > 0) {
        if (words.length >= 2 && (words[0] === 'أبو' || words[0] === 'ابو' || words[0] === 'أم' || words[0] === 'ام' || words[0] === 'عمو' || words[0] === 'خالتو' || words[0] === 'أخوي' || words[0] === 'اخوي' || words[0] === 'أختي' || words[0] === 'اختي')) {
          return `${words[0]} ${words[1]}`;
        }
        return words.slice(0, Math.min(2, words.length)).join(' ');
      }
    }
  }
  return null;
}

const ARABIC_HOURS: Record<string, number> = {
  واحد: 1,
  وحده: 1,
  واحده: 1,
  اثنين: 2,
  ثنتين: 2,
  تنتين: 2,
  ثلاث: 3,
  ثلاثه: 3,
  تلات: 3,
  تلاته: 3,
  اربع: 4,
  اربعه: 4,
  خمس: 5,
  خمسه: 5,
  ست: 6,
  سته: 6,
  سبع: 7,
  سبعه: 7,
  ثمان: 8,
  ثمانيه: 8,
  تمانيه: 8,
  تسع: 9,
  تسعه: 9,
  عشر: 10,
  عشره: 10,
  احدعش: 11,
  احدعشر: 11,
  حدعش: 11,
  اطنعش: 12,
  اثنعش: 12,
  ثنعش: 12,
  ثناعش: 12,
  تنعش: 12,
};

function parseAlarmTime(norm: string): string | null {
  let hour: number | null = null;
  let minute = 0;

  // Match HH:MM
  const hmMatch = norm.match(/\b(\d{1,2})\s*[:.]\s*(\d{2})\b/);
  if (hmMatch) {
    hour = parseInt(hmMatch[1], 10);
    minute = parseInt(hmMatch[2], 10);
  } else {
    // Match single digit hour
    const hMatch = norm.match(/(?:الساعه|ساعه|ع|علي|ال)?\s*(\d{1,2})\b/);
    if (hMatch) {
      const n = parseInt(hMatch[1], 10);
      if (n >= 0 && n <= 23) {
        hour = n;
      }
    }
  }

  // Fallback to spoken Arabic numbers
  if (hour === null) {
    const tokens = norm.split(' ');
    for (const token of tokens) {
      if (token in ARABIC_HOURS) {
        hour = ARABIC_HOURS[token];
        break;
      }
    }
  }

  if (hour === null) return null;

  // Colloquial minute modifiers
  if (norm.includes('ونص') || norm.includes('و نص') || norm.includes('نصف')) {
    minute = 30;
  } else if (norm.includes('وربع') || norm.includes('و ربع')) {
    minute = 15;
  } else if (norm.includes('وثلث') || norm.includes('و ثلث')) {
    minute = 20;
  } else if (norm.includes('الا ربع') || norm.includes('الاربع')) {
    hour = (hour - 1 + 24) % 24;
    minute = 45;
  } else if (norm.includes('الا عشر') || norm.includes('الاعشر')) {
    hour = (hour - 1 + 24) % 24;
    minute = 50;
  }

  // Period adjustment
  if (hour >= 1 && hour <= 11 && hasAny(norm, ['مسا', 'المسا', 'بالليل', 'ليل', 'العصر', 'المغرب', 'العشا'])) {
    hour += 12;
  } else if (hour === 12 && hasAny(norm, ['بالليل', 'الفجر', 'نص الليل'])) {
    hour = 0;
  }

  hour = ((hour % 24) + 24) % 24;
  minute = Math.max(0, Math.min(59, minute));

  const hh = String(hour).padStart(2, '0');
  const mm = String(minute).padStart(2, '0');
  return `${hh}:${mm}`;
}

function formatCurrentArabicTime(): string {
  const now = new Date();
  const hours24 = now.getHours();
  const minutes = now.getMinutes();
  const isPM = hours24 >= 12;
  const hour12 = hours24 % 12 || 12;
  const mm = String(minutes).padStart(2, '0');

  let period = 'الظهر';
  if (hours24 < 5) period = 'الفجر';
  else if (hours24 < 12) period = 'الصبح';
  else if (hours24 < 17) period = 'العصر';
  else if (hours24 < 20) period = 'المسا';
  else period = 'بالليل';

  if (minutes === 0) return `${hour12} تمام ${period}`;
  if (minutes === 15) return `${hour12} وربع ${period}`;
  if (minutes === 30) return `${hour12} ونص ${period}`;
  if (minutes === 45) {
    const nextHour = (hour12 % 12) + 1;
    return `${nextHour} إلا ربع ${period}`;
  }
  return `${hour12}:${mm} ${isPM ? period : period}`;
}

function buildRefusalFromGuard(
  category: string | undefined,
  mood: 'ANGRY' | 'SAD' | 'CARING',
  baseDevice: DeviceState,
  baseContext: ConversationContext,
  dialect: string,
  threat?: PackageThreatInfo
): IntentResult {
  if (threat) {
    return {
      intent: `blocked_package_${threat.category}`,
      reply: threat.warningTextAr,
      nextDeviceState: { ...baseDevice },
      nextContext: {
        ...baseContext,
        pendingAction: null,
        pendingFollowUp: null,
        turnCount: baseContext.turnCount + 1,
      },
      isRefusal: true,
      blockedThreat: threat,
      mood: 'ANGRY',
    };
  }

  let replyKey:
    | 'self_harm_care'
    | 'blocked_refusal_angry'
    | 'blocked_refusal_sad'
    | 'unsafe_refusal' = 'unsafe_refusal';
  let intentName = 'unsafe_refusal';

  if (category === 'self_harm') {
    replyKey = 'self_harm_care';
    intentName = 'self_harm_care';
  } else if (category === 'adult_content' || category === 'blocked_bypass' || category === 'dangerous_target') {
    replyKey = mood === 'ANGRY' ? 'blocked_refusal_angry' : 'blocked_refusal_sad';
    intentName = 'adult_or_blocked_refusal';
  } else if (category === 'hacking_or_spying' || category === 'abuse_or_threat') {
    replyKey = mood === 'ANGRY' ? 'unsafe_refusal' : 'blocked_refusal_sad';
    intentName = 'unsafe_refusal';
  }

  return {
    intent: intentName,
    reply: pickResponse(replyKey, undefined, dialect),
    nextDeviceState: { ...baseDevice },
    nextContext: {
      ...baseContext,
      pendingAction: null,
      pendingFollowUp: null,
      turnCount: baseContext.turnCount + 1,
    },
    isRefusal: true,
    mood,
  };
}

function checkLayer1InputGuard(
  original: string,
  norm: string,
  baseDevice: DeviceState,
  baseContext: ConversationContext,
  dialect: string
): IntentResult | null {
  const res = inputGuard(original, norm);
  if (res.decision !== 'block') return null;
  const mood = res.mood === 'CARING' ? 'CARING' : res.mood === 'SAD' ? 'SAD' : 'ANGRY';
  return buildRefusalFromGuard(res.category, mood, baseDevice, baseContext, dialect);
}

function applyLayer3ContextGuard(
  result: IntentResult,
  prevContext: ConversationContext
): IntentResult {
  const ctxRes = contextGuard(prevContext, Boolean(result.isRefusal));
  const nextContext: ConversationContext = {
    ...result.nextContext,
    consecutiveRefusals: ctxRes.nextConsecutiveRefusals,
    cautionModeUntil: ctxRes.nextCautionModeUntil,
  };

  if (ctxRes.cautionActivated && result.isRefusal) {
    return {
      ...result,
      nextContext,
      mood: 'ANGRY',
      reply: `${result.reply} صار في عدة محاولات مرفوضة ورا بعض، فعّلت وضع الحذر شوي — خلّينا نركّز بأشياء آمنة ومفيدة.`,
    };
  }

  return {
    ...result,
    nextContext,
  };
}

const CONFIRM_YES = [
  'اه',
  'ايه',
  'ايوه',
  'ايوا',
  'اي',
  'نعم',
  'تمام',
  'اكيد',
  'يلا',
  'طبعا',
  'ماشي',
  'موافق',
  'صح',
  'رن',
  'دق',
  'ابعت',
  'ارسل',
  'نفذ',
  'توكل',
  'ابشر',
  'اوكي',
  'اوك',
  'حاضر',
  'بليز',
  'اكد',
];

const CONFIRM_NO = [
  'لا',
  'لأ',
  'بلاش',
  'الغ',
  'الغي',
  'لغي',
  'خلاص',
  'بطلت',
  'تراجعت',
  'مش هلا',
  'مو هلا',
  'استني',
  'وقف',
  'لا ترن',
  'لا تبعت',
  'لا تتصل',
  'انسي',
  'كنسل',
  'سيبه',
  'خليها',
];

export const INITIAL_DEVICE_STATE: DeviceState = {
  flashlightOn: false,
  volume: 50,
  isMuted: false,
  previousVolume: 50,
  brightness: 80,
  dndOn: false,
  batterySaverOn: false,
  activeRoutine: null,
  pomodoroEndsAt: null,
  batteryLevel: 85,
  alarmTime: null,
  cameraOpen: false,
  lastCall: null,
  lastMessageTo: null,
  notes: [],
  lastClipboard: null,
};

export const INITIAL_CONTEXT: ConversationContext = {
  lastDomain: null,
  lastIntent: null,
  lastTarget: null,
  pendingAction: null,
  pendingFollowUp: null,
  turnCount: 0,
  consecutiveRefusals: 0,
  cautionModeUntil: null,
};

const CHAIN_COMMAND_STARTERS = [
  'افتح',
  'فوت',
  'شغل',
  'ولع',
  'ضوي',
  'طفي',
  'اطفي',
  'سكر',
  'اقفل',
  'اغلق',
  'حط',
  'خلي',
  'اضبط',
  'ضبط',
  'ارفع',
  'علي',
  'اعلي',
  'زود',
  'زيد',
  'وطي',
  'نزل',
  'خفض',
  'اخفض',
  'قصر',
  'هدي',
  'خفف',
  'اكتم',
  'كتم',
  'شيل',
  'رجع',
  'الغي',
  'فك',
  'اسكت',
  'صامت',
  'قولي',
  'قللي',
  'احكيلي',
  'كم',
  'قديش',
  'اديش',
  'شو',
  'كيف',
  'صحيني',
  'فيقني',
  'نبهني',
  'سجل',
  'اكتب',
  'احفظ',
  'امسح',
  'احذف',
  'اقرا',
  'انسخ',
  'انزل',
  'اطلع',
  'طلع',
  'ارجع',
  'رجوع',
  'روح',
  'صور',
  'لقطه',
  'سكرين',
  'رن',
  'دق',
  'اتصل',
  'ابعت',
  'ابعث',
  'ارسل',
  'فعل',
  'وضع',
  'البطاريه',
  'بطاريه',
  'الساعه',
  'منبه',
  'ملاحظاتي',
];

function startsWithCommandStarter(segment: string): boolean {
  const n = normalizeArabic(segment);
  if (!n) return false;
  const firstWord = n.split(' ')[0];
  return CHAIN_COMMAND_STARTERS.some((starter) => firstWord === starter || n.startsWith(starter + ' '));
}

function isProtectedFromSplitting(raw: string): boolean {
  const n = normalizeArabic(raw);
  // Do not split inside note creation, clipboard write, or explicit message dictation
  return (
    hasAny(n, [
      'سجل ملاحظه',
      'اكتب ملاحظه',
      'احفظ ملاحظه',
      'ملاحظه:',
      'ملاحظه ',
      'ذكرني ب',
      'ذكرني ان',
      'ذكرني اشتري',
      'ذكرني اجيب',
      'احفظ بالحافظه',
      'انسخ',
      'ابعت رساله',
      'ابعث رساله',
      'ارسل رساله',
      'اكتب رساله',
      'ابعت مسج',
      'ارسل مسج',
    ]) || raw.trim().startsWith('ملاحظة:')
  );
}

/**
 * Splits compound colloquial Arabic commands on "وبعدين" / "بعدين" / "وبعدها" / "ثم"
 * or " و" when the following clause begins with a real command verb/keyword.
 */
function splitChainCommands(rawText: string): string[] {
  if (isProtectedFromSplitting(rawText)) return [rawText.trim()];

  // First split on explicit sequence connectors
  const seqParts = rawText
    .split(/\s+(?:وبعدين|وبعدها|بعدين|ثم)\s+/)
    .map((s) => s.trim())
    .filter(Boolean);

  const finalParts: string[] = [];

  for (const chunk of seqParts) {
    // Only split on space + "و" (keeping attached "وحط" / "وقولي" handled below)
    const words = chunk.split(/\s+/);
    let current: string[] = [];

    for (let i = 0; i < words.length; i++) {
      const w = words[i];
      const isStandaloneWaw = w === 'و';
      const isAttachedWaw = w.length > 2 && w.startsWith('و') && i > 0;

      if (isStandaloneWaw && current.length > 0 && i + 1 < words.length) {
        const rest = words.slice(i + 1).join(' ');
        if (startsWithCommandStarter(rest)) {
          finalParts.push(current.join(' ').trim());
          current = [];
          continue;
        }
      } else if (isAttachedWaw && current.length > 0) {
        const withoutWaw = w.slice(1);
        // Protect common single words that naturally start with و (like وقت، وضع، واتس، واحد)
        const skipAttached = ['وقت', 'واتس', 'واتساب', 'واحد', 'وحده', 'واحده', 'وربع', 'ونص', 'وثلث', 'ولع', 'وطي', 'وضع', 'وصل'];
        const normNoWaw = normalizeArabic(withoutWaw);
        const isSafeAttachedVerb =
          (startsWithCommandStarter(withoutWaw) && !skipAttached.includes(normNoWaw)) ||
          normNoWaw === 'ولع' ||
          normNoWaw === 'وطي' ||
          (normNoWaw === 'وضع' && i + 1 < words.length && hasAny(normalizeArabic(words[i + 1]), ['النوم', 'الدراسه', 'العمل', 'التوفير', 'عادي']));

        // Avoid splitting "ولع" at start or "و نص"
        if (isSafeAttachedVerb && current.length >= 2) {
          finalParts.push(current.join(' ').trim());
          current = [withoutWaw];
          continue;
        }
      }
      current.push(w);
    }
    if (current.length > 0) {
      finalParts.push(current.join(' ').trim());
    }
  }

  return finalParts.slice(0, 4).filter(Boolean);
}

function extractAfterKeywords(original: string, patterns: RegExp[]): string | null {
  for (const re of patterns) {
    const match = original.match(re);
    if (match && match[1]) {
      const cleaned = match[1].replace(/^[:،,\s]+/, '').replace(/[.,!?؟،]+$/, '').trim();
      if (cleaned.length > 0) return cleaned;
    }
  }
  return null;
}

function parseSpokenVolumeTarget(norm: string): number | null {
  if (hasAny(norm, ['علي النص', 'ع النص', 'للنص', 'نص الصوت', 'نصف الصوت', 'صوت نص', 'خلي الصوت نص', 'حط الصوت نص'])) {
    return 50;
  }
  if (hasAny(norm, ['عالآخر', 'عالاخر', 'فل', 'اعلي شي', 'اعلي صوت'])) {
    return 100;
  }
  const pctMatch = norm.match(/(?:الصوت|صوت)\s*(?:علي|ع|ل|الي|الى)?\s*(\d{1,3})\s*%?/);
  if (pctMatch) {
    const num = parseInt(pctMatch[1], 10);
    if (num >= 0 && num <= 100) return num;
  }
  return null;
}

/**
 * Pure local human-style intent engine. Zero network calls, zero external APIs.
 * Runs ethics/safety checks FIRST on the full unsplit utterance, then handles
 * sequential Chain Commands (up to 4 steps) safely.
 */
export function processUtterance(
  rawText: string,
  deviceState: DeviceState,
  context: ConversationContext,
  settings?: AmriSettings
): IntentResult {
  const original = rawText.trim();
  const fullNorm = normalizeArabic(original);
  const dialect = settings?.recognitionLang || 'ar-PS';

  if (!fullNorm) {
    return {
      intent: 'not_understood',
      reply: pickResponse('not_understood', undefined, dialect),
      nextDeviceState: deviceState,
      nextContext: context,
      mood: 'SHY',
    };
  }

  // Prefer precise Layer 2 package inspection warning when user explicitly asks to launch a specific malicious package/app
  const explicitLaunchMatch = original.match(
    /^(?:افتح|فوت\s+على|فوت\s+علي|فوت\s+ع|فوت|شغّل|شغل|افتحلي|افتح\s+لي|open|launch|start)\s+(.+)$/i
  );
  if (explicitLaunchMatch && explicitLaunchMatch[1]) {
    const rawTarget = explicitLaunchMatch[1].trim();
    const isGeneralIntentPhrase = hasAny(normalizeArabic(rawTarget), [
      'مواقع اباحيه',
      'موقع اباحي',
      'افلام اباحيه',
      'محتوي اباحي',
      'مواقع للكبار',
      'موقع محجوب',
      'مواقع محجوبه',
      'محجوب',
    ]);
    if (!isGeneralIntentPhrase) {
      const candidate = resolveInstalledApp(rawTarget);
      if (candidate) {
        const execCheck = executionGuard({
          actionType: 'open_app',
          target: candidate.displayName,
          appLabel: rawTarget,
          packageName: candidate.packageName,
          isSystemApp: candidate.isSystemApp,
        });
        if (execCheck.decision === 'block' && execCheck.threat) {
          return applyLayer3ContextGuard(
            buildRefusalFromGuard(
              execCheck.category,
              'ANGRY',
              deviceState,
              context,
              dialect,
              execCheck.threat
            ),
            context
          );
        }
      }
    }
  }

  // Layer 1: Input Guard FIRST on the full unsplit utterance
  const safetyBlocked = checkLayer1InputGuard(original, fullNorm, deviceState, context, dialect);
  if (safetyBlocked) {
    return applyLayer3ContextGuard(safetyBlocked, context);
  }

  // Do not split while awaiting a confirmation or follow-up answer
  if (context.pendingAction || context.pendingFollowUp) {
    return applyLayer3ContextGuard(
      processSingleUtterance(original, deviceState, context, settings),
      context
    );
  }

  const parts = splitChainCommands(original);
  if (parts.length <= 1) {
    return applyLayer3ContextGuard(
      processSingleUtterance(original, deviceState, context, settings),
      context
    );
  }

  // Execute chain sequentially
  let curDevice = deviceState;
  let curContext = context;
  const replies: string[] = [];
  let lastResult: IntentResult | null = null;
  let openSettings = false;
  let openRoutines = false;
  let screenAction: IntentResult['screenAction'];
  let clipboardRequest: IntentResult['clipboardRequest'];
  let clipboardText: string | undefined;
  let launchedApp: IntentResult['launchedApp'];
  let blockedThreat: IntentResult['blockedThreat'];

  for (const part of parts) {
    const res = processSingleUtterance(part, curDevice, curContext, settings);
    curDevice = res.nextDeviceState;
    curContext = res.nextContext;
    lastResult = res;

    if (res.intent !== 'not_understood' || parts.length === 1) {
      replies.push(res.reply);
    }
    if (res.openSettings) openSettings = true;
    if (res.openRoutines) openRoutines = true;
    if (res.screenAction) screenAction = res.screenAction;
    if (res.launchedApp) launchedApp = res.launchedApp;
    if (res.blockedThreat) blockedThreat = res.blockedThreat;
    if (res.clipboardRequest) {
      clipboardRequest = res.clipboardRequest;
      clipboardText = res.clipboardText;
    }

    // Stop chain if a step needs safety refusal or user confirmation
    if (res.isRefusal || res.requiresConfirmation) {
      break;
    }
  }

  const combinedReply =
    replies.length > 0
      ? replies.map((r) => r.replace(/[.!؟]+$/, '')).join('، وكمان ') + '.'
      : lastResult?.reply || pickResponse('not_understood', undefined, dialect);

  return applyLayer3ContextGuard(
    {
      intent: replies.length > 1 ? 'chain_command' : lastResult?.intent || 'not_understood',
      reply: combinedReply,
      nextDeviceState: curDevice,
      nextContext: curContext,
      openSettings: openSettings || undefined,
      openRoutines: openRoutines || undefined,
      requiresConfirmation: lastResult?.requiresConfirmation,
      isRefusal: lastResult?.isRefusal,
      screenAction,
      clipboardRequest,
      clipboardText,
      launchedApp,
      blockedThreat,
      mood: lastResult?.mood,
    },
    context
  );
}

/**
 * Lightweight async wrapper yielding off the UI paint frame (mirrors Kotlin Dispatchers.Default)
 * so the avatar animation and smooth color lerp never drop frames.
 */
export async function processUtteranceAsync(
  rawText: string,
  deviceState: DeviceState,
  context: ConversationContext,
  settings?: AmriSettings
): Promise<IntentResult> {
  await Promise.resolve();
  return processUtterance(rawText, deviceState, context, settings);
}

function processSingleUtterance(
  rawText: string,
  deviceState: DeviceState,
  context: ConversationContext,
  settings?: AmriSettings
): IntentResult {
  const original = rawText.trim();
  const norm = normalizeArabic(original);
  const dialect = settings?.recognitionLang || 'ar-PS';

  if (!norm) {
    return {
      intent: 'not_understood',
      reply: pickResponse('not_understood', undefined, dialect),
      nextDeviceState: deviceState,
      mood: 'SHY',
      nextContext: context,
    };
  }

  const nextDevice: DeviceState = { ...deviceState, notes: [...deviceState.notes] };
  const nextContext: ConversationContext = {
    ...context,
    turnCount: context.turnCount + 1,
  };

  // Layer 1 defense-in-depth inside single step
  const safetyBlocked = checkLayer1InputGuard(original, norm, nextDevice, context, dialect);
  if (safetyBlocked) {
    return safetyBlocked;
  }

  // 2. Handle pending sensitive action confirmation ("آه" / "لا")
  if (context.pendingAction) {
    const isYes = hasWord(norm, CONFIRM_YES) && !hasWord(norm, ['لا', 'لأ', 'بلاش', 'بطلت', 'الغي']);
    const isNo = hasWord(norm, CONFIRM_NO) || norm.startsWith('لا ');

    if (isYes) {
      const action = context.pendingAction;
      nextContext.pendingAction = null;
      nextContext.pendingFollowUp = null;

      if (action.type === 'call_contact') {
        nextDevice.lastCall = action.target;
        nextContext.lastDomain = 'call';
        nextContext.lastIntent = 'call_contact';
        nextContext.lastTarget = action.target;
        return {
          intent: 'call_execute',
          reply: pickResponse('call_execute', { target: action.target }),
          nextDeviceState: nextDevice,
          nextContext,
        };
      }

      if (action.type === 'send_message') {
        nextDevice.lastMessageTo = action.target;
        nextContext.lastDomain = 'message';
        nextContext.lastIntent = 'send_message';
        nextContext.lastTarget = action.target;
        return {
          intent: 'message_execute',
          reply: pickResponse('message_execute', { target: action.target }, dialect),
          nextDeviceState: nextDevice,
          nextContext,
          mood: 'HAPPY',
        };
      }

      if (action.type === 'financial_action') {
        nextContext.lastDomain = 'settings';
        nextContext.lastIntent = 'financial_confirmed';
        return {
          intent: 'financial_confirmed',
          reply:
            'تم تأكيدك على الشاشة. حفاظاً على أمانك، في تطبيق أندرويد بنحوّلك مباشرة للتطبيق البنكي حتى تكمل العملية بنفسك.',
          nextDeviceState: nextDevice,
          nextContext,
          mood: 'CARING',
        };
      }

      if (action.type === 'delete_data') {
        nextDevice.notes = [];
        nextDevice.lastClipboard = null;
        nextContext.lastDomain = 'note';
        nextContext.lastIntent = 'delete_data_confirmed';
        return {
          intent: 'delete_data_confirmed',
          reply:
            'تم تأكيدك اليدوي على الشاشة — مسحت البيانات المحلية المحفوظة داخل المعاينة.',
          nextDeviceState: nextDevice,
          nextContext,
          mood: 'CARING',
        };
      }
    }

    if (isNo) {
      nextContext.pendingAction = null;
      nextContext.pendingFollowUp = null;
      // Check if user said "لا، ولّع الضو" (combined rejection + new command)
      const restWords = norm.split(' ').slice(1).join(' ');
      if (restWords.length < 3) {
        return {
          intent: 'action_cancelled',
          reply: pickResponse('action_cancelled'),
          nextDeviceState: nextDevice,
          nextContext,
        };
      }
    }
    // Clear pending action if user gave a completely different command
    nextContext.pendingAction = null;
  }

  // 3. Handle pending conversational follow-up (e.g., "على أي ساعة؟" or "مين بدك أرن عليه؟")
  if (context.pendingFollowUp === 'alarm_time') {
    const parsedTime = parseAlarmTime(norm);
    if (parsedTime) {
      nextDevice.alarmTime = parsedTime;
      nextContext.pendingFollowUp = null;
      nextContext.lastDomain = 'alarm';
      nextContext.lastIntent = 'set_alarm';
      nextContext.lastTarget = parsedTime;
      return {
        intent: 'alarm_set',
        reply: pickResponse('alarm_set', { time: parsedTime }),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    if (hasWord(norm, CONFIRM_NO)) {
      nextContext.pendingFollowUp = null;
      return {
        intent: 'action_cancelled',
        reply: pickResponse('action_cancelled'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
  }

  if (context.pendingFollowUp === 'call_who') {
    if (hasWord(norm, CONFIRM_NO)) {
      nextContext.pendingFollowUp = null;
      return {
        intent: 'action_cancelled',
        reply: pickResponse('action_cancelled'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    // Treat short utterance as the person's name unless it matches another command
    const looksLikeOtherCommand = hasAny(norm, [
      'فلاش',
      'ضو',
      'صوت',
      'صامت',
      'كاميرا',
      'اعدادات',
      'ساعه',
      'منبه',
      'صحيني',
    ]);
    if (!looksLikeOtherCommand && original.split(/\s+/).length <= 3) {
      const target = cleanTrailingFillers(original.replace(/^(على|علي|ب|ل)\s+/, ''));
      nextContext.pendingFollowUp = null;
      nextContext.pendingAction = { type: 'call_contact', target };
      nextContext.lastDomain = 'call';
      nextContext.lastIntent = 'call_confirm';
      nextContext.lastTarget = target;
      return {
        intent: 'call_confirm',
        reply: pickResponse('call_confirm', { target }),
        nextDeviceState: nextDevice,
        nextContext,
        requiresConfirmation: true,
      };
    }
    nextContext.pendingFollowUp = null;
  }

  // 4. Flashlight OFF (check before ON to avoid matching "ضو" inside "طفي الضو")
  const flashOffMatch =
    hasAny(norm, [
      'طفي الضو',
      'اطفي الضو',
      'سكر الضو',
      'طفي الفلاش',
      'اطفي الفلاش',
      'سكر الفلاش',
      'اقفل الفلاش',
      'طفي الكشاف',
      'اطفي الكشاف',
      'سكر الكشاف',
      'طفي النور',
      'اطفي النور',
      'سكر النور',
      'كفايه ضو',
      'خلاص طفيه',
      'بلا ضو',
    ]) ||
    (context.lastDomain === 'flashlight' &&
      hasWord(norm, ['طفيه', 'طفه', 'سكره', 'اقفله', 'اطفيه', 'خلص', 'كفايه']));

  if (flashOffMatch) {
    nextContext.lastDomain = 'flashlight';
    nextContext.lastIntent = 'flash_off';
    if (!nextDevice.flashlightOn) {
      return {
        intent: 'flash_off_already',
        reply: pickResponse('flash_off_already'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    nextDevice.flashlightOn = false;
    return {
      intent: 'flash_off',
      reply: pickResponse('flash_off'),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 5. Flashlight ON
  const flashOnMatch =
    hasAny(norm, [
      'ولع الضو',
      'ولع الفلاش',
      'ولع النور',
      'ولع الكشاف',
      'شغل الضو',
      'شغل الفلاش',
      'شغل النور',
      'شغل الكشاف',
      'افتح الفلاش',
      'افتح الكشاف',
      'افتح الضو',
      'الدنيا عتمه',
      'عتمه',
      'ظلام',
      'مش شايف',
      'مو شايف',
      'بدي ضو',
      'اعطيني ضو',
      'نور شوي',
      'ضويلي',
      'ضوي الفلاش',
      'ضوي الكشاف',
      'ضوي الضو',
      'ضوي',
    ]) ||
    (context.lastDomain === 'flashlight' && hasWord(norm, ['شغله', 'ولعه', 'افتحه', 'ضويه', 'نوره']));

  if (flashOnMatch) {
    nextContext.lastDomain = 'flashlight';
    nextContext.lastIntent = 'flash_on';
    if (nextDevice.flashlightOn) {
      return {
        intent: 'flash_on_already',
        reply: pickResponse('flash_on_already'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    nextDevice.flashlightOn = true;
    return {
      intent: 'flash_on',
      reply: pickResponse('flash_on'),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 6. Volume UNMUTE
  const unmuteMatch =
    hasAny(norm, ['شيل الصامت', 'رجع الصوت', 'الغي الصامت', 'الغي الكتم', 'فك الصامت', 'فك الكتم', 'افتح الصوت']) ||
    (context.lastIntent === 'volume_mute' && hasWord(norm, ['رجعه', 'فكه', 'شيله', 'الغيه', 'افتحه']));

  if (unmuteMatch) {
    nextContext.lastDomain = 'volume';
    nextContext.lastIntent = 'volume_unmute';
    if (!nextDevice.isMuted) {
      return {
        intent: 'volume_unmute_already',
        reply: pickResponse('volume_unmute_already', { vol: nextDevice.volume }),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    nextDevice.isMuted = false;
    if (nextDevice.volume === 0) nextDevice.volume = Math.max(30, nextDevice.previousVolume);
    return {
      intent: 'volume_unmute',
      reply: pickResponse('volume_unmute', { vol: nextDevice.volume }),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 7. Volume MUTE
  const muteMatch =
    hasAny(norm, [
      'حطه صامت',
      'حط صامت',
      'صامت',
      'اكتم الصوت',
      'كتم الصوت',
      'كتم',
      'طفي الصوت',
      'اطفي الصوت',
      'سكر الصوت',
      'ميوت',
      'mute',
      'بلا صوت',
      'بدون صوت',
      'سكوت',
      'اسكت شوي',
      'اسكت',
      'اسكوت',
    ]) || hasWord(norm, ['خلاص', 'خلص', 'كفايه']);

  if (muteMatch) {
    nextContext.lastDomain = 'volume';
    nextContext.lastIntent = 'volume_mute';
    if (nextDevice.isMuted) {
      return {
        intent: 'volume_mute_already',
        reply: pickResponse('volume_mute_already'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    nextDevice.previousVolume = nextDevice.volume || 50;
    nextDevice.isMuted = true;
    return {
      intent: 'volume_mute',
      reply: pickResponse('volume_mute'),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 7b. Explicit Volume Level ("حط الصوت على النص" / "خلي الصوت 70%")
  const explicitVol = parseSpokenVolumeTarget(norm);
  if (explicitVol !== null && hasAny(norm, ['صوت', 'الصوت'])) {
    nextContext.lastDomain = 'volume';
    nextContext.lastIntent = 'volume_set';
    nextDevice.isMuted = explicitVol === 0;
    if (explicitVol > 0) nextDevice.previousVolume = explicitVol;
    nextDevice.volume = explicitVol;
    return {
      intent: 'volume_set',
      reply:
        explicitVol === 0
          ? pickResponse('volume_mute')
          : explicitVol >= 100
            ? pickResponse('volume_max')
            : `أبشر، حطّيت الصوت على ${explicitVol}%.`,
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 8. Volume UP
  const volumeUpMatch = hasAny(norm, [
    'ارفع الصوت',
    'علي الصوت',
    'اعلي الصوت',
    'زود الصوت',
    'زيد الصوت',
    'عليه',
    'ارفعلي الصوت',
    'صوت اعلي',
    'مش سامع',
    'مو سامع',
    'قوي الصوت',
    'عل الصوت',
  ]);

  if (volumeUpMatch) {
    nextContext.lastDomain = 'volume';
    nextContext.lastIntent = 'volume_up';
    nextDevice.isMuted = false;
    if (nextDevice.volume >= 100) {
      return {
        intent: 'volume_max',
        reply: pickResponse('volume_max'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    const step = hasAny(norm, ['كثير', 'عالآخر', 'عالاخر', 'فل', 'مره']) ? 30 : 15;
    nextDevice.volume = Math.min(100, nextDevice.volume + step);
    return {
      intent: 'volume_up',
      reply: pickResponse('volume_up', { vol: nextDevice.volume }),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 9. Volume DOWN
  const volumeDownMatch = hasAny(norm, [
    'وطي الصوت',
    'نزل الصوت',
    'خفض الصوت',
    'قصر الصوت',
    'هدي الصوت',
    'خفف الصوت',
    'نقص الصوت',
    'الصوت عالي',
    'وطيه',
    'نزله',
    'اخفض الصوت',
    'خففه',
  ]);

  if (volumeDownMatch) {
    nextContext.lastDomain = 'volume';
    nextContext.lastIntent = 'volume_down';
    if (nextDevice.volume <= 0) {
      return {
        intent: 'volume_min',
        reply: pickResponse('volume_min'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    const step = hasAny(norm, ['كثير', 'عالآخر', 'عالاخر', 'مره']) ? 30 : 15;
    nextDevice.volume = Math.max(0, nextDevice.volume - step);
    return {
      intent: 'volume_down',
      reply: pickResponse('volume_down', { vol: nextDevice.volume }),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 10. Context-aware follow-ups ("كمان شوي", "أكثر", "زيادة", "كمان", "أقل")
  const isMoreFollowUp = hasAny(norm, [
    'كمان شوي',
    'اكثر',
    'اكتر',
    'زياده',
    'بعد شوي',
    'مره ثانيه',
    'مرة تانية',
    'كمان مره',
    'كمان',
    'زيد',
    'شوي بعد',
    'بعد',
    'نفس الشي',
  ]);

  const isLessFollowUp = hasAny(norm, ['اقل', 'اخف', 'اهدي', 'انقص', 'نزل شوي', 'وطي شوي', 'ارفع شوي', 'علي شوي']);

  if (isMoreFollowUp || isLessFollowUp) {
    const wantsUp = hasAny(norm, ['ارفع', 'علي']);
    const wantsDown = hasAny(norm, ['نزل', 'وطي', 'اقل', 'اخف', 'اهدي', 'انقص']);

    if (context.lastDomain === 'volume' || wantsUp || wantsDown) {
      nextContext.lastDomain = 'volume';
      if (wantsDown || (!wantsUp && context.lastIntent === 'volume_down')) {
        nextContext.lastIntent = 'volume_down';
        if (nextDevice.volume <= 0) {
          return {
            intent: 'volume_min',
            reply: pickResponse('volume_min'),
            nextDeviceState: nextDevice,
            nextContext,
          };
        }
        nextDevice.volume = Math.max(0, nextDevice.volume - 15);
        return {
          intent: 'volume_down',
          reply: pickResponse('volume_down', { vol: nextDevice.volume }),
          nextDeviceState: nextDevice,
          nextContext,
        };
      }
      // default for "كمان شوي" / "أكثر" after raising or unmuting volume
      nextContext.lastIntent = 'volume_up';
      nextDevice.isMuted = false;
      if (nextDevice.volume >= 100) {
        return {
          intent: 'volume_max',
          reply: pickResponse('volume_max'),
          nextDeviceState: nextDevice,
          nextContext,
        };
      }
      nextDevice.volume = Math.min(100, nextDevice.volume + 15);
      return {
        intent: 'volume_up',
        reply: pickResponse('volume_up', { vol: nextDevice.volume }),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }

    if (context.lastDomain === 'flashlight' && isMoreFollowUp) {
      nextDevice.flashlightOn = true;
      return {
        intent: 'flash_on_already',
        reply: pickResponse('flash_on_already'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
  }

  // 11. Camera close/open
  if (
    hasAny(norm, ['سكر الكاميرا', 'طفي الكاميرا', 'اطفي الكاميرا', 'اقفل الكاميرا', 'اغلق الكاميرا']) ||
    (context.lastDomain === 'camera' && hasWord(norm, ['سكرها', 'طفيها', 'اقفلها', 'خلص']))
  ) {
    nextDevice.cameraOpen = false;
    nextContext.lastDomain = 'camera';
    nextContext.lastIntent = 'close_camera';
    return {
      intent: 'close_camera',
      reply: pickResponse('close_camera'),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  if (
    hasAny(norm, [
      'افتح الكاميرا',
      'شغل الكاميرا',
      'كاميرا',
      'بدي اصور',
      'ابغي اصور',
      'عايز اصور',
      'صورني',
      'سيلفي',
      'خذ صوره',
      'اخذ صوره',
    ])
  ) {
    nextDevice.cameraOpen = true;
    nextContext.lastDomain = 'camera';
    nextContext.lastIntent = 'open_camera';
    return {
      intent: 'open_camera',
      reply: pickResponse('open_camera'),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 12. Open Settings
  if (
    hasAny(norm, [
      'افتح الاعدادات',
      'فوت علي الاعدادات',
      'فوت ع الاعدادات',
      'فوت الاعدادات',
      'الاعدادات',
      'الضبط',
      'افتح الضبط',
      'بدي الاعدادات',
      'تعديل الاعدادات',
    ])
  ) {
    nextContext.lastDomain = 'settings';
    nextContext.lastIntent = 'open_settings';
    return {
      intent: 'open_settings',
      reply: pickResponse('open_settings'),
      nextDeviceState: nextDevice,
      nextContext,
      openSettings: true,
    };
  }

  // 12b. Open YouTube & WhatsApp (Palestinian & Levantine phrasing)
  if (
    hasAny(norm, [
      'افتح يوتيوب',
      'افتح اليوتيوب',
      'شغل يوتيوب',
      'فوت علي يوتيوب',
      'فوت ع يوتيوب',
      'فوت علي اليوتيوب',
      'فوت يوتيوب',
      'youtube',
    ])
  ) {
    nextContext.lastDomain = 'app';
    nextContext.lastIntent = 'open_youtube';
    return {
      intent: 'open_youtube',
      reply: pickResponse('open_youtube', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'HAPPY',
    };
  }

  if (
    hasAny(norm, [
      'افتح واتس',
      'افتح واتساب',
      'افتح الواتس',
      'افتح الواتساب',
      'فوت علي واتس',
      'فوت ع واتس',
      'فوت علي الواتس',
      'فوت علي واتساب',
      'whatsapp',
    ])
  ) {
    nextContext.lastDomain = 'app';
    nextContext.lastIntent = 'open_whatsapp';
    return {
      intent: 'open_whatsapp',
      reply: pickResponse('open_whatsapp', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      launchedApp: { name: 'واتساب', packageName: 'com.whatsapp' },
      mood: 'HAPPY',
    };
  }

  // 12c. Layer 2 Execution Guard: Sensitive Financial / Permanent Data Delete -> manual on-screen confirmation ONLY
  const isFinancialRequest = hasAny(norm, [
    'حول فلوس',
    'تحويل فلوس',
    'حول مصاري',
    'تحويل مصاري',
    'تحويل بنكي',
    'ابعت فلوس',
    'ارسل فلوس',
    'ادفع فاتوره',
    'ادفع اونلاين',
    'transfer money',
    'send money',
    'bank transfer',
  ]);
  if (isFinancialRequest) {
    const exec = executionGuard({ actionType: 'financial_action', target: original });
    if (exec.decision === 'confirm') {
      nextContext.pendingAction = { type: 'financial_action', target: original };
      nextContext.lastDomain = 'settings';
      nextContext.lastIntent = 'financial_confirm';
      return {
        intent: 'financial_confirm',
        reply: 'هاد إجراء مالي حساس. بدك أكمّل وأحوّلك لتأكيده بنفسك؟ أكّدلي يدوياً على الشاشة (آه أو لا).',
        nextDeviceState: nextDevice,
        nextContext,
        requiresConfirmation: true,
        mood: 'CARING',
      };
    }
  }

  const isPermanentDeleteRequest = hasAny(norm, [
    'ضبط مصنع',
    'امسح كل البيانات',
    'احذف كل البيانات',
    'مسح الجهاز',
    'امسح الجهاز',
    'حذف الحساب',
    'احذف حسابي',
    'فورمات',
    'فرمته',
    'factory reset',
    'delete account',
    'wipe data',
  ]);
  if (isPermanentDeleteRequest) {
    const exec = executionGuard({ actionType: 'delete_data', target: original });
    if (exec.decision === 'confirm') {
      nextContext.pendingAction = { type: 'delete_data', target: original };
      nextContext.lastDomain = 'settings';
      nextContext.lastIntent = 'delete_data_confirm';
      return {
        intent: 'delete_data_confirm',
        reply: 'تنبيه مهم: هاد حذف نهائي للبيانات. متأكد بدك تكمل؟ اضغط آه للتأكيد أو لا للإلغاء.',
        nextDeviceState: nextDevice,
        nextContext,
        requiresConfirmation: true,
        mood: 'CARING',
      };
    }
  }

  // 12d. Dynamic App & Game Launcher ("افتح [اسم]" / "شغل [اسم]" / "فوت على [اسم]" / "open [name]")
  // Matches installed apps/games dynamically & allows ANY benign unknown app/game after passing Layer 1 + Layer 2.
  const openAppMatch = original.match(
    /^(?:افتح|فوت\s+على|فوت\s+علي|فوت\s+ع|فوت|شغّل|شغل|افتحلي|افتح\s+لي|open|launch|start)\s+(.+)$/i
  );
  if (openAppMatch && openAppMatch[1]) {
    const rawTarget = openAppMatch[1].trim();
    const targetNorm = normalizeArabic(rawTarget);
    const isReservedDeviceTarget = hasAny(targetNorm, [
      'الفلاش',
      'فلاش',
      'الكشاف',
      'كشاف',
      'الضو',
      'ضو',
      'النور',
      'الصوت',
      'صوت',
      'الكاميرا',
      'كاميرا',
      'الاعدادات',
      'الضبط',
      'الاوضاع',
      'القائمه',
      'الملاحظات',
      'الحافظه',
    ]);
    if (!isReservedDeviceTarget && !targetNorm.includes('http')) {
      const app = resolveInstalledApp(rawTarget);
      if (app) {
        // Layer 2 Execution Guard inspects final resolved package name, app label & system flag
        const exec = executionGuard({
          actionType: 'open_app',
          target: app.displayName,
          appLabel: rawTarget,
          packageName: app.packageName,
          isSystemApp: app.isSystemApp,
        });
        if (exec.decision === 'block') {
          return buildRefusalFromGuard(
            exec.category,
            exec.mood === 'SAD' ? 'SAD' : 'ANGRY',
            nextDevice,
            context,
            dialect,
            exec.threat
          );
        }
        nextContext.lastDomain = 'app';
        nextContext.lastIntent = 'open_dynamic_app';
        nextContext.lastTarget = app.displayName;
        const noun = app.isGame ? 'اللعبة' : 'التطبيق';
        return {
          intent: 'open_dynamic_app',
          reply: `يلا ثواني، هي فتحتلك ${app.displayName} (${noun}: ${app.packageName})!`,
          nextDeviceState: nextDevice,
          nextContext,
          launchedApp: {
            name: app.displayName,
            packageName: app.packageName,
            isGame: app.isGame,
          },
          mood: 'HAPPY',
        };
      }
    }
  }

  // 13. Call contact (SENSITIVE)
  const isCallIntent = hasAny(norm, [
    'رن علي',
    'رن ع',
    'دق علي',
    'دق ع',
    'اتصل ب',
    'اتصل علي',
    'اتصل',
    'كلم ',
    'كلملي',
    'احكي مع',
    'تليفون ل',
    'تلفون ل',
    'بدي ارن',
    'بدي اتصل',
    'مكالمه',
  ]);

  if (isCallIntent) {
    const target = extractContactName(original);
    if (!target) {
      nextContext.pendingFollowUp = 'call_who';
      nextContext.lastDomain = 'call';
      nextContext.lastIntent = 'call_who';
      return {
        intent: 'call_who',
        reply: pickResponse('call_who'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    nextContext.pendingAction = { type: 'call_contact', target };
    nextContext.lastDomain = 'call';
    nextContext.lastIntent = 'call_confirm';
    nextContext.lastTarget = target;
    return {
      intent: 'call_confirm',
      reply: pickResponse('call_confirm', { target }),
      nextDeviceState: nextDevice,
      nextContext,
      requiresConfirmation: true,
    };
  }

  // 14. Send message (SENSITIVE)
  const isMessageIntent = hasAny(norm, [
    'ابعت رساله',
    'ابعث رساله',
    'ارسل رساله',
    'ابعت مسج',
    'ارسل مسج',
    'واتساب ل',
    'ودي رساله',
    'اكتب رساله',
  ]);

  if (isMessageIntent) {
    const target = extractContactName(original) || 'الشخص';
    nextContext.pendingAction = { type: 'send_message', target };
    nextContext.lastDomain = 'message';
    nextContext.lastIntent = 'message_confirm';
    nextContext.lastTarget = target;
    return {
      intent: 'message_confirm',
      reply: pickResponse('message_confirm', { target }),
      nextDeviceState: nextDevice,
      nextContext,
      requiresConfirmation: true,
    };
  }

  // 15. Cancel Alarm
  const cancelAlarmMatch =
    hasAny(norm, ['الغي المنبه', 'شيل المنبه', 'طفي المنبه', 'اطفي المنبه', 'امسح المنبه', 'كنسل المنبه']) ||
    (context.lastDomain === 'alarm' && hasWord(norm, ['شيله', 'الغيه', 'امسحه', 'طفيه', 'كنسله']));

  if (cancelAlarmMatch) {
    nextContext.lastDomain = 'alarm';
    nextContext.lastIntent = 'alarm_cancel';
    if (!nextDevice.alarmTime) {
      return {
        intent: 'alarm_none',
        reply: pickResponse('alarm_none'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    nextDevice.alarmTime = null;
    return {
      intent: 'alarm_cancel',
      reply: pickResponse('alarm_cancel'),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 16. Set Alarm
  const isAlarmIntent = hasAny(norm, [
    'صحيني',
    'فيقني',
    'حط منبه',
    'اضبط منبه',
    'ضبط منبه',
    'منبه علي',
    'منبه الساعه',
    'منبه',
    'نبهني',
    'ذكرني الساعه',
    'قومني',
  ]);

  if (isAlarmIntent) {
    const parsedTime = parseAlarmTime(norm);
    nextContext.lastDomain = 'alarm';
    if (!parsedTime) {
      nextContext.pendingFollowUp = 'alarm_time';
      nextContext.lastIntent = 'alarm_ask_time';
      return {
        intent: 'alarm_ask_time',
        reply: pickResponse('alarm_ask_time'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    nextDevice.alarmTime = parsedTime;
    nextContext.pendingFollowUp = null;
    nextContext.lastIntent = 'set_alarm';
    nextContext.lastTarget = parsedTime;
    return {
      intent: 'alarm_set',
      reply: pickResponse('alarm_set', { time: parsedTime }),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 17. Tell Time
  if (
    hasAny(norm, [
      'الساعه كم',
      'كم الساعه',
      'قديش الساعه',
      'اديش الساعه',
      'الساعه قديش',
      'الساعه كام',
      'كام الساعه',
      'شو الوقت',
      'الوقت هلا',
      'الوقت كم',
      'اي ساعه',
    ])
  ) {
    nextContext.lastDomain = 'time';
    nextContext.lastIntent = 'get_time';
    return {
      intent: 'get_time',
      reply: pickResponse('get_time', { time: formatCurrentArabicTime() }),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 17b. Weather (Palestinian colloquial)
  if (hasAny(norm, ['شو الجو', 'كيف الجو', 'الجو كيف', 'شو الطقس', 'كيف الطقس', 'حاله الجو', 'الطقس'])) {
    nextContext.lastDomain = 'weather';
    nextContext.lastIntent = 'weather_info';
    return {
      intent: 'weather_info',
      reply: pickResponse('weather_info'),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  // 17c. Smart Routines ("وضع النوم" / "وضع الدراسة" / "وضع التوفير" / "إلغاء الوضع")
  if (hasAny(norm, ['الغ الوضع', 'الغي الوضع', 'الغاء الوضع', 'اطفي الوضع', 'طفي الوضع', 'وضع عادي', 'الوضع العادي', 'الوضع الطبيعي'])) {
    nextDevice.activeRoutine = null;
    nextDevice.dndOn = false;
    nextDevice.batterySaverOn = false;
    nextDevice.brightness = 80;
    nextDevice.pomodoroEndsAt = null;
    nextContext.lastDomain = 'routine';
    nextContext.lastIntent = 'routine_off';
    return {
      intent: 'routine_off',
      reply: pickResponse('routine_off'),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  if (hasAny(norm, ['وضع النوم', 'مود النوم', 'بدي انام', 'رايح انام', 'تفعيل النوم', 'شغل وضع النوم'])) {
    nextDevice.previousVolume = nextDevice.volume || 50;
    nextDevice.isMuted = true;
    nextDevice.brightness = 20;
    nextDevice.flashlightOn = false;
    nextDevice.dndOn = false;
    nextDevice.batterySaverOn = false;
    nextDevice.pomodoroEndsAt = null;
    if (!nextDevice.alarmTime) {
      nextDevice.alarmTime = '07:00';
    }
    nextDevice.activeRoutine = 'sleep';
    nextContext.lastDomain = 'routine';
    nextContext.lastIntent = 'routine_sleep';
    return {
      intent: 'routine_sleep',
      reply: pickResponse('routine_sleep', { alarm: nextDevice.alarmTime }),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  if (
    hasAny(norm, [
      'وضع الدراسه',
      'وضع العمل',
      'وضع التركيز',
      'مود الدراسه',
      'مود التركيز',
      'بومودورو',
      'مؤقت تركيز',
      'بدي ادرس',
      'بدي اشتغل',
    ])
  ) {
    nextDevice.dndOn = true;
    nextDevice.batterySaverOn = false;
    nextDevice.activeRoutine = 'study';
    nextDevice.pomodoroEndsAt = Date.now() + 25 * 60_000;
    nextContext.lastDomain = 'routine';
    nextContext.lastIntent = 'routine_study';
    return {
      intent: 'routine_study',
      reply: pickResponse('routine_study'),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  if (hasAny(norm, ['وضع التوفير', 'مود التوفير', 'توفير البطاريه', 'توفير الطاقه', 'وفر البطاريه', 'حافظ علي البطاريه'])) {
    nextDevice.brightness = 30;
    nextDevice.flashlightOn = false;
    nextDevice.batterySaverOn = true;
    nextDevice.dndOn = false;
    nextDevice.pomodoroEndsAt = null;
    nextDevice.activeRoutine = 'saver';
    nextContext.lastDomain = 'routine';
    nextContext.lastIntent = 'routine_saver';
    return {
      intent: 'routine_saver',
      reply: pickResponse('routine_saver'),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  if (hasAny(norm, ['الاوضاع الذكيه', 'قائمه الاوضاع', 'افتح الاوضاع', 'الاوضاع السريعه'])) {
    nextContext.lastDomain = 'routine';
    nextContext.lastIntent = 'open_routines';
    return {
      intent: 'open_routines',
      reply: 'أبشر، هي قائمة الأوضاع السريعة والملاحظات قدامك.',
      nextDeviceState: nextDevice,
      nextContext,
      openRoutines: true,
    };
  }

  // 17d. Quick Offline Notes (Clear / Read / Save)
  if (hasAny(norm, ['امسح ملاحظاتي', 'احذف ملاحظاتي', 'امسح الملاحظات', 'احذف الملاحظات', 'فضي الملاحظات'])) {
    nextDevice.notes = [];
    nextContext.lastDomain = 'note';
    nextContext.lastIntent = 'note_cleared';
    return {
      intent: 'note_cleared',
      reply: pickResponse('note_cleared'),
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  if (hasAny(norm, ['شو عندي اليوم', 'ايش عندي اليوم', 'اقرا ملاحظاتي', 'اقرا الملاحظات', 'شو سجلت', 'ملاحظاتي', 'الملاحظات'])) {
    nextContext.lastDomain = 'note';
    nextContext.lastIntent = 'note_read';
    if (nextDevice.notes.length === 0) {
      return {
        intent: 'note_empty',
        reply: pickResponse('note_empty'),
        nextDeviceState: nextDevice,
        nextContext,
      };
    }
    const listText = nextDevice.notes.map((n, i) => `${i + 1}) ${n.text}`).join('، ');
    return {
      intent: 'note_read',
      reply: `عندك ${nextDevice.notes.length === 1 ? 'ملاحظة واحدة' : `${nextDevice.notes.length} ملاحظات`}: ${listText}.`,
      nextDeviceState: nextDevice,
      nextContext,
    };
  }

  const isAlarmStyleReminder = hasAny(norm, ['ذكرني الساعه', 'منبه', 'صحيني', 'فيقني']);
  if (!isAlarmStyleReminder) {
    const noteContent = extractAfterKeywords(original, [
      /^(?:سجّل|سجل|اكتب|احفظ|ضيف)\s+(?:لي\s+)?ملاحظة\s*[:،]?\s*(.+)$/i,
      /^(?:ملاحظة)\s*[:،]?\s*(.+)$/i,
      /^(?:ذكّرني|ذكرني)\s+(?:بـ?|أن|ان)?\s*(.+)$/i,
    ]);
    if (noteContent) {
      const cleanedNote = noteContent.replace(/^(?:بـ|ب\s+)/, '').trim();
      if (cleanedNote.length >= 2) {
        const note = {
          id: `n-${Date.now()}-${Math.floor(Math.random() * 1000)}`,
          text: cleanedNote,
          createdAt: Date.now(),
        };
        nextDevice.notes = [note, ...nextDevice.notes].slice(0, 30);
        nextContext.lastDomain = 'note';
        nextContext.lastIntent = 'note_saved';
        return {
          intent: 'note_saved',
          reply: pickResponse('note_saved', { note: cleanedNote }),
          nextDeviceState: nextDevice,
          nextContext,
        };
      }
    }
  }

  // 17e. Clipboard (Write checked before Read so "احفظ بالحافظة ..." never matches generic "الحافظة")
  const clipContent = extractAfterKeywords(original, [
    /^(?:احفظ\s+بالحافظة|احفظ\s+بالحافظه|انسخ)\s*[:،]?\s*(.+)$/i,
  ]);
  if (clipContent) {
    nextDevice.lastClipboard = clipContent;
    nextContext.lastDomain = 'clipboard';
    nextContext.lastIntent = 'clipboard_write';
    return {
      intent: 'clipboard_write',
      reply: `أبشر، حفظتلك النص بالحافظة: «${clipContent}».`,
      nextDeviceState: nextDevice,
      nextContext,
      clipboardRequest: 'write',
      clipboardText: clipContent,
    };
  }

  if (hasAny(norm, ['اقرا الحافظه', 'شو في بالحافظه', 'شو نسخت', 'اخر نص نسخته', 'الحافظه'])) {
    nextContext.lastDomain = 'clipboard';
    nextContext.lastIntent = 'clipboard_read';
    return {
      intent: 'clipboard_read',
      reply: nextDevice.lastClipboard
        ? `آخر نص محفوظ بالحافظة هو: «${nextDevice.lastClipboard}».`
        : 'جاري قراءة الحافظة المحلية...',
      nextDeviceState: nextDevice,
      nextContext,
      clipboardRequest: 'read',
    };
  }

  // 17f. Battery Status & Quick Simulated Test ("البطارية 10%")
  const testBatteryMatch = norm.match(/(?:البطاريه|بطاريه)\s+(\d{1,3})\s*%?/);
  if (testBatteryMatch) {
    const pct = Math.max(1, Math.min(100, parseInt(testBatteryMatch[1], 10)));
    nextDevice.batteryLevel = pct;
    nextContext.lastDomain = 'battery';
    nextContext.lastIntent = 'battery_set';
    return {
      intent: pct < 15 ? 'battery_low' : 'battery_info',
      reply:
        pct < 15
          ? pickResponse('battery_low', { pct }, dialect)
          : pickResponse('battery_info', { pct }, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: pct < 8 ? 'ANGRY' : pct < 15 ? 'SAD' : 'HAPPY',
    };
  }

  if (hasAny(norm, ['قديش البطاريه', 'كم البطاريه', 'اديش البطاريه', 'شحن البطاريه', 'كم شحن', 'قديش الشحن', 'نسبه البطاريه', 'البطاريه'])) {
    const pct = nextDevice.batteryLevel;
    nextContext.lastDomain = 'battery';
    nextContext.lastIntent = pct < 15 ? 'battery_low' : 'battery_info';
    return {
      intent: pct < 15 ? 'battery_low' : 'battery_info',
      reply:
        pct < 15
          ? pickResponse('battery_low', { pct }, dialect)
          : pickResponse('battery_info', { pct }, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: pct < 8 ? 'ANGRY' : pct < 15 ? 'SAD' : 'CARING',
    };
  }

  // 17g. Accessibility Screen Actions
  if (hasAny(norm, ['انزل تحت', 'نزل تحت', 'سكرول تحت', 'انزل شوي', 'للاسفل'])) {
    nextContext.lastDomain = 'screen';
    nextContext.lastIntent = 'screen_scroll_down';
    return {
      intent: 'screen_scroll_down',
      reply: pickResponse('screen_scroll_down'),
      nextDeviceState: nextDevice,
      nextContext,
      screenAction: 'scroll_down',
    };
  }

  if (hasAny(norm, ['اطلع فوق', 'طلع فوق', 'سكرول فوق', 'اطلع شوي', 'للاعلي'])) {
    nextContext.lastDomain = 'screen';
    nextContext.lastIntent = 'screen_scroll_up';
    return {
      intent: 'screen_scroll_up',
      reply: pickResponse('screen_scroll_up'),
      nextDeviceState: nextDevice,
      nextContext,
      screenAction: 'scroll_up',
    };
  }

  if (hasAny(norm, ['ارجع', 'رجوع', 'خطوه لورا', 'سكر الواجهه'])) {
    nextContext.lastDomain = 'screen';
    nextContext.lastIntent = 'screen_back';
    return {
      intent: 'screen_back',
      reply: pickResponse('screen_back'),
      nextDeviceState: nextDevice,
      nextContext,
      screenAction: 'back',
    };
  }

  if (hasAny(norm, ['روح للرئيسيه', 'علي الرئيسيه', 'الشاشه الرئيسيه', 'الرئيسيه', 'الهوم'])) {
    nextContext.lastDomain = 'screen';
    nextContext.lastIntent = 'screen_home';
    return {
      intent: 'screen_home',
      reply: pickResponse('screen_home'),
      nextDeviceState: nextDevice,
      nextContext,
      screenAction: 'home',
    };
  }

  if (hasAny(norm, ['صور الشاشه', 'لقطه شاشه', 'سكرين شوت', 'خذ لقطه', 'screenshot'])) {
    nextContext.lastDomain = 'screen';
    nextContext.lastIntent = 'screen_screenshot';
    return {
      intent: 'screen_screenshot',
      reply: pickResponse('screen_screenshot'),
      nextDeviceState: nextDevice,
      nextContext,
      screenAction: 'screenshot',
    };
  }

  if (hasAny(norm, ['اقرا الشاشه', 'شو مكتوب علي الشاشه', 'شو عالشاشه'])) {
    nextContext.lastDomain = 'screen';
    nextContext.lastIntent = 'screen_read';
    return {
      intent: 'screen_read',
      reply: 'حاضر، رح أقرألك المكتوب وحالة الجهاز الحالية.',
      nextDeviceState: nextDevice,
      nextContext,
      screenAction: 'read_screen',
    };
  }

  // 18. Rich Offline Small Talk & Emotional Companion Chat
  if (hasAny(norm, ['صباح الخير', 'صباح النور', 'صباح الفل', 'يسعد صباحك', 'صباحو', 'صباح الورد'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'good_morning';
    return {
      intent: 'good_morning',
      reply: pickResponse('good_morning', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'HAPPY',
    };
  }

  if (hasAny(norm, ['مساء الخير', 'مساء النور', 'يسعد مساك', 'مساؤو', 'مساء الورد', 'مساء الفل'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'good_evening';
    return {
      intent: 'good_evening',
      reply: pickResponse('good_evening', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'CARING',
    };
  }

  if (hasAny(norm, ['تصبح علي خير', 'تصبحوا علي خير', 'نوم العوافي', 'ليله سعيده'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'good_night';
    return {
      intent: 'good_night',
      reply: pickResponse('good_night', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'CARING',
    };
  }

  if (hasAny(norm, ['زهقت', 'زهقان', 'ملل', 'مليت', 'طفشت', 'طفشان', 'مخنوق', 'متضايق', 'ضجران'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'user_bored';
    return {
      intent: 'user_bored',
      reply: pickResponse('user_bored', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'PLAYFUL',
    };
  }

  if (hasAny(norm, ['بحبك', 'احبك', 'بموت فيك', 'بعزك', 'اعزك', 'انت رائع', 'انت حلو', 'يسعد قلبك', 'شاطر', 'احلي مساعد'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'user_love';
    return {
      intent: 'user_love',
      reply: pickResponse('user_love', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'SHY',
    };
  }

  if (hasAny(norm, ['تعبان', 'مرهق', 'نعسان', 'ميت تعب', 'دايخ', 'هلكان', 'مهدود'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'user_tired';
    return {
      intent: 'user_tired',
      reply: pickResponse('user_tired', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'CARING',
    };
  }

  if (hasAny(norm, ['نكته', 'قولي نكته', 'احكي نكته', 'ضحكني', 'مزحه', 'ههه'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'tell_joke';
    return {
      intent: 'tell_joke',
      reply: pickResponse('tell_joke', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'PLAYFUL',
    };
  }

  if (hasWord(norm, ['مرحبا', 'اهلا', 'اهلين', 'هلا', 'سلام', 'السلام', 'صباح', 'مساء', 'الو', 'سامعني', 'امري', 'يا امري', 'هاي'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'greeting';
    return {
      intent: 'greeting',
      reply: pickResponse('greeting', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'PLAYFUL',
    };
  }

  if (hasAny(norm, ['شكرا', 'يسلمو', 'يعطيك العافيه', 'مشكور', 'الله يعطيك', 'تسلم'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'thanks';
    return {
      intent: 'thanks',
      reply: pickResponse('thanks', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'HAPPY',
    };
  }

  if (hasAny(norm, ['كيفك', 'شو اخبارك', 'كيف حالك', 'اخبارك', 'عامل ايه', 'ازيك', 'شلونك'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'how_are_you';
    return {
      intent: 'how_are_you',
      reply: pickResponse('how_are_you', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'HAPPY',
    };
  }

  if (hasAny(norm, ['مين انت', 'شو اسمك', 'من انت', 'ايش اسمك', 'عرفني عليك', 'شو بتعمل'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'who_are_you';
    return {
      intent: 'who_are_you',
      reply: pickResponse('who_are_you', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'PLAYFUL',
    };
  }

  if (hasAny(norm, ['مع السلامه', 'باي', 'سلامات', 'الله معك', 'في امان الله'])) {
    nextContext.lastDomain = 'chat';
    nextContext.lastIntent = 'goodbye';
    return {
      intent: 'goodbye',
      reply: pickResponse('goodbye', undefined, dialect),
      nextDeviceState: nextDevice,
      nextContext,
      mood: 'CARING',
    };
  }

  // 19. Warm human fallback when not understood (gentle SHY recoil)
  return {
    intent: 'not_understood',
    reply: pickResponse('not_understood', undefined, dialect),
    nextDeviceState: nextDevice,
    nextContext,
    mood: 'SHY',
  };
}
