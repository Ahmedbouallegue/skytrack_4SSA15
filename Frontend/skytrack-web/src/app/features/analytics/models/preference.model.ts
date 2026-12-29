export interface UserPreference {
  id: string; userId: string; temperatureUnit: 'CELSIUS' | 'FAHRENHEIT'; language: string; alertsEnabled: boolean;
}
export type PreferenceRequest = Omit<UserPreference, 'id'>;
export type PersonalPreferenceRequest = Omit<PreferenceRequest, 'userId'>;
