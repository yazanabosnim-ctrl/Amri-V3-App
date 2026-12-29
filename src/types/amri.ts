export type OrbState = 'idle' | 'listening' | 'thinking' | 'speaking';

export type RoutineType = 'sleep' | 'study' | 'saver';

export interface QuickNote {
  id: string;
  text: string;
  createdAt: number;
}

export type ScreenActionType =
  | 'scroll_down'
  | 'scroll_up'
  | 'back'
  | 'home'
  | 'screenshot'
  | 'read_screen';

export interface DeviceState {
  flashlightOn: boolean;
  volume: number; // 0 to 100
  isMuted: boolean;
  previousVolume: number;
  brightness: number; // 10 to 100
  dndOn: boolean;
  batterySaverOn: boolean;
  activeRoutine: RoutineType | null;
  pomodoroEndsAt: number | null; // epoch ms
  batteryLevel: number; // 0 to 100
  alarmTime: string | null; // e.g. "07:00"
  cameraOpen: boolean;
  lastCall: string | null;
  lastMessageTo: string | null;
  notes: QuickNote[];
  lastClipboard: string | null;
}

export type PendingActionType =
  | 'call_contact'
  | 'send_message'
  | 'financial_action'
  | 'delete_data';

export interface PendingAction {
  type: PendingActionType;
  target: string;
  body?: string;
}

export type PendingFollowUp = 'call_who' | 'alarm_time' | null;

export type IntentDomain =
  | 'flashlight'
  | 'volume'
  | 'camera'
  | 'settings'
  | 'call'
  | 'message'
  | 'alarm'
  | 'time'
  | 'app'
  | 'weather'
  | 'routine'
  | 'note'
  | 'clipboard'
  | 'screen'
  | 'battery'
  | 'chat'
  | null;

export interface ConversationContext {
  lastDomain: IntentDomain;
  lastIntent: string | null;
  lastTarget: string | null;
  pendingAction: PendingAction | null;
  pendingFollowUp: PendingFollowUp;
  turnCount: number;
  consecutiveRefusals: number;
  cautionModeUntil: number | null;
}

export type AmriLangMode = 'auto' | 'en' | 'other';
export type AvatarStyle = 'robot' | 'orb' | 'wave' | 'core' | 'custom';
export type AvatarSize = 'small' | 'medium' | 'large';
export type AvatarSide = 'right' | 'left';
export type AvatarMood =
  | 'NORMAL'
  | 'HAPPY'
  | 'SHY'
  | 'ANGRY'
  | 'SAD'
  | 'PLAYFUL'
  | 'CARING';

export interface AmriSettings {
  langMode: AmriLangMode;
  voiceEnabled: boolean;
  voiceRate: number; // 0.85 to 1.25
  recognitionLang: string; // e.g. 'ar-PS', 'ar-EG', 'ar-SA', 'ar-LB'
  avatarEnabled: boolean;
  avatarStyle: AvatarStyle;
  avatarCustomImage: string | null; // data URL resized <= 256px stored locally
  avatarSize: AvatarSize;
  avatarAutoShow: boolean;
  avatarSide: AvatarSide;
  companionCaringEnabled: boolean;
  moveDurationMs: number; // 150 to 1200
}

export type BlockedThreatCategory =
  | 'spyware'
  | 'hacking'
  | 'adult_content'
  | 'data_theft';

export interface BlockedThreatInfo {
  appLabel: string;
  packageName: string;
  category: BlockedThreatCategory;
  threatTypeAr: string;
  impactAr: string;
  matchedSignature: string;
  warningTextAr: string;
}

export interface IntentResult {
  intent: string;
  reply: string;
  nextDeviceState: DeviceState;
  nextContext: ConversationContext;
  openSettings?: boolean;
  openRoutines?: boolean;
  requiresConfirmation?: boolean;
  isRefusal?: boolean;
  isError?: boolean;
  screenAction?: ScreenActionType;
  clipboardRequest?: 'read' | 'write';
  clipboardText?: string;
  launchedApp?: { name: string; packageName: string; isGame?: boolean };
  blockedThreat?: BlockedThreatInfo;
  mood?: AvatarMood;
}
