/** Matches the TrainType enum in the backend. */
export type TrainType =
  | 'VANDE_BHARAT' | 'VANDE_BHARAT_SLEEPER' | 'AMRIT_BHARAT' | 'NAMO_BHARAT' | 'GATIMAAN'
  | 'RAJDHANI' | 'TEJAS' | 'SHATABDI' | 'JAN_SHATABDI' | 'DURONTO' | 'HUMSAFAR' | 'GARIB_RATH'
  | 'SAMPARK_KRANTI' | 'ANTYODAYA' | 'UDAY' | 'DOUBLE_DECKER' | 'MAHAMANA' | 'TOURIST' | 'HERITAGE'
  | 'INTERCITY' | 'SUPERFAST' | 'EXPRESS' | 'SPECIAL' | 'PASSENGER' | 'MEMU' | 'DEMU' | 'SUBURBAN' | 'OTHER';

/** The front of the train. Types that look alike in real life share a shape. */
export type Face = 'streamlined' | 'electric' | 'multipleUnit' | 'diesel' | 'doubleDecker' | 'steam';

export interface TrainTypeStyle {
  label: string;
  /** Short code on the icon, so types can be told apart without relying on colour. */
  code: string;
  face: Face;
  body: string;
  band: string;
}

const style = (label: string, code: string, face: Face, body: string, band: string): TrainTypeStyle => ({
  label, code, face, body, band,
});

export const TRAIN_TYPES: Record<TrainType, TrainTypeStyle> = {
  VANDE_BHARAT: style('Vande Bharat', 'VB', 'streamlined', '#f7f9fc', '#1d5fd0'),
  VANDE_BHARAT_SLEEPER: style('Vande Bharat Sleeper', 'VS', 'streamlined', '#f4ead7', '#8a3b12'),
  AMRIT_BHARAT: style('Amrit Bharat', 'AB', 'streamlined', '#f0781e', '#5b636d'),
  NAMO_BHARAT: style('Namo Bharat', 'NB', 'streamlined', '#5fc6c9', '#173f6b'),
  GATIMAAN: style('Gatimaan', 'GT', 'electric', '#4aa3e0', '#f6d02f'),
  RAJDHANI: style('Rajdhani', 'RJ', 'electric', '#c8202f', '#f4f4f4'),
  TEJAS: style('Tejas', 'TJ', 'electric', '#f28a1c', '#6a2c12'),
  SHATABDI: style('Shatabdi', 'SH', 'electric', '#2f6fc4', '#f4f4f4'),
  JAN_SHATABDI: style('Jan Shatabdi', 'JS', 'electric', '#7db7e8', '#c8202f'),
  DURONTO: style('Duronto', 'DR', 'electric', '#8cc63f', '#f7e017'),
  HUMSAFAR: style('Humsafar', 'HS', 'electric', '#24468f', '#ef8b2c'),
  GARIB_RATH: style('Garib Rath', 'GR', 'electric', '#2e9e5b', '#f7e017'),
  SAMPARK_KRANTI: style('Sampark Kranti', 'SK', 'electric', '#7a4db3', '#f4f4f4'),
  ANTYODAYA: style('Antyodaya', 'AN', 'electric', '#d9447c', '#fbe3a1'),
  UDAY: style('Uday', 'UD', 'doubleDecker', '#f2a43a', '#d1402f'),
  DOUBLE_DECKER: style('Double Decker', 'DD', 'doubleDecker', '#d1402f', '#f6d02f'),
  MAHAMANA: style('Mahamana', 'MM', 'electric', '#8c1f4b', '#f1c5d4'),
  TOURIST: style('Tourist train', 'TO', 'electric', '#5a1a2b', '#d9b45b'),
  HERITAGE: style('Heritage', 'HR', 'steam', '#2b3036', '#c23b2a'),
  INTERCITY: style('Intercity', 'IC', 'electric', '#1f8a8a', '#f4f4f4'),
  SUPERFAST: style('Superfast', 'SF', 'electric', '#e2563b', '#f8dcae'),
  EXPRESS: style('Mail/Express', 'EX', 'electric', '#34689a', '#a9cbe8'),
  SPECIAL: style('Special', 'SP', 'electric', '#f2c230', '#8a4bb0'),
  PASSENGER: style('Passenger', 'PS', 'diesel', '#3f7fb5', '#f6d02f'),
  MEMU: style('MEMU', 'ME', 'multipleUnit', '#efe3c2', '#2e7d4f'),
  DEMU: style('DEMU', 'DE', 'diesel', '#e8b04a', '#a02c2c'),
  SUBURBAN: style('Suburban local', 'LO', 'multipleUnit', '#e9edf2', '#7b3fa0'),
  OTHER: style('Train', '?', 'electric', '#8a94a0', '#e3e7eb'),
};
