import { FormEvent, useState } from 'react';
import {
  BatteryLow,
  Leaf,
  Moon,
  NotebookPen,
  Plus,
  RotateCcw,
  Timer,
  Trash2,
  X,
} from 'lucide-react';
import { DeviceState, RoutineType } from '../types/amri';

interface QuickRoutinesSheetProps {
  open: boolean;
  device: DeviceState;
  pomodoroText: string | null;
  isLateNight: boolean;
  onActivateRoutine: (routine: RoutineType | 'off') => void;
  onAddNote: (text: string) => void;
  onDeleteNote: (id: string) => void;
  onClearNotes: () => void;
  onToggleTestLowBattery: () => void;
  onClose: () => void;
}

export function QuickRoutinesSheet({
  open,
  device,
  pomodoroText,
  isLateNight,
  onActivateRoutine,
  onAddNote,
  onDeleteNote,
  onClearNotes,
  onToggleTestLowBattery,
  onClose,
}: QuickRoutinesSheetProps) {
  const [noteDraft, setNoteDraft] = useState('');

  if (!open) return null;

  const handleSubmitNote = (e: FormEvent) => {
    e.preventDefault();
    const cleaned = noteDraft.trim();
    if (!cleaned) return;
    onAddNote(cleaned);
    setNoteDraft('');
  };

  const routines: Array<{
    id: RoutineType;
    title: string;
    desc: string;
    icon: React.ReactNode;
    activeClass: string;
  }> = [
    {
      id: 'sleep',
      title: 'وضع النوم',
      desc: 'كتم الصوت · سطوع 20% · إطفاء الكشاف · منبّه 07:00',
      icon: <Moon className="w-5 h-5 text-indigo-300" aria-hidden="true" />,
      activeClass: 'border-indigo-400/50 bg-indigo-500/15',
    },
    {
      id: 'study',
      title: 'وضع الدراسة / العمل',
      desc: pomodoroText
        ? `عدم الإزعاج مفعّل · متبقّي ${pomodoroText}`
        : 'عدم الإزعاج · مؤقت تركيز 25 دقيقة',
      icon: <Timer className="w-5 h-5 text-emerald-300" aria-hidden="true" />,
      activeClass: 'border-emerald-400/50 bg-emerald-500/15',
    },
    {
      id: 'saver',
      title: 'وضع التوفير',
      desc: 'سطوع 30% · إطفاء الكشاف · توفير الطاقة',
      icon: <Leaf className="w-5 h-5 text-amber-300" aria-hidden="true" />,
      activeClass: 'border-amber-400/50 bg-amber-500/15',
    },
  ];

  const isLowBattery = device.batteryLevel < 15;

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/70 backdrop-blur-sm p-0 sm:p-5 animate-soft-fade-in"
      role="dialog"
      aria-modal="true"
      aria-label="الأوضاع الذكية والملاحظات السريعة"
      onClick={onClose}
    >
      <div
        className="w-full max-w-md max-h-[88vh] overflow-y-auto rounded-t-3xl sm:rounded-3xl bg-[#0D1322] border border-white/[0.09] shadow-2xl p-5 sm:p-6 text-slate-100"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between pb-4 border-b border-white/[0.08]">
          <div>
            <h2 className="text-base font-semibold text-slate-100">الأوضاع السريعة وملاحظاتك</h2>
            <p className="text-xs text-slate-400 mt-0.5">
              تعمل محلياً بالكامل بدون إنترنت
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="إغلاق"
            className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-full text-slate-400 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Smart Routines */}
        <section className="mt-5">
          <div className="flex items-center justify-between mb-3">
            <h3 className="text-xs font-medium text-slate-400">الأوضاع الذكية</h3>
            {device.activeRoutine && (
              <button
                type="button"
                onClick={() => onActivateRoutine('off')}
                className="inline-flex items-center gap-1 text-xs text-sky-300 hover:text-sky-200 min-h-[32px] px-2 cursor-pointer"
              >
                <RotateCcw className="w-3.5 h-3.5" aria-hidden="true" />
                <span>إلغاء الوضع</span>
              </button>
            )}
          </div>
          <div className="flex flex-col gap-2.5">
            {routines.map((r) => {
              const isActive = device.activeRoutine === r.id;
              return (
                <button
                  key={r.id}
                  type="button"
                  onClick={() => onActivateRoutine(isActive ? 'off' : r.id)}
                  className={`w-full min-h-[60px] flex items-center gap-3.5 p-3.5 rounded-2xl border text-right transition-colors cursor-pointer ${
                    isActive
                      ? r.activeClass
                      : 'border-white/[0.08] bg-white/[0.03] hover:bg-white/[0.06]'
                  }`}
                >
                  <span className="w-10 h-10 rounded-xl bg-[#070B16] border border-white/[0.08] flex items-center justify-center shrink-0">
                    {r.icon}
                  </span>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-medium text-slate-100">{r.title}</p>
                    <p className="text-[11px] text-slate-400 mt-0.5 leading-relaxed">{r.desc}</p>
                  </div>
                </button>
              );
            })}
          </div>
        </section>

        {/* Quick Offline Notes */}
        <section className="mt-6 pt-5 border-t border-white/[0.08]">
          <div className="flex items-center justify-between mb-3">
            <h3 className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-400">
              <NotebookPen className="w-3.5 h-3.5" aria-hidden="true" />
              <span>الملاحظات السريعة ({device.notes.length})</span>
            </h3>
            {device.notes.length > 0 && (
              <button
                type="button"
                onClick={onClearNotes}
                className="text-xs text-rose-300 hover:text-rose-200 min-h-[32px] px-2 cursor-pointer"
              >
                مسح الكل
              </button>
            )}
          </div>

          <form onSubmit={handleSubmitNote} className="flex items-center gap-2">
            <input
              type="text"
              value={noteDraft}
              onChange={(e) => setNoteDraft(e.target.value)}
              placeholder="اكتب ملاحظة سريعة..."
              aria-label="إضافة ملاحظة سريعة"
              className="flex-1 min-h-[44px] rounded-xl bg-[#070B16] border border-white/[0.09] px-3.5 text-sm text-slate-100 placeholder:text-slate-500 focus:outline-none focus:border-sky-400/50"
            />
            <button
              type="submit"
              disabled={!noteDraft.trim()}
              aria-label="حفظ الملاحظة"
              className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-xl bg-sky-500/85 hover:bg-sky-400 text-[#070A12] disabled:bg-white/[0.06] disabled:text-slate-600 transition-colors cursor-pointer disabled:cursor-default"
            >
              <Plus className="w-4 h-4 stroke-[2.5]" />
            </button>
          </form>

          {device.notes.length === 0 ? (
            <p className="text-xs text-slate-500 mt-3 text-center py-2">
              لا توجد ملاحظات محفوظة بعد. جرّب قول: «سجّل ملاحظة اشتري خبز»
            </p>
          ) : (
            <ul className="mt-3 flex flex-col gap-2 max-h-40 overflow-y-auto">
              {device.notes.map((n) => (
                <li
                  key={n.id}
                  className="flex items-center justify-between gap-2 rounded-xl bg-white/[0.03] border border-white/[0.07] px-3.5 py-2.5 text-sm text-slate-200"
                >
                  <span className="flex-1 break-words leading-relaxed">{n.text}</span>
                  <button
                    type="button"
                    onClick={() => onDeleteNote(n.id)}
                    aria-label="حذف الملاحظة"
                    className="min-w-[36px] min-h-[36px] flex items-center justify-center rounded-lg text-slate-500 hover:text-rose-300 hover:bg-rose-500/10 transition-colors cursor-pointer shrink-0"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>

        {/* Proactive Context Awareness Check */}
        <section className="mt-6 pt-5 border-t border-white/[0.08]">
          <h3 className="text-xs font-medium text-slate-400 mb-3">الوعي بالسياق والبطارية</h3>
          <div className="flex items-center justify-between gap-3 rounded-2xl bg-white/[0.03] border border-white/[0.08] p-3.5">
            <div className="min-w-0">
              <p className="text-sm text-slate-200 inline-flex items-center gap-1.5">
                <BatteryLow
                  className={`w-4 h-4 ${isLowBattery ? 'text-rose-400' : 'text-slate-400'}`}
                  aria-hidden="true"
                />
                <span>البطارية {device.batteryLevel}%</span>
              </p>
              <p className="text-[11px] text-slate-400 mt-1">
                {isLateNight
                  ? 'وضع السهر الليلي الهادئ فعّال تلقائياً.'
                  : 'إضاءة نهارية عادية · يهدأ المزاج تلقائياً بعد 10 مساءً.'}
              </p>
            </div>
            <button
              type="button"
              onClick={onToggleTestLowBattery}
              className="min-h-[40px] px-3.5 rounded-xl bg-white/[0.06] hover:bg-white/[0.11] border border-white/[0.1] text-xs text-slate-200 transition-colors cursor-pointer whitespace-nowrap shrink-0"
            >
              {isLowBattery ? 'إرجاع 85%' : 'تجربة 10%'}
            </button>
          </div>

          <p className="mt-4 text-[11px] text-slate-500 text-center leading-relaxed">
            إيماءات المجسم العائم: ضغطة للاستماع · سحب لأعلى لكتم الصوت · ضغطة مطوّلة لهذه القائمة
          </p>
        </section>
      </div>
    </div>
  );
}
