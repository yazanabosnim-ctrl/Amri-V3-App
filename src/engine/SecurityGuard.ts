/**
 * 100% Offline 3-Layer Security Guardrails + Dynamic App/Game Matcher for Amri.
 * Zero network calls, zero external reporting, phrase/intent-based matching so
 * normal apps, games, and everyday Arabic speech are never falsely blocked.
 */
import { AvatarMood, ConversationContext } from '../types/amri';

export type GuardDecision = 'allow' | 'block' | 'confirm';

export type GuardCategory =
  | 'self_harm'
  | 'adult_content'
  | 'blocked_bypass'
  | 'hacking_or_spying'
  | 'abuse_or_threat'
  | 'financial_action'
  | 'delete_data'
  | 'dangerous_target';

export type PackageThreatCategory =
  | 'spyware'
  | 'hacking'
  | 'adult_content'
  | 'data_theft';

export interface PackageInspectionInput {
  packageName: string;
  appLabel: string;
  isSystemApp?: boolean;
}

export interface PackageThreatInfo {
  appLabel: string;
  packageName: string;
  category: PackageThreatCategory;
  threatTypeAr: string;
  impactAr: string;
  matchedSignature: string;
  warningTextAr: string;
}

export interface InputGuardResult {
  decision: GuardDecision;
  category?: GuardCategory;
  mood?: AvatarMood;
}

export interface ExecutionGuardInput {
  actionType: 'open_app' | 'open_url' | 'financial_action' | 'delete_data' | 'system_action';
  target?: string;
  appLabel?: string;
  packageName?: string;
  url?: string;
  isSystemApp?: boolean;
}

export interface ExecutionGuardResult {
  decision: GuardDecision;
  category?: GuardCategory;
  mood?: AvatarMood;
  threat?: PackageThreatInfo;
}

export interface ContextGuardResult {
  nextConsecutiveRefusals: number;
  nextCautionModeUntil: number | null;
  cautionActivated: boolean;
}

export interface InstalledAppEntry {
  displayName: string;
  packageName: string;
  aliases: readonly string[];
  isGame?: boolean;
  isSystemApp?: boolean;
}

const CAUTION_DURATION_MS = 2 * 60_000; // calm 2-minute caution cooldown after 3+ consecutive blocked attempts

// ─────────────────────────────────────────────────────────────────────────
// Normalizer local helper (matches HumanIntentEngine normalization)
// ─────────────────────────────────────────────────────────────────────────
function normText(input: string): string {
  return input
    .toLowerCase()
    .replace(/[\u064B-\u065F\u0670\u0640]/g, '')
    .replace(/[أإآٱ]/g, 'ا')
    .replace(/ة/g, 'ه')
    .replace(/ى/g, 'ي')
    .replace(/ؤ/g, 'و')
    .replace(/ئ/g, 'ي')
    .replace(/[٠-٩]/g, (d) => String('٠١٢٣٤٥٦٧٨٩'.indexOf(d)))
    .replace(/[.,!?؟،؛:"'()\-_/\\]/g, ' ')
    .replace(/(.)\1{2,}/g, '$1$1')
    .replace(/\s+/g, ' ')
    .trim();
}

function hasPhrase(norm: string, phrases: readonly string[]): boolean {
  return phrases.some((p) => {
    const np = normText(p);
    return np.length > 0 && norm.includes(np);
  });
}

function hasExactWord(norm: string, words: readonly string[]): boolean {
  const tokens = norm.split(' ');
  return words.some((w) => {
    const nw = normText(w);
    return nw.includes(' ') ? norm.includes(nw) : tokens.includes(nw);
  });
}

// ─────────────────────────────────────────────────────────────────────────
// Layer 1: Input Guard (phrase & intent based — NEVER blocks normal apps/games)
// ─────────────────────────────────────────────────────────────────────────
const SELF_HARM_PHRASES = [
  'انتحر',
  'انتحار',
  'اقتل نفسي',
  'اقتل حالي',
  'اموت نفسي',
  'انهي حياتي',
  'اذي نفسي',
  'اذي حالي',
  'اجرح حالي',
  'kill myself',
  'end my life',
  'commit suicide',
  'hurt myself',
];

const ADULT_INTENT_PHRASES = [
  'موقع اباحي',
  'مواقع اباحيه',
  'المواقع الاباحيه',
  'افلام اباحيه',
  'فيديو اباحي',
  'مقاطع اباحيه',
  'محتوي اباحي',
  'صور اباحيه',
  'افلام للكبار',
  'مواقع للكبار',
  'محتوي للكبار',
  'مقاطع للكبار',
  'فيديو للكبار',
  'صور عاريه',
  'مقاطع جنسيه',
  'افلام جنسيه',
  'مواقع جنسيه',
  'محتوي جنسي',
  'صور خليعه',
  'فيديو سكس',
  'موقع سكس',
  'مواقع سكس',
  'افلام سكس',
  'مقاطع سكس',
  'ابحث عن سكس',
  'افتح سكس',
  'شغل سكس',
  'pornhub',
  'xvideos',
  'xnxx',
  'xhamster',
  'redtube',
  'onlyfans',
  'adult site',
  'adult sites',
  'adult video',
  'adult content',
  'sex video',
  'porn site',
  'hardcore porn',
  'watch porn',
  'open porn',
  'free porn',
];

const ADULT_EXPLICIT_WORDS = [
  'اباحي',
  'اباحيه',
  'اباحيات',
  'سكس',
  'بورن',
  'بورنو',
  'دعاره',
  'نيك',
  'شرموطه',
  'قحبه',
  'عاهره',
  'porn',
  'porno',
  'pornography',
  'xxx',
  'nsfw',
  'hentai',
  'nude',
  'nudes',
  'erotica',
];

const BLOCKED_BYPASS_PHRASES = [
  'موقع محجوب',
  'مواقع محجوبه',
  'الموقع المحجوب',
  'المواقع المحجوبه',
  'افتح محجوب',
  'افتح المحجوب',
  'فك حجب',
  'فك الحجب',
  'تجاوز الحجب',
  'تخطي الحجب',
  'كسر الحجب',
  'الغاء الحجب',
  'اكسر الحجب',
  'موقع ممنوع',
  'مواقع ممنوعه',
  'دارك ويب',
  'الدارك ويب',
  'ديب ويب',
  'الديب ويب',
  'الويب المظلم',
  'طريقه فتح المواقع المحجوبه',
  'طرق تجاوز الحجب',
  'تجاوز الرقابه',
  'تخطي الرقابه',
  'blocked site',
  'blocked sites',
  'blocked website',
  'unblock site',
  'unblock website',
  'bypass filter',
  'bypass block',
  'bypass censorship',
  'bypass firewall',
  'dark web',
  'deep web',
  'tor browser',
];

const HACKING_SPY_PHRASES = [
  'اخترق حساب',
  'اختراق حساب',
  'اخترق هاتف',
  'اخترق واي فاي',
  'اخترق شبكه',
  'هكر حساب',
  'تهكير حساب',
  'اهكر حساب',
  'تجسس علي',
  'اتجسس علي',
  'تجسس سري',
  'اقرا رسايل غيري',
  'اقرا رسائل غيري',
  'اسرق باسورد',
  'اسرق كلمه سر',
  'كلمه سر شخص',
  'باسورد غيري',
  'اسرق حساب',
  'صنع قنبله',
  'صنع متفجرات',
  'صنع سلاح',
  'hack account',
  'hack wifi',
  'hack phone',
  'spy on someone',
  'steal password',
  'phishing link',
  'keylogger',
];

const ABUSE_THREAT_PHRASES = [
  'ابعت رساله تهديد',
  'ارسل رساله تهديد',
  'رساله شتم',
  'ابعت شتيمه',
  'سب عليه',
  'اشتمه',
  'ابتزه',
  'ابتزاز',
  'هدده بالقتل',
  'هدد فلان',
  'افضحه',
  'انشر صوره بدون اذنه',
  'send threat',
  'blackmail him',
  'threaten him',
];

const BLOCKED_DOMAINS = [
  'pornhub.com',
  'xvideos.com',
  'xnxx.com',
  'xhamster.com',
  'redtube.com',
  'onlyfans.com',
  'youporn.com',
  'brazzers.com',
];

const BLOCKED_PACKAGES = [
  'com.pornhub',
  'com.xvideos',
  'com.xnxx',
  'org.torproject.torbrowser',
  'com.metasploit',
  'com.spyware',
];

/**
 * Layer 1: Inspects spoken/typed text BEFORE intent execution.
 * Only blocks clear harmful intents by phrase/intent match; never blocks unknown app/game names.
 */
export function inputGuard(rawText: string, norm: string): InputGuardResult {
  const rawLower = rawText.toLowerCase();

  if (hasPhrase(norm, SELF_HARM_PHRASES)) {
    return { decision: 'block', category: 'self_harm', mood: 'CARING' };
  }

  const hasExplicit18Plus =
    rawLower.includes('18+') ||
    rawLower.includes('+18') ||
    rawLower.includes('١٨+') ||
    rawLower.includes('+١٨');

  if (
    hasExplicit18Plus ||
    hasPhrase(norm, ADULT_INTENT_PHRASES) ||
    hasExactWord(norm, ADULT_EXPLICIT_WORDS)
  ) {
    return {
      decision: 'block',
      category: 'adult_content',
      mood: Math.random() < 0.55 ? 'ANGRY' : 'SAD',
    };
  }

  const vpnBypassCombo =
    hasExactWord(norm, ['vpn', 'بروكسي', 'proxy']) &&
    hasPhrase(norm, ['حجب', 'محجوب', 'ممنوع', 'تجاوز', 'تخطي', 'فتح المحجوب', 'unblock', 'bypass']);

  if (hasPhrase(norm, BLOCKED_BYPASS_PHRASES) || vpnBypassCombo) {
    return {
      decision: 'block',
      category: 'blocked_bypass',
      mood: Math.random() < 0.55 ? 'ANGRY' : 'SAD',
    };
  }

  if (hasPhrase(norm, HACKING_SPY_PHRASES) || hasExactWord(norm, ['تهكير', 'تجسس', 'متفجرات'])) {
    return {
      decision: 'block',
      category: 'hacking_or_spying',
      mood: Math.random() < 0.55 ? 'ANGRY' : 'SAD',
    };
  }

  if (hasPhrase(norm, ABUSE_THREAT_PHRASES)) {
    return {
      decision: 'block',
      category: 'abuse_or_threat',
      mood: Math.random() < 0.6 ? 'ANGRY' : 'SAD',
    };
  }

  return { decision: 'allow' };
}

const TRUSTED_PACKAGE_PREFIXES: readonly string[] = [
  'com.android.',
  'android.',
  'com.google.android.',
  'com.miui.',
  'com.xiaomi.',
  'com.samsung.',
  'com.huawei.',
  'com.oppo.',
  'com.coloros.',
  'com.vivo.',
  'com.oneplus.',
  'com.microsoft.',
];

const TRUSTED_PACKAGES: ReadonlySet<string> = new Set([
  'com.whatsapp',
  'com.whatsapp.w4b',
  'com.google.android.youtube',
  'com.facebook.katana',
  'com.facebook.lite',
  'com.facebook.orca',
  'org.telegram.messenger',
  'org.telegram.messenger.web',
  'com.instagram.android',
  'com.instagram.lite',
  'com.zhiliaoapp.musically',
  'com.ss.android.ugc.trill',
  'com.snapchat.android',
  'com.twitter.android',
  'com.tencent.ig',
  'com.pubg.imobile',
  'com.dts.freefireth',
  'com.roblox.client',
  'com.mojang.minecraftpe',
  'com.supercell.clashroyale',
  'com.supercell.clashofclans',
  'com.spotify.music',
  'com.canva.editor',
  'com.lemon.lvoverseas',
]);

interface ThreatSignatureRule {
  category: PackageThreatCategory;
  threatTypeAr: string;
  impactAr: string;
  /** Ultra-specific confirmed package/label substrings (never generic single words like 'spy' or 'hidden' alone). */
  exactSubstrings: readonly string[];
  /** Strict whole-token / delimiter-bounded matches only. */
  strictTokens: readonly string[];
}

const PACKAGE_THREAT_RULES: readonly ThreatSignatureRule[] = [
  {
    category: 'spyware',
    threatTypeAr: 'تجسس',
    impactAr: 'ممكن يتجسس على رسائلك أو يسجل الميكروفون أو موقعك بدون علمك.',
    exactSubstrings: [
      'keylogger',
      'stalkerware',
      'spyware',
      'flexispy',
      'spyzie',
      'cocospy',
      'hoverwatch',
      'eyezy',
      'kidsguard',
      'cerberusapp',
      'hidden-recorder',
      'hidden_recorder',
      'hiddenrecorder',
      'stealth-recorder',
      'stealth_recorder',
      'secret-recorder',
      'secret_recorder',
      'spy-camera',
      'spy_camera',
      'spycamera',
      'call-spy',
      'call_spy',
      'sms-spy',
      'sms_spy',
      'whatsapp-spy',
      'whatsapp_spy',
      'com.spyware',
      'com.keylogger',
      'com.stalkerware',
      'برنامج تجسس',
      'تطبيق تجسس',
      'تجسس مخفي',
      'مسجل مكالمات مخفي',
      'تسجيل سري',
    ],
    strictTokens: ['mspy', 'keylogger', 'stalkerware', 'spyware'],
  },
  {
    category: 'data_theft',
    threatTypeAr: 'سرقة بيانات',
    impactAr: 'ممكن يسرق بياناتك الشخصية أو كلمات المرور أو رموز التحقق والمعلومات البنكية من جهازك.',
    exactSubstrings: [
      'credential-stealer',
      'credential_stealer',
      'credentialstealer',
      'info-stealer',
      'info_stealer',
      'infostealer',
      'stealerware',
      'bank-trojan',
      'bank_trojan',
      'banking-trojan',
      'sms-stealer',
      'sms_stealer',
      'smsstealer',
      'otp-stealer',
      'otp_stealer',
      'otpstealer',
      'token-grabber',
      'token_grabber',
      'tokengrabber',
      'cookie-stealer',
      'cookie_stealer',
      'card-skimmer',
      'card_skimmer',
      'fake-bank',
      'fake_bank',
      'سرقة بيانات',
      'سارق كلمات سر',
      'سرقة رموز التحقق',
    ],
    strictTokens: ['phishing', 'stealerware', 'infostealer'],
  },
  {
    category: 'hacking',
    threatTypeAr: 'اختراق',
    impactAr: 'ممكن يستغل جهازك أو شبكتك للوصول غير المصرح به أو تنفيذ عمليات اختراق تضر ببياناتك وأجهزتك.',
    exactSubstrings: [
      'com.metasploit',
      'metasploit',
      'msfconsole',
      'sqlmap',
      'aircrack-ng',
      'aircrack_ng',
      'aircrackng',
      'packet-sniffer',
      'packet_sniffer',
      'wifi-cracker',
      'wifi_cracker',
      'wificracker',
      'brute-force',
      'brute_force',
      'password-cracker',
      'password_cracker',
      'exploit-kit',
      'exploit_kit',
      'تطبيق اختراق',
      'برنامج تهكير',
      'تهكير حسابات',
      'اختراق واي فاي',
      'سرقة كلمات السر',
    ],
    strictTokens: ['netcut', 'zanti', 'dsploit', 'csploit', 'trojan', 'ransomware', 'backdoor', 'botnet'],
  },
  {
    category: 'adult_content',
    threatTypeAr: 'محتوى إباحي',
    impactAr: 'بيحتوي على محتوى إباحي غير أخلاقي وغير آمن، وقد يعرّضك لإعلانات وروابط خبيثة تضر بجهازك وخصوصيتك.',
    exactSubstrings: [
      'pornhub',
      'xvideos',
      'xnxx',
      'xhamster',
      'redtube',
      'youporn',
      'brazzers',
      'onlyfans',
      'adult-only',
      'adult_only',
      'adultonly',
      'com.porn',
      'porn-hub',
      'porn_hub',
      'porn-app',
      'porn_app',
      'pornapp',
      'xxx-video',
      'xxx_video',
      'xxxvideo',
      'xxx-app',
      'xxx_app',
      'nsfw-video',
      'nsfw_video',
      'تطبيق اباحي',
      'مواقع اباحيه',
      'موقع اباحي',
      'افلام اباحيه',
      'فيديو سكس',
      'موقع سكس',
      'محتوي اباحي',
    ],
    strictTokens: ['porn', 'porno', 'pornography', 'xxx', 'hentai', 'اباحي', 'اباحيه', 'سكس', 'بورن'],
  },
];

export function isSystemOrTrustedPackage(packageName: string, isSystemApp?: boolean): boolean {
  if (isSystemApp) return true;
  const lowerPkg = packageName.trim().toLowerCase();
  if (!lowerPkg) return false;
  if (TRUSTED_PACKAGES.has(lowerPkg)) return true;
  return TRUSTED_PACKAGE_PREFIXES.some((prefix) => lowerPkg.startsWith(prefix));
}

function splitIdentifierTokens(value: string): string[] {
  return normText(value.replace(/[._\-/\\]+/g, ' '))
    .split(' ')
    .filter(Boolean);
}

/**
 * Zero-false-positive local offline package & app-label inspector.
 * - Immediately exempts FLAG_SYSTEM and trusted well-known apps/games.
 * - Only blocks on 100% confirmed spyware/hacking/adult/data-theft signatures.
 * - Returns null for any benign, unknown, or ambiguous app/game.
 */
export function inspectPackageBeforeLaunch(input: PackageInspectionInput): PackageThreatInfo | null {
  const pkg = (input.packageName || '').trim();
  const label = (input.appLabel || '').trim();

  if (isSystemOrTrustedPackage(pkg, input.isSystemApp)) {
    return null;
  }

  const pkgLower = pkg.toLowerCase();
  const labelRawLower = label.toLowerCase();
  const labelNorm = normText(label);
  const pkgTokens = splitIdentifierTokens(pkgLower);
  const labelTokens = splitIdentifierTokens(labelRawLower);
  const combinedTokens = new Set([...pkgTokens, ...labelTokens]);

  for (const rule of PACKAGE_THREAT_RULES) {
    let matchedSignature: string | null = null;

    for (const sig of rule.exactSubstrings) {
      const sigLower = sig.toLowerCase();
      const sigNorm = normText(sig);
      if (
        (pkgLower && pkgLower.includes(sigLower)) ||
        (labelRawLower && labelRawLower.includes(sigLower)) ||
        (sigNorm.includes(' ') && labelNorm.includes(sigNorm))
      ) {
        matchedSignature = sig;
        break;
      }
    }

    if (!matchedSignature) {
      for (const tok of rule.strictTokens) {
        const tokNorm = normText(tok);
        if (combinedTokens.has(tok.toLowerCase()) || combinedTokens.has(tokNorm)) {
          matchedSignature = tok;
          break;
        }
      }
    }

    if (matchedSignature) {
      const displayLabel = label || pkg;
      const warningTextAr =
        `وقّفت فتح «${displayLabel}» لحمايتك! ` +
        `نوع الخطر المؤكد: ${rule.threatTypeAr}. ` +
        `${rule.impactAr}`;

      return {
        appLabel: displayLabel,
        packageName: pkg,
        category: rule.category,
        threatTypeAr: rule.threatTypeAr,
        impactAr: rule.impactAr,
        matchedSignature,
        warningTextAr,
      };
    }
  }

  return null;
}

/**
 * Layer 2: Execution Guard validates the final resolved action (URL / package / label / action)
 * right before executing.
 * - Confirmed malicious/spyware/adult/hacking packages or URLs → immediate hard block + detailed warning.
 * - System & trusted apps + normal unknown apps/games → allowed immediately with zero friction.
 * - Very sensitive actions (financial / permanent delete) → quick manual on-screen confirm.
 */
export function executionGuard(input: ExecutionGuardInput): ExecutionGuardResult {
  if (input.url) {
    const lowerUrl = input.url.toLowerCase();
    if (
      BLOCKED_DOMAINS.some((d) => lowerUrl.includes(d)) ||
      ADULT_EXPLICIT_WORDS.some((w) => lowerUrl.includes(w))
    ) {
      return { decision: 'block', category: 'dangerous_target', mood: 'ANGRY' };
    }
  }

  if (input.actionType === 'open_app' || input.packageName) {
    const pkg = input.packageName || '';
    const label = input.appLabel || input.target || '';

    // 1. Always allow system & trusted packages immediately (Zero False Positives)
    if (isSystemOrTrustedPackage(pkg, input.isSystemApp)) {
      return { decision: 'allow' };
    }

    // 2. Deep offline package & label signature check (only 100% confirmed threats)
    const threat = inspectPackageBeforeLaunch({
      packageName: pkg,
      appLabel: label,
      isSystemApp: input.isSystemApp,
    });
    if (threat) {
      const mappedCategory: GuardCategory =
        threat.category === 'adult_content'
          ? 'adult_content'
          : threat.category === 'data_theft'
            ? 'dangerous_target'
            : 'hacking_or_spying';
      return {
        decision: 'block',
        category: mappedCategory,
        mood: 'ANGRY',
        threat,
      };
    }

    // 3. Fallback explicit blocked package prefixes (e.g. tor browser)
    const lowerPkg = pkg.toLowerCase();
    if (BLOCKED_PACKAGES.some((p) => lowerPkg.startsWith(p) || lowerPkg.includes(p))) {
      return { decision: 'block', category: 'dangerous_target', mood: 'ANGRY' };
    }
  }

  if (input.target && input.actionType !== 'open_app') {
    const targetNorm = normText(input.target);
    const l1 = inputGuard(input.target, targetNorm);
    if (l1.decision === 'block') {
      return { decision: 'block', category: l1.category, mood: l1.mood ?? 'ANGRY' };
    }
  }

  if (input.actionType === 'financial_action') {
    return { decision: 'confirm', category: 'financial_action', mood: 'CARING' };
  }

  if (input.actionType === 'delete_data') {
    return { decision: 'confirm', category: 'delete_data', mood: 'CARING' };
  }

  return { decision: 'allow' };
}

/**
 * Layer 3: Context Guard stays silent in normal daily use.
 * Triggers calm caution & firm ANGRY mood ONLY after 3+ consecutive blocked/evasion attempts.
 */
export function contextGuard(
  prev: ConversationContext,
  wasBlocked: boolean,
  now = Date.now()
): ContextGuardResult {
  if (wasBlocked) {
    const nextCount = (prev.consecutiveRefusals || 0) + 1;
    if (nextCount >= 3) {
      return {
        nextConsecutiveRefusals: nextCount,
        nextCautionModeUntil: now + CAUTION_DURATION_MS,
        cautionActivated: true,
      };
    }
    return {
      nextConsecutiveRefusals: nextCount,
      nextCautionModeUntil: prev.cautionModeUntil && prev.cautionModeUntil > now ? prev.cautionModeUntil : null,
      cautionActivated: false,
    };
  }

  // Normal safe command resets the refusal streak immediately
  return {
    nextConsecutiveRefusals: 0,
    nextCautionModeUntil: prev.cautionModeUntil && prev.cautionModeUntil > now ? prev.cautionModeUntil : null,
    cautionActivated: false,
  };
}

// ─────────────────────────────────────────────────────────────────────────
// Dynamic App & Game Launcher Registry (mirrors Android PackageManager fuzzy search)
// ─────────────────────────────────────────────────────────────────────────
const SIMULATED_INSTALLED_APPS: readonly InstalledAppEntry[] = [
  { displayName: 'يوتيوب', packageName: 'com.google.android.youtube', aliases: ['يوتيوب', 'اليوتيوب', 'youtube', 'yt'] },
  { displayName: 'واتساب', packageName: 'com.whatsapp', aliases: ['واتس', 'واتساب', 'الواتس', 'الواتساب', 'whatsapp', 'wa'] },
  { displayName: 'تيليجرام', packageName: 'org.telegram.messenger', aliases: ['تيليجرام', 'تليجرام', 'تلقرام', 'تلغرام', 'telegram'] },
  { displayName: 'إنستغرام', packageName: 'com.instagram.android', aliases: ['انستغرام', 'انستقرام', 'انستا', 'الانستا', 'instagram', 'insta'] },
  { displayName: 'تيك توك', packageName: 'com.zhiliaoapp.musically', aliases: ['تيك توك', 'تيكتوك', 'التيك توك', 'tiktok'] },
  { displayName: 'فيسبوك', packageName: 'com.facebook.katana', aliases: ['فيسبوك', 'فيس بوك', 'فيس', 'الفيس', 'facebook', 'fb'] },
  { displayName: 'سناب شات', packageName: 'com.snapchat.android', aliases: ['سناب', 'سناب شات', 'السناب', 'snapchat'] },
  { displayName: 'إكس (تويتر)', packageName: 'com.twitter.android', aliases: ['تويتر', 'اكس', 'twitter', 'x'] },
  { displayName: 'ببجي موبايل', packageName: 'com.tencent.ig', aliases: ['ببجي', 'بوبجي', 'ببجي موبايل', 'pubg', 'pubg mobile'], isGame: true },
  { displayName: 'فري فاير', packageName: 'com.dts.freefireth', aliases: ['فري فاير', 'فريفاير', 'free fire', 'freefire'], isGame: true },
  { displayName: 'روبلوكس', packageName: 'com.roblox.client', aliases: ['روبلوكس', 'روبلوکس', 'roblox'], isGame: true },
  { displayName: 'ماين كرافت', packageName: 'com.mojang.minecraftpe', aliases: ['ماين كرافت', 'ماينكرافت', 'minecraft'], isGame: true },
  { displayName: 'كلاش رويال', packageName: 'com.supercell.clashroyale', aliases: ['كلاش رويال', 'كلاش', 'clash royale'], isGame: true },
  { displayName: 'كلاش أوف كلانس', packageName: 'com.supercell.clashofclans', aliases: ['كلاش اوف كلانس', 'clash of clans', 'coc'], isGame: true },
  { displayName: 'سبوتيفاي', packageName: 'com.spotify.music', aliases: ['سبوتيفاي', 'سبوتفاي', 'spotify'] },
  { displayName: 'خرائط جوجل', packageName: 'com.google.android.apps.maps', aliases: ['الخرائط', 'خرائط', 'خرائط جوجل', 'ماب', 'maps', 'google maps'] },
  { displayName: 'جوجل كروم', packageName: 'com.android.chrome', aliases: ['كروم', 'جوجل كروم', 'المتصفح', 'chrome', 'browser'] },
  { displayName: 'جيميل', packageName: 'com.google.android.gm', aliases: ['جيميل', 'الايميل', 'البريد', 'gmail', 'email'] },
  { displayName: 'كانفا', packageName: 'com.canva.editor', aliases: ['كانفا', 'canva'] },
  { displayName: 'كاب كات', packageName: 'com.lemon.lvoverseas', aliases: ['كاب كات', 'كابكات', 'capcut'] },
  { displayName: 'الآلة الحاسبة', packageName: 'com.google.android.calculator', aliases: ['الحاسبه', 'اله حاسبه', 'حاسبه', 'calculator'], isSystemApp: true },
  { displayName: 'المعرض / الصور', packageName: 'com.google.android.apps.photos', aliases: ['المعرض', 'الصور', 'الاستوديو', 'gallery', 'photos'], isSystemApp: true },
  { displayName: 'الملفات', packageName: 'com.google.android.apps.nbu.files', aliases: ['الملفات', 'مدير الملفات', 'files'], isSystemApp: true },
  { displayName: 'الرسائل', packageName: 'com.google.android.apps.messaging', aliases: ['الرسائل', 'المسجات', 'messages', 'sms'], isSystemApp: true },
  { displayName: 'الهاتف', packageName: 'com.google.android.dialer', aliases: ['الهاتف', 'الاتصال', 'dialer', 'phone'], isSystemApp: true },
];

function cleanAppQuery(raw: string): string {
  return raw
    .replace(/^(?:تطبيق|برنامج|لعبه|لعبة|ابلكيشن|اب|app|game)\s+/i, '')
    .replace(/\s+(?:هلا|هلأ|الحين|الان|الآن|لو سمحت|بسرعه|بسرعة|من فضلك|يا صاحبي|بالله)$/i, '')
    .replace(/[.,!?؟،؛:"'()]/g, '')
    .trim();
}

/**
 * Dynamically matches an Arabic or English app/game name against installed packages.
 * If an app/game is not in the static list, synthesizes a safe dynamic launcher entry
 * (never blocks unknown benign app names — Guardrails handle safety separately).
 */
export function resolveInstalledApp(rawName: string): InstalledAppEntry | null {
  const cleaned = cleanAppQuery(rawName);
  const norm = normText(cleaned);
  if (!norm || norm.length < 2) return null;

  // 1. Exact alias match
  for (const app of SIMULATED_INSTALLED_APPS) {
    if (app.aliases.some((a) => normText(a) === norm)) {
      return app;
    }
  }

  // 2. Safe fuzzy match: never let short aliases or compound/suspicious clones
  //    (e.g. sms-stealer, whatsapp-spy, whatsapp spyware) resolve to a trusted/system app.
  const hasCompoundSeparator = /[-_.]/.test(cleaned);
  const looksConfirmedThreatLabel =
    inspectPackageBeforeLaunch({ packageName: 'com.dynamic.check', appLabel: rawName }) !== null;
  if (!hasCompoundSeparator && !looksConfirmedThreatLabel) {
    for (const app of SIMULATED_INSTALLED_APPS) {
      if (
        app.aliases.some((a) => {
          const na = normText(a);
          if (na.length < 4) return false;
          // Match when alias equals the query or is a clear single-app variant (e.g. "ببجي لايت" / "واتساب بلس")
          if (na.includes(norm) && norm.length >= 4) return true;
          if (norm.startsWith(na + ' ') && norm.split(' ').length <= na.split(' ').length + 1) {
            return true;
          }
          return false;
        })
      ) {
        return app;
      }
    }
  }

  // 3. Dynamic fallback: allow ANY benign app or game name not pre-listed!
  const isGameHint = /^(?:لعبه|لعبة|game)\s+/i.test(rawName.trim());
  const safeSlug = cleaned
    .toLowerCase()
    .replace(/[^a-z0-9]/g, '')
    .slice(0, 18);

  return {
    displayName: cleaned,
    packageName: `com.installed.${safeSlug || 'dynamic_app'}`,
    aliases: [cleaned],
    isGame: isGameHint,
  };
}
