export interface Region { id: number; name: string; country: string; }
export type RegionRequest = Omit<Region, 'id'>;
export interface City {
  id: number; name: string; latitude: number; longitude: number; regionId: number; regionName: string; country: string;
}
export type CityRequest = Pick<City, 'name' | 'latitude' | 'longitude' | 'regionId'>;
