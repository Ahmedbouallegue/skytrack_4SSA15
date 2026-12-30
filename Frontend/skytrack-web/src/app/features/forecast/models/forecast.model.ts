export interface WeatherDetail { temperature: number; humidity: number; windSpeed: number; pressure: number; }
export interface Forecast { id: string; cityId: number; date: string; summary: string; weatherDetail: WeatherDetail; }
export type ForecastRequest = Omit<Forecast, 'id'>;
