import {
  AlarmClock,
  BatteryCharging,
  BatteryLow,
  BellOff,
  Flashlight,
  Leaf,
  Mail,
  Moon,
  NotebookPen,
  PhoneCall,
  SunMedium,
  Timer,
  Volume2,
  VolumeX,
} from 'lucide-react';
import { DeviceState } from '../types/amri';

interface DeviceStatusBarProps {
  device: DeviceState;
  pomodoroText?: string | null;
}

const ROUTINE_META = {
  sleep: {
    label: 'وضع النوم',
    icon: <Moon className="w-3.5 h-3.5 text-indigo-300" aria-hidden="true" />,
  },
  study: {
    label: 'وضع الدراسة',
    icon: <Timer className="w-3.5 h-3.5 text-emerald-300" aria-hidden="true" />,
  },
  saver: {
    label: 'وضع التوفير',
    icon: <Leaf className="w-3.5 h-3.5 text-amber-300" aria-hidden="true" />,
  },
} as const;

/**
 * Quiet, unboxed typographic readout of active local prototype states.
 * Zero pill badges, zero telemetry clutter.
 */
export function DeviceStatusBar({ device, pomodoroText }: DeviceStatusBarProps) {
  const items: Array<{ key: string; icon: React.ReactNode; text: string; highlight?: boolean; alert?: boolean }> = [];

  if (device.activeRoutine) {
    const meta = ROUTINE_META[device.activeRoutine];
    items.push({
      key: 'routine',
      icon: meta.icon,
      text: meta.label,
      highlight: true,
    });
  }

  if (pomodoroText) {
    items.push({
      key: 'pomodoro',
      icon: <Timer className="w-3.5 h-3.5 text-emerald-300" aria-hidden="true" />,
      text: `تركيز ${pomodoroText}`,
      highlight: true,
    });
  }

  if (device.flashlightOn) {
    items.push({
      key: 'flash',
      icon: <Flashlight className="w-3.5 h-3.5 text-amber-300" aria-hidden="true" />,
      text: 'الفلاش شغّال',
      highlight: true,
    });
  }

  items.push({
    key: 'volume',
    icon: device.isMuted ? (
      <VolumeX className="w-3.5 h-3.5 text-slate-400" aria-hidden="true" />
    ) : (
      <Volume2 className="w-3.5 h-3.5 text-slate-400" aria-hidden="true" />
    ),
    text: device.isMuted ? 'صامت' : `الصوت ${device.volume}%`,
  });

  if (device.dndOn) {
    items.push({
      key: 'dnd',
      icon: <BellOff className="w-3.5 h-3.5 text-violet-300" aria-hidden="true" />,
      text: 'عدم إزعاج',
      highlight: true,
    });
  }

  if (device.batterySaverOn) {
    items.push({
      key: 'saver',
      icon: <Leaf className="w-3.5 h-3.5 text-amber-300" aria-hidden="true" />,
      text: 'توفير طاقة',
      highlight: true,
    });
  }

  if (device.brightness < 70) {
    items.push({
      key: 'brightness',
      icon: <SunMedium className="w-3.5 h-3.5 text-sky-300" aria-hidden="true" />,
      text: `السطوع ${device.brightness}%`,
    });
  }

  const isLowBattery = device.batteryLevel < 15;
  items.push({
    key: 'battery',
    icon: isLowBattery ? (
      <BatteryLow className="w-3.5 h-3.5 text-rose-400" aria-hidden="true" />
    ) : (
      <BatteryCharging className="w-3.5 h-3.5 text-slate-400" aria-hidden="true" />
    ),
    text: `البطارية ${device.batteryLevel}%`,
    alert: isLowBattery,
  });

  if (device.alarmTime) {
    items.push({
      key: 'alarm',
      icon: <AlarmClock className="w-3.5 h-3.5 text-sky-300" aria-hidden="true" />,
      text: `منبّه ${device.alarmTime}`,
      highlight: true,
    });
  }

  if (device.notes.length > 0) {
    items.push({
      key: 'notes',
      icon: <NotebookPen className="w-3.5 h-3.5 text-sky-300" aria-hidden="true" />,
      text:
        device.notes.length === 1
          ? 'ملاحظة واحدة'
          : device.notes.length === 2
            ? 'ملاحظتان'
            : `${device.notes.length} ملاحظات`,
    });
  }

  if (device.lastCall) {
    items.push({
      key: 'call',
      icon: <PhoneCall className="w-3.5 h-3.5 text-emerald-300" aria-hidden="true" />,
      text: `آخر اتصال: ${device.lastCall}`,
    });
  }

  if (device.lastMessageTo) {
    items.push({
      key: 'msg',
      icon: <Mail className="w-3.5 h-3.5 text-sky-300" aria-hidden="true" />,
      text: `رسالة لـ ${device.lastMessageTo}`,
    });
  }

  return (
    <div
      className="flex flex-wrap items-center justify-center gap-x-3 gap-y-1.5 text-xs text-slate-400 tabular-nums max-w-xl"
      aria-label="حالة الجهاز المحلية"
    >
      {items.map((item, idx) => (
        <span key={item.key} className="inline-flex items-center gap-1.5 whitespace-nowrap">
          {idx > 0 && (
            <span className="text-slate-600 ms-1" aria-hidden="true">
              ·
            </span>
          )}
          {item.icon}
          <span
            className={
              item.alert
                ? 'text-rose-300 font-medium'
                : item.highlight
                  ? 'text-slate-200'
                  : 'text-slate-400'
            }
          >
            {item.text}
          </span>
        </span>
      ))}
    </div>
  );
}
