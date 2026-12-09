export interface Station { id: string; name: string; }
export interface SensorMeasurement { timestamp: string | null; stationId: string; temperature: number; humidity: number; rainfall: number; }
export interface MeasurementRequest { timestamp: string | null; temperature: number; humidity: number; rainfall: number; }
