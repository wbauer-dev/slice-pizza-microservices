import type { Address } from "../orders/ordersApi";

/**
 * Demo delivery addresses around the pizzeria (Vienna city centre). Coordinates are approximate.
 * Milestone 4 adds picking a point on the map.
 */
export const DEMO_ADDRESSES: (Address & { district: string })[] = [
  { label: "Graben 21", district: "1010 Wien", lat: 48.2087, lng: 16.3695 },
  { label: "Praterstraße 40", district: "1020 Wien", lat: 48.2155, lng: 16.3858 },
  { label: "Landstraßer Hauptstraße 50", district: "1030 Wien", lat: 48.2015, lng: 16.3925 },
  { label: "Wiedner Hauptstraße 60", district: "1040 Wien", lat: 48.1905, lng: 16.368 },
  { label: "Linke Wienzeile 12", district: "1060 Wien", lat: 48.199, lng: 16.3615 },
  { label: "Mariahilfer Straße 120", district: "1070 Wien", lat: 48.1965, lng: 16.343 },
  { label: "Josefstädter Straße 30", district: "1080 Wien", lat: 48.21, lng: 16.35 },
  { label: "Taborstraße 20", district: "1020 Wien", lat: 48.2175, lng: 16.3805 },
];
