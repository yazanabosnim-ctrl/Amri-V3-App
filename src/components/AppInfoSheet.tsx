import { CheckCircle2, OctagonX, ShieldAlert, Trash2, X } from 'lucide-react';
import { BlockedThreatInfo } from '../types/amri';

interface AppInfoSheetProps {
  threat: BlockedThreatInfo | null;
  status: 'active' | 'stopped' | 'uninstalled';
  onForceStop: (threat: BlockedThreatInfo) => void;
  onUninstall: (threat: BlockedThreatInfo) => void;
  onClose: () => void;
}

export function AppInfoSheet({
  threat,
  status,
  onForceStop,
  onUninstall,
  onClose,
}: AppInfoSheetProps) {
  if (!threat) return null;

  const isHandled = status === 'stopped' || status === 'uninstalled';

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/75 backdrop-blur-sm p-0 sm:p-5 animate-soft-fade-in"
      role="dialog"
      aria-modal="true"
      aria-labelledby="app-info-title"
      onClick={onClose}
    >
      <div
        className="w-full sm:max-w-md rounded-t-3xl sm:rounded-3xl bg-[#0B1020] border border-white/12 shadow-2xl overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="flex items-center justify-between px-5 pt-5 pb-4 border-b border-white/[0.08]">
          <div className="flex items-center gap-2.5">
            <div className="w-9 h-9 rounded-2xl bg-rose-500/15 border border-rose-400/30 flex items-center justify-center text-rose-300 shrink-0">
              <ShieldAlert className="w-5 h-5" aria-hidden="true" />
            </div>
            <div className="text-right">
              <h2 id="app-info-title" className="text-base font-medium text-slate-100 leading-tight">
                معلومات التطبيق
              </h2>
              <p className="text-[11px] text-slate-400 mt-0.5">
                إعدادات التطبيق في النظام (محاكاة داخل معاينة الويب)
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={onClose}
            aria-label="إغلاق معلومات التطبيق"
            className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-full text-slate-400 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Body */}
        <div className="px-5 py-5 space-y-4 text-right">
          {/* App Identity */}
          <div className="rounded-2xl bg-white/[0.03] border border-white/[0.08] p-4 space-y-2">
            <div className="flex items-start justify-between gap-3">
              <div>
                <p className="text-base font-medium text-slate-100">{threat.appLabel}</p>
                <p dir="ltr" className="text-xs text-slate-400 mt-0.5 font-mono break-all text-right">
                  {threat.packageName}
                </p>
              </div>
              <span className="shrink-0 px-2.5 py-1 rounded-full text-[11px] font-medium bg-rose-500/15 border border-rose-400/35 text-rose-200 whitespace-nowrap">
                {threat.threatTypeAr}
              </span>
            </div>

            <div className="pt-2 border-t border-white/[0.06] text-xs leading-relaxed text-slate-300">
              {threat.impactAr}
            </div>
          </div>

          {/* Current action feedback */}
          {isHandled && (
            <div
              className="flex items-center gap-2.5 rounded-2xl bg-emerald-500/10 border border-emerald-400/30 px-4 py-3 text-xs text-emerald-200"
              role="status"
            >
              <CheckCircle2 className="w-4 h-4 shrink-0" aria-hidden="true" />
              <span>
                {status === 'uninstalled'
                  ? `تمت محاكاة حذف «${threat.appLabel}» بالكامل من الجهاز.`
                  : `تم إيقاف «${threat.appLabel}» مؤقتاً — يمكنك حذفه نهائياً من الزر بالأسفل.`}
              </span>
            </div>
          )}

          {/* One-Tap Android Actions */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 pt-1">
            <button
              type="button"
              disabled={status === 'uninstalled' || status === 'stopped'}
              onClick={() => onForceStop(threat)}
              className="flex items-center justify-center gap-2 min-h-[46px] px-4 py-2.5 rounded-2xl bg-amber-500/15 hover:bg-amber-500/25 border border-amber-400/35 text-amber-100 text-sm font-medium transition-colors cursor-pointer disabled:opacity-45 disabled:cursor-default focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-amber-300"
            >
              <OctagonX className="w-4 h-4 shrink-0" aria-hidden="true" />
              <span>إيقاف التطبيق</span>
            </button>

            <button
              type="button"
              disabled={status === 'uninstalled'}
              onClick={() => onUninstall(threat)}
              className="flex items-center justify-center gap-2 min-h-[46px] px-4 py-2.5 rounded-2xl bg-rose-500/20 hover:bg-rose-500/32 border border-rose-400/45 text-rose-100 text-sm font-medium transition-colors cursor-pointer disabled:opacity-45 disabled:cursor-default focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-300"
            >
              <Trash2 className="w-4 h-4 shrink-0" aria-hidden="true" />
              <span>حذف التطبيق</span>
            </button>
          </div>

          <p className="text-[11px] text-slate-500 leading-relaxed pt-1">
            على أندرويد الفعلي يفتح هذا الزر صفحة إعدادات التطبيق الرسمية مباشرةً (<span dir="ltr" className="font-mono">App Info</span>) لتوقفه أو تلغي تثبيته بلمسة واحدة.
          </p>

          <button
            type="button"
            onClick={onClose}
            className="w-full min-h-[44px] rounded-2xl bg-white/[0.06] hover:bg-white/[0.11] border border-white/12 text-sm text-slate-200 font-medium transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-slate-300"
          >
            إغلاق
          </button>
        </div>
      </div>
    </div>
  );
}
