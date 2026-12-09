export type Severity = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export interface Alert { id: string; cityId: number; type: string; severity: Severity; createdAt: string; }
export interface AlertRequest { cityId: number; type: string; severity: Severity; userIds: number[]; message: string | null; }
export interface AlertDetails {
  alert: Alert;
  city: { id: number; name: string; latitude: number; longitude: number; regionId: number } | null;
  notificationCount: number;
  readCount: number;
}
export interface Notification { id: string; alertId: string; userId: number; message: string; read: boolean; }
export interface NotifyUsersRequest { userIds: number[]; message: string | null; }
export interface UnreadCount { userId: number; unread: number; }

/** "1, 2" → [1, 2] ; "" → [] */
export function parseIds(text: string): number[] {
  return text.split(',').filter((s) => s.trim()).map(Number);
}
