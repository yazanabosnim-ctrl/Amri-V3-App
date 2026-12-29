import { ChangeEvent, useRef, useState } from 'react';
import {
  Accessibility,
  Bot,
  Download,
  Heart,
  ImagePlus,
  Languages,
  RotateCcw,
  ShieldCheck,
  Timer,
  Trash2,
  Users,
  Volume2,
  Wifi,
  WifiOff,
  X,
} from 'lucide-react';
import {
  AmriLangMode,
  AmriSettings,
  AvatarSide,
  AvatarSize,
  AvatarStyle,
} from '../types/amri';
import { AmriAppIcon } from './AmriAppIcon';
import { CrystalAvatarOrb } from './CrystalAvatarOrb';
import { AvatarLiveStage, AvatarStylePreview } from './VoiceOrb';

interface SettingsSheetProps {
  open: boolean;
  isOnline: boolean;
  settings: AmriSettings;
  onChange: (next: AmriSettings) => void;
  onResetSession: () => void;
  onClose: () => void;
}

const DIALECT_OPTIONS: Array<{ value: string; label: string; code: string }> = [
  { value: 'ar-PS', label: 'فلسطيني / شامي', code: 'ar-PS' },
  { value: 'ar-EG', label: 'مصري', code: 'ar-EG' },
  { value: 'ar-SA', label: 'خليجي', code: 'ar-SA' },
  { value: 'ar-LB', label: 'لبناني', code: 'ar-LB' },
];

const LANG_OPTIONS: Array<{ value: AmriLangMode; label: string }> = [
  { value: 'auto', label: 'عربي + English' },
  { value: 'en', label: 'English فقط' },
  { value: 'other', label: 'إملاء بلغة الهاتف' },
];

const AVATAR_STYLES: Array<{ value: AvatarStyle; label: string; sub: string }> = [
  { value: 'robot', label: 'روبوت مستقبلي', sub: 'جسم كامل + مشي وجري' },
  { value: 'orb', label: 'كرة طاقة حية', sub: 'نبض وذيل ضوئي' },
  { value: 'wave', label: 'موجة صوتية', sub: 'حلقات متناغمة' },
  { value: 'core', label: 'نجمة نيون ذكية', sub: 'مدار دوّار' },
];

const AVATAR_SIZES: Array<{ value: AvatarSize; label: string }> = [
  { value: 'small', label: 'صغير' },
  { value: 'medium', label: 'متوسط' },
  { value: 'large', label: 'كبير' },
];

const AVATAR_SIDES: Array<{ value: AvatarSide; label: string }> = [
  { value: 'right', label: 'يمين الشاشة' },
  { value: 'left', label: 'يسار الشاشة' },
];

const MOTION_MODES: Array<{ value: 'idle' | 'walk' | 'run'; label: string }> = [
  { value: 'idle', label: 'وقوف' },
  { value: 'walk', label: 'مشي' },
  { value: 'run', label: 'جري' },
];

const COPYRIGHT_TEXT = 'تطوير: يزن نزار فايز أبو سنيمة © 2026';
const MAX_UPLOAD_BYTES = 5 * 1024 * 1024; // 5 MB raw file limit

function resizeImageToDataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error('read_failed'));
    reader.onload = () => {
      const src = typeof reader.result === 'string' ? reader.result : '';
      if (!src) {
        reject(new Error('empty_result'));
        return;
      }
      const img = new Image();
      img.onerror = () => reject(new Error('decode_failed'));
      img.onload = () => {
        const maxSide = 256;
        const scale = Math.min(1, maxSide / Math.max(img.width || 1, img.height || 1));
        const targetW = Math.max(1, Math.round(img.width * scale));
        const targetH = Math.max(1, Math.round(img.height * scale));
        const canvas = document.createElement('canvas');
        canvas.width = targetW;
        canvas.height = targetH;
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          reject(new Error('canvas_unavailable'));
          return;
        }
        ctx.drawImage(img, 0, 0, targetW, targetH);
        const outputType = file.type === 'image/png' ? 'image/png' : 'image/jpeg';
        const dataUrl =
          outputType === 'image/png'
            ? canvas.toDataURL('image/png')
            : canvas.toDataURL('image/jpeg', 0.86);
        resolve(dataUrl);
      };
      img.src = src;
    };
    reader.readAsDataURL(file);
  });
}

export function SettingsSheet({
  open,
  isOnline,
  settings,
  onChange,
  onResetSession,
  onClose,
}: SettingsSheetProps) {
  const [notice, setNotice] = useState<string>('');
  const [avatarNotice, setAvatarNotice] = useState<string>('');
  const [hybridNotice, setHybridNotice] = useState<string>('');
  const [motionMode, setMotionMode] = useState<'idle' | 'walk' | 'run'>('walk');
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  if (!open) return null;

  const handleUploadImage = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;

    if (!file.type.startsWith('image/')) {
      setAvatarNotice('يرجى اختيار ملف صورة صالح (PNG أو JPG أو WebP).');
      return;
    }
    if (file.size > MAX_UPLOAD_BYTES) {
      setAvatarNotice('حجم الصورة كبير جداً (الحد الأقصى 5 ميجابايت).');
      return;
    }

    try {
      const dataUrl = await resizeImageToDataUrl(file);
      onChange({
        ...settings,
        avatarCustomImage: dataUrl,
        avatarStyle: 'custom',
      });
      setAvatarNotice('تم حفظ صورتك المخصصة وتطبيقها على المجسم فوراً.');
    } catch {
      setAvatarNotice('تعذّرت قراءة الصورة. جرّب صورة أخرى.');
    }
  };

  const handleRemoveCustomImage = () => {
    onChange({
      ...settings,
      avatarCustomImage: null,
      avatarStyle: settings.avatarStyle === 'custom' ? 'robot' : settings.avatarStyle,
    });
    setAvatarNotice('تمت إزالة الصورة المخصصة والعودة إلى الأشكال الحية.');
  };

  const handleCheckOfflinePack = () => {
    if (isOnline) {
      setHybridNotice(
        'النظام الآن متصل (أونلاين SpeechRecognizer). في تطبيق أندرويد يتحقق الزر من وجود مجلد vosk-model-ar ويفتح شاشة تحميل حزمة اللغة العربية أوفلاين عند الحاجة.'
      );
    } else {
      setHybridNotice(
        'أنت الآن بدون إنترنت: ينتقل التطبيق تلقائياً إلى محرك Vosk أوفلاين (المسار على أندرويد: Android/data/com.amri.app/files/vosk-model-ar).'
      );
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/75 backdrop-blur-sm p-0 sm:p-4 animate-soft-fade-in"
      role="dialog"
      aria-modal="true"
      aria-labelledby="amri-settings-title"
      onClick={onClose}
    >
      <div
        className="w-full sm:max-w-lg max-h-[90vh] overflow-y-auto rounded-t-3xl sm:rounded-3xl bg-[#0D1322] border border-white/10 p-6 shadow-2xl text-right"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="flex items-center justify-between pb-4 border-b border-white/[0.08]">
          <h2 id="amri-settings-title" className="text-lg font-medium text-slate-100 font-display">
            الإعدادات
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="إغلاق الإعدادات"
            className="min-w-[44px] min-h-[44px] -ms-2 flex items-center justify-center rounded-full text-slate-400 hover:text-white hover:bg-white/[0.06] transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="py-5 space-y-6">
          {/* 1. App Icon & Custom Avatar Image */}
          <section className="space-y-3.5" aria-labelledby="sec-app-icon">
            <h3 id="sec-app-icon" className="text-sm font-medium text-slate-100">
              أيقونة التطبيق وصورة المجسم
            </h3>

            <div className="flex items-center gap-4">
              <div className="shrink-0 flex items-center gap-2.5">
                <AmriAppIcon size={58} className="shrink-0 shadow-lg rounded-2xl" />
                {settings.avatarCustomImage && (
                  <CrystalAvatarOrb
                    src={settings.avatarCustomImage}
                    alt="صورة المجسم الحالية"
                    accentHex="#38BDF8"
                    accentLight="#7DD3FC"
                    interactive={false}
                    size="xs"
                    className="w-12 h-12 shrink-0"
                  />
                )}
              </div>
              <div className="min-w-0 flex-1">
                <p dir="ltr" className="text-sm font-medium text-slate-100 text-right">
                  Amri | أَمْرِي
                </p>
                <p className="text-xs text-slate-400 mt-0.5 leading-relaxed">
                  الأيقونة الرسمية مع إمكانية رفع صورة مخصصة للمجسم تُحفظ محلياً فقط.
                </p>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2.5">
              <input
                ref={fileInputRef}
                type="file"
                accept="image/*"
                onChange={(e) => void handleUploadImage(e)}
                className="sr-only"
                aria-label="رفع صورة مخصصة للمجسم"
              />
              <button
                type="button"
                onClick={() => fileInputRef.current?.click()}
                className="min-h-[44px] px-4 py-2 rounded-xl bg-sky-500/15 hover:bg-sky-500/25 border border-sky-400/35 text-xs font-medium text-sky-100 inline-flex items-center gap-2 transition-colors cursor-pointer whitespace-nowrap focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
              >
                <ImagePlus className="w-4 h-4 shrink-0" aria-hidden="true" />
                <span>{settings.avatarCustomImage ? 'تغيير صورة المجسم' : 'رفع صورة مخصصة'}</span>
              </button>

              {settings.avatarCustomImage && (
                <button
                  type="button"
                  onClick={handleRemoveCustomImage}
                  className="min-h-[44px] px-3.5 py-2 rounded-xl bg-white/[0.04] hover:bg-white/[0.08] border border-white/[0.08] text-xs font-medium text-slate-300 hover:text-white inline-flex items-center gap-1.5 transition-colors cursor-pointer whitespace-nowrap focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
                >
                  <Trash2 className="w-4 h-4 shrink-0" aria-hidden="true" />
                  <span>إزالة الصورة</span>
                </button>
              )}
            </div>

            {avatarNotice && (
              <p className="text-xs text-sky-200/90 leading-relaxed" role="status">
                {avatarNotice}
              </p>
            )}
          </section>

          <div className="h-px bg-white/[0.07]" />

          {/* 2. Living Avatar Section */}
          <section className="space-y-4" aria-labelledby="sec-living-avatar">
            <div className="flex items-center justify-between gap-4">
              <div className="flex items-start gap-2.5">
                <Bot className="w-5 h-5 text-sky-400 mt-0.5 shrink-0" aria-hidden="true" />
                <div>
                  <h3 id="sec-living-avatar" className="text-sm font-medium text-slate-100">
                    المجسم الحي (Floating Avatar)
                  </h3>
                  <p className="text-xs text-slate-400 mt-0.5">
                    رفيق حي يمشي ويجري ويتفاعل بمزاجه التلقائي فوق التطبيقات.
                  </p>
                </div>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={settings.avatarEnabled}
                onClick={() => {
                  const next = !settings.avatarEnabled;
                  onChange({ ...settings, avatarEnabled: next });
                  setNotice(
                    next
                      ? 'تم تفعيل المجسم العائم — اضغط عليه مرة للخجل، أو 3 مرات بسرعة ليغضب ويعاتبك!'
                      : 'تم إيقاف المجسم العائم.'
                  );
                }}
                className={`relative shrink-0 w-12 h-7 rounded-full transition-colors duration-200 cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 ${
                  settings.avatarEnabled ? 'bg-sky-500' : 'bg-slate-700'
                }`}
              >
                <span
                  className={`absolute top-1 w-5 h-5 rounded-full bg-white shadow transition-transform duration-200 ${
                    settings.avatarEnabled ? 'right-6' : 'right-1'
                  }`}
                />
              </button>
            </div>

            {/* Live Full-Body Motion Preview Stage */}
            <div className="space-y-2.5">
              <div className="flex items-center justify-between gap-2">
                <p className="text-xs font-medium text-slate-300">معاينة حية للحركة</p>
                <div className="inline-flex items-center gap-1 p-1 rounded-lg bg-white/[0.04]" role="tablist" aria-label="وضع حركة المعاينة">
                  {MOTION_MODES.map((m) => {
                    const active = motionMode === m.value;
                    return (
                      <button
                        key={m.value}
                        type="button"
                        role="tab"
                        aria-selected={active}
                        onClick={() => setMotionMode(m.value)}
                        className={`px-2.5 py-1 rounded-md text-[11px] font-medium transition-colors cursor-pointer whitespace-nowrap focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 ${
                          active
                            ? 'bg-sky-500/25 text-sky-100'
                            : 'text-slate-400 hover:text-slate-200'
                        }`}
                      >
                        {m.label}
                      </button>
                    );
                  })}
                </div>
              </div>

              <AvatarLiveStage
                styleVariant={settings.avatarStyle}
                sizeVariant={settings.avatarSize}
                side={settings.avatarSide}
                moveDurationMs={settings.moveDurationMs}
                customImage={settings.avatarCustomImage}
                motionMode={motionMode}
              />

              <p className="text-[11px] text-slate-400 text-center tabular-nums">
                {AVATAR_SIZES.find((s) => s.value === settings.avatarSize)?.label ?? 'متوسط'}
                <span aria-hidden="true"> · </span>
                {AVATAR_SIDES.find((s) => s.value === settings.avatarSide)?.label ?? 'يمين الشاشة'}
                <span aria-hidden="true"> · </span>
                {settings.moveDurationMs}ms
              </p>
            </div>

            {/* 4 Avatar shapes + Custom image picker */}
            <div className="space-y-2">
              <p className="text-xs font-medium text-slate-300">شكل المجسم</p>
              <div className="grid grid-cols-2 gap-2.5">
                {AVATAR_STYLES.map((item) => {
                  const active = settings.avatarStyle === item.value;
                  return (
                    <button
                      key={item.value}
                      type="button"
                      onClick={() => onChange({ ...settings, avatarStyle: item.value })}
                      className={`min-h-[104px] flex flex-col items-center justify-center gap-1.5 py-3 px-2 rounded-2xl border transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 ${
                        active
                          ? 'bg-sky-500/15 border-sky-400/50 text-sky-100'
                          : 'bg-white/[0.03] border-white/[0.07] text-slate-300 hover:bg-white/[0.06]'
                      }`}
                    >
                      <AvatarStylePreview
                        styleVariant={item.value}
                        active={active}
                        motionMode={motionMode}
                      />
                      <span className="text-xs font-medium">{item.label}</span>
                      <span className="text-[10px] text-slate-400">{item.sub}</span>
                    </button>
                  );
                })}
              </div>

              {/* 5th option: Custom Uploaded Photo */}
              <button
                type="button"
                onClick={() => {
                  if (settings.avatarCustomImage) {
                    onChange({ ...settings, avatarStyle: 'custom' });
                  } else {
                    fileInputRef.current?.click();
                  }
                }}
                className={`w-full min-h-[54px] px-3.5 py-2.5 rounded-2xl border flex items-center gap-3 transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 ${
                  settings.avatarStyle === 'custom'
                    ? 'bg-sky-500/15 border-sky-400/50 text-sky-100'
                    : 'bg-white/[0.03] border-white/[0.07] text-slate-300 hover:bg-white/[0.06]'
                }`}
              >
                <AvatarStylePreview
                  styleVariant="custom"
                  active={settings.avatarStyle === 'custom'}
                  customImage={settings.avatarCustomImage}
                />
                <div className="text-right min-w-0">
                  <p className="text-xs font-medium">صورة مخصصة للمجسم</p>
                  <p className="text-[10px] text-slate-400 mt-0.5">
                    {settings.avatarCustomImage
                      ? 'اضغط لتفعيل صورتك المرفوعة'
                      : 'اضغط لاختيار صورة من جهازك'}
                  </p>
                </div>
              </button>

              <p className="text-[11px] text-slate-400 leading-relaxed">
                يبدّل أَمْرِي تعابيره ومزاجه تلقائياً حسب التفاعل والمحادثة، ويدير عينيه ويرمش باستمرار.
              </p>
            </div>

            {/* Move duration slider (150ms – 1200ms) */}
            <div className="space-y-2">
              <div className="flex items-center justify-between text-xs">
                <label
                  htmlFor="amri-move-duration"
                  className="inline-flex items-center gap-1.5 text-slate-300"
                >
                  <Timer className="w-3.5 h-3.5 text-sky-400" aria-hidden="true" />
                  <span>زمن انتقال المجسم (السرعة)</span>
                </label>
                <span className="text-sky-300 tabular-nums">{settings.moveDurationMs}ms</span>
              </div>
              <input
                id="amri-move-duration"
                type="range"
                min="150"
                max="1200"
                step="50"
                value={settings.moveDurationMs}
                onChange={(e) =>
                  onChange({ ...settings, moveDurationMs: Number(e.target.value) })
                }
                className="amri-slider w-full cursor-pointer"
              />
            </div>

            {/* Avatar size segmented control */}
            <div className="space-y-2">
              <p className="text-xs font-medium text-slate-300">حجم المجسم العائم</p>
              <div className="grid grid-cols-3 gap-2">
                {AVATAR_SIZES.map((sz) => {
                  const active = settings.avatarSize === sz.value;
                  return (
                    <button
                      key={sz.value}
                      type="button"
                      onClick={() => onChange({ ...settings, avatarSize: sz.value })}
                      className={`min-h-[42px] px-2 py-1.5 rounded-xl text-xs font-medium transition-colors cursor-pointer whitespace-nowrap focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 ${
                        active
                          ? 'bg-sky-500/20 text-sky-200 border border-sky-400/40'
                          : 'bg-white/[0.03] text-slate-400 border border-white/[0.07] hover:text-slate-200'
                      }`}
                    >
                      {sz.label}
                    </button>
                  );
                })}
              </div>
            </div>

            {/* Default resting side */}
            <div className="space-y-2">
              <p className="text-xs font-medium text-slate-300">مكان التوقف الافتراضي</p>
              <div className="grid grid-cols-2 gap-2">
                {AVATAR_SIDES.map((sd) => {
                  const active = settings.avatarSide === sd.value;
                  return (
                    <button
                      key={sd.value}
                      type="button"
                      onClick={() => onChange({ ...settings, avatarSide: sd.value })}
                      className={`min-h-[42px] px-3 py-1.5 rounded-xl text-xs font-medium transition-colors cursor-pointer whitespace-nowrap focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 ${
                        active
                          ? 'bg-sky-500/20 text-sky-200 border border-sky-400/40'
                          : 'bg-white/[0.03] text-slate-400 border border-white/[0.07] hover:text-slate-200'
                      }`}
                    >
                      {sd.label}
                    </button>
                  );
                })}
              </div>
            </div>

            {/* Companion caring messages toggle */}
            <div className="flex items-center justify-between gap-4">
              <div className="flex items-start gap-2">
                <Heart className="w-4 h-4 text-teal-400 mt-0.5 shrink-0" aria-hidden="true" />
                <div>
                  <p className="text-xs font-medium text-slate-200">
                    رسائل الرفيق والاهتمام التلقائية
                  </p>
                  <p className="text-[11px] text-slate-400 mt-0.5">
                    يرمش ويبعث لك رسائل لطيفة إذا بقي خاملاً لفترة.
                  </p>
                </div>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={settings.companionCaringEnabled}
                onClick={() =>
                  onChange({
                    ...settings,
                    companionCaringEnabled: !settings.companionCaringEnabled,
                  })
                }
                className={`relative shrink-0 w-11 h-6 rounded-full transition-colors duration-200 cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 ${
                  settings.companionCaringEnabled ? 'bg-teal-500' : 'bg-slate-700'
                }`}
              >
                <span
                  className={`absolute top-0.5 w-5 h-5 rounded-full bg-white shadow transition-transform duration-200 ${
                    settings.companionCaringEnabled ? 'right-5' : 'right-0.5'
                  }`}
                />
              </button>
            </div>

            {/* Auto show over other apps */}
            <div className="flex items-center justify-between gap-4">
              <div>
                <p className="text-xs font-medium text-slate-200">
                  إظهار المجسم تلقائياً فوق التطبيقات الأخرى
                </p>
                <p className="text-[11px] text-slate-400 mt-0.5">
                  يختفي تلقائياً داخل التطبيق عند إيقاف هذا الخيار.
                </p>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={settings.avatarAutoShow}
                onClick={() => onChange({ ...settings, avatarAutoShow: !settings.avatarAutoShow })}
                className={`relative shrink-0 w-11 h-6 rounded-full transition-colors duration-200 cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 ${
                  settings.avatarAutoShow ? 'bg-sky-500' : 'bg-slate-700'
                }`}
              >
                <span
                  className={`absolute top-0.5 w-5 h-5 rounded-full bg-white shadow transition-transform duration-200 ${
                    settings.avatarAutoShow ? 'right-5' : 'right-0.5'
                  }`}
                />
              </button>
            </div>
          </section>

          <div className="h-px bg-white/[0.07]" />

          {/* 3. Hybrid Voice System Section */}
          <section className="space-y-3" aria-labelledby="sec-hybrid-voice">
            <div className="flex items-center justify-between gap-3">
              <h3 id="sec-hybrid-voice" className="text-sm font-medium text-slate-100">
                النظام الهجين للصوت
              </h3>
              <span
                className={`inline-flex items-center gap-1.5 text-xs font-medium ${
                  isOnline ? 'text-emerald-300' : 'text-amber-300'
                }`}
              >
                {isOnline ? (
                  <Wifi className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                ) : (
                  <WifiOff className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                )}
                <span>{isOnline ? 'متصل · SpeechRecognizer' : 'أوفلاين · Vosk تلقائياً'}</span>
              </span>
            </div>

            <p className="text-xs text-slate-400 leading-relaxed">
              عند وجود إنترنت يعمل التعرّف السحابي SpeechRecognizer (بدون مطالبة بتنزيل حزمة)، وعند الانقطاع يتحوّل تلقائياً إلى محرك Vosk أوفلاين.
            </p>

            <button
              type="button"
              onClick={handleCheckOfflinePack}
              className="w-full min-h-[44px] px-4 py-2 rounded-2xl bg-sky-500/15 hover:bg-sky-500/25 border border-sky-400/30 flex items-center gap-3 text-sm font-medium text-sky-100 transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
            >
              <Download className="w-5 h-5 text-sky-300 shrink-0" aria-hidden="true" />
              <span>فحص / تحميل حزمة الصوت العربية أوفلاين (Vosk)</span>
            </button>

            {hybridNotice && (
              <p className="text-xs text-sky-200/90 leading-relaxed px-1" role="status">
                {hybridNotice}
              </p>
            )}

            <div className="pt-1 space-y-2.5">
              <button
                type="button"
                onClick={() =>
                  setNotice('في تطبيق أندرويد، ينقلك هذا الزر مباشرةً لإعدادات إمكانية الوصول (Accessibility).')
                }
                className="w-full min-h-[44px] px-4 py-2 rounded-2xl bg-white/[0.05] hover:bg-white/[0.09] border border-white/[0.08] flex items-center gap-3 text-sm font-medium text-slate-100 transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
              >
                <Accessibility className="w-5 h-5 text-sky-400 shrink-0" aria-hidden="true" />
                <span>تفعيل إمكانية الوصول (Accessibility)</span>
              </button>

              <button
                type="button"
                onClick={() =>
                  setNotice('في تطبيق أندرويد، يطلب هذا الزر إذن قراءة جهات الاتصال (Contacts).')
                }
                className="w-full min-h-[44px] px-4 py-2 rounded-2xl bg-white/[0.05] hover:bg-white/[0.09] border border-white/[0.08] flex items-center gap-3 text-sm font-medium text-slate-100 transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
              >
                <Users className="w-5 h-5 text-sky-400 shrink-0" aria-hidden="true" />
                <span>السماح بجهات الاتصال (Contacts)</span>
              </button>

              {notice && (
                <p className="text-xs text-sky-200/90 leading-relaxed px-1 pt-0.5" role="status">
                  {notice}
                </p>
              )}
            </div>
          </section>

          <div className="h-px bg-white/[0.07]" />

          {/* 4. Dialect selection (Palestinian default) */}
          <section className="space-y-2.5" aria-labelledby="sec-dialect">
            <h3 id="sec-dialect" className="text-sm font-medium text-slate-100">
              لهجة التعرّف الصوتي
            </h3>
            <div className="grid grid-cols-2 gap-2">
              {DIALECT_OPTIONS.map((opt) => {
                const active = settings.recognitionLang === opt.value;
                return (
                  <button
                    key={opt.value}
                    type="button"
                    onClick={() => onChange({ ...settings, recognitionLang: opt.value })}
                    className={`min-h-[44px] px-3 py-2 text-xs font-medium rounded-xl transition-colors cursor-pointer flex items-center justify-between gap-2 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 ${
                      active
                        ? 'bg-sky-500/20 text-sky-200 border border-sky-400/40'
                        : 'bg-white/[0.03] text-slate-400 border border-white/[0.07] hover:text-slate-200 hover:bg-white/[0.06]'
                    }`}
                  >
                    <span className="truncate">{opt.label}</span>
                    <span dir="ltr" className="text-[10px] opacity-75 shrink-0 font-mono">
                      {opt.code}
                    </span>
                  </button>
                );
              })}
            </div>
          </section>

          <div className="h-px bg-white/[0.07]" />

          {/* 5. Language mode selection */}
          <section className="space-y-2.5" aria-labelledby="sec-lang">
            <div className="flex items-center gap-2 text-sm font-medium text-slate-100">
              <Languages className="w-4 h-4 text-sky-400" aria-hidden="true" />
              <h3 id="sec-lang">اللغة</h3>
            </div>
            <div className="space-y-1.5">
              {LANG_OPTIONS.map((opt) => {
                const active = settings.langMode === opt.value;
                return (
                  <button
                    key={opt.value}
                    type="button"
                    role="radio"
                    aria-checked={active}
                    onClick={() => onChange({ ...settings, langMode: opt.value })}
                    className={`w-full min-h-[44px] px-3.5 py-2 rounded-xl flex items-center gap-3 text-sm transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 ${
                      active
                        ? 'bg-sky-500/15 text-sky-100 border border-sky-400/35'
                        : 'bg-white/[0.02] text-slate-300 border border-white/[0.06] hover:bg-white/[0.05]'
                    }`}
                  >
                    <span
                      className={`w-4 h-4 rounded-full border flex items-center justify-center shrink-0 ${
                        active ? 'border-sky-400' : 'border-slate-500'
                      }`}
                      aria-hidden="true"
                    >
                      {active && <span className="w-2 h-2 rounded-full bg-sky-400" />}
                    </span>
                    <span>{opt.label}</span>
                  </button>
                );
              })}
            </div>
          </section>

          <div className="h-px bg-white/[0.07]" />

          {/* 6. Voice synthesis toggle & speech rate slider */}
          <section className="space-y-4" aria-labelledby="sec-voice">
            <div className="flex items-center justify-between gap-4">
              <div className="flex items-start gap-2.5">
                <Volume2 className="w-4 h-4 text-sky-400 mt-0.5 shrink-0" aria-hidden="true" />
                <div>
                  <h3 id="sec-voice" className="text-sm font-medium text-slate-100">
                    الرد الصوتي
                  </h3>
                  <p className="text-xs text-slate-400 mt-0.5">
                    ينطق أَمْرِي ردوده بصوت طبيعي بعد وقفة قصيرة.
                  </p>
                </div>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={settings.voiceEnabled}
                onClick={() => onChange({ ...settings, voiceEnabled: !settings.voiceEnabled })}
                className={`relative shrink-0 w-12 h-7 rounded-full transition-colors duration-200 cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 ${
                  settings.voiceEnabled ? 'bg-sky-500' : 'bg-slate-700'
                }`}
              >
                <span
                  className={`absolute top-1 w-5 h-5 rounded-full bg-white shadow transition-transform duration-200 ${
                    settings.voiceEnabled ? 'right-6' : 'right-1'
                  }`}
                />
              </button>
            </div>

            {settings.voiceEnabled && (
              <div className="space-y-2">
                <div className="flex items-center justify-between text-xs">
                  <label htmlFor="amri-voice-rate" className="text-slate-300">
                    سرعة النطق
                  </label>
                  <span className="text-slate-400 tabular-nums">{settings.voiceRate.toFixed(2)}×</span>
                </div>
                <input
                  id="amri-voice-rate"
                  type="range"
                  min="0.85"
                  max="1.25"
                  step="0.05"
                  value={settings.voiceRate}
                  onChange={(e) => onChange({ ...settings, voiceRate: Number(e.target.value) })}
                  className="amri-slider w-full cursor-pointer"
                />
              </div>
            )}
          </section>

          <div className="h-px bg-white/[0.07]" />

          {/* 7. Mandatory security notice (read-only) + clear memory */}
          <div className="flex items-center justify-between gap-3">
            <div className="flex items-center gap-2 text-xs text-slate-400 leading-relaxed">
              <ShieldCheck className="w-4 h-4 shrink-0 text-emerald-400" aria-hidden="true" />
              <span>الحماية والتأكيد للأوامر الحساسة مفعّلة إجبارياً داخل النظام.</span>
            </div>
            <button
              type="button"
              onClick={onResetSession}
              className="shrink-0 inline-flex items-center gap-1.5 min-h-[44px] px-3 py-2 rounded-xl text-xs text-slate-300 hover:text-white bg-white/[0.04] hover:bg-white/[0.08] border border-white/[0.08] transition-colors cursor-pointer whitespace-nowrap focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
            >
              <RotateCcw className="w-3.5 h-3.5" aria-hidden="true" />
              <span>مسح الذاكرة</span>
            </button>
          </div>

          <p className="pt-2 text-xs text-slate-500 text-center">{COPYRIGHT_TEXT}</p>
        </div>
      </div>
    </div>
  );
}
