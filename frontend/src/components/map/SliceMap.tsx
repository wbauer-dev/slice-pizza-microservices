import L, { type LatLngExpression } from "leaflet";
import "leaflet/dist/leaflet.css";
import { useEffect, type ReactNode } from "react";
import { MapContainer, TileLayer, useMap, useMapEvents } from "react-leaflet";
import { cn } from "../../lib/utils";

/** OpenStreetMap tiles (needs internet). Slightly toned down by CSS to match the app's colours. */
const TILES = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
const ATTRIBUTION = '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>';

export function SliceMap({
  center,
  zoom = 14,
  className,
  children,
}: {
  center: LatLngExpression;
  zoom?: number;
  className?: string;
  children?: ReactNode;
}) {
  return (
    // "isolate": Leaflet's panes use z-index 400+, which must not cover the sticky header
    <div className={cn("slice-map isolate overflow-hidden rounded-3xl ring-1 ring-stone-200/70", className)}>
      <MapContainer center={center} zoom={zoom} scrollWheelZoom={false} className="size-full">
        <TileLayer url={TILES} attribution={ATTRIBUTION} maxZoom={19} />
        {children}
      </MapContainer>
    </div>
  );
}

/** Keeps the given points in view whenever they change. */
export function FitBounds({ points, padding = 48 }: { points: LatLngExpression[]; padding?: number }) {
  const map = useMap();
  const key = JSON.stringify(points);
  useEffect(() => {
    if (points.length > 1) map.fitBounds(L.latLngBounds(points), { padding: [padding, padding], maxZoom: 16 });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [map, key, padding]);
  return null;
}

export function OnMapClick({ onClick }: { onClick: (lat: number, lng: number) => void }) {
  useMapEvents({ click: (e) => onClick(e.latlng.lat, e.latlng.lng) });
  return null;
}

// ------------------------------------------------------------------ markers (inline SVG, no image assets)

const svg = (paths: string, color: string) =>
  `<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="${color}" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">${paths}</svg>`;

const BIKE = '<circle cx="18.5" cy="17.5" r="3.5"/><circle cx="5.5" cy="17.5" r="3.5"/><circle cx="15" cy="5" r="1"/><path d="M12 17.5V14l-3-3 4-3 2 3h2"/>';
const HOUSE = '<path d="M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8"/><path d="M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>';

const badge = (inner: string, classes: string) =>
  `<div class="grid size-10 place-items-center rounded-full shadow-lg ring-4 ring-white ${classes}">${inner}</div>`;

export const pizzeriaIcon = L.divIcon({
  className: "",
  html: badge('<img src="/favicon.svg" alt="" class="size-6 -rotate-12"/>', "bg-crust"),
  iconSize: [40, 40],
  iconAnchor: [20, 20],
});

export const homeIcon = L.divIcon({
  className: "",
  html: badge(svg(HOUSE, "#b22d12"), "bg-white"),
  iconSize: [40, 40],
  iconAnchor: [20, 20],
});

export function courierIcon(name: string) {
  return L.divIcon({
    className: "courier-marker",
    html: `<div class="flex flex-col items-center">${badge(svg(BIKE, "#ffffff"), "bg-brand-600")}
      <span class="mt-1 rounded-full bg-crust px-2 py-0.5 text-[11px] font-bold text-cream shadow">${name}</span></div>`,
    iconSize: [80, 64],
    iconAnchor: [40, 20],
  });
}

export const presetIcon = L.divIcon({
  className: "",
  html: '<div class="size-3.5 rounded-full bg-white ring-2 ring-stone-400 shadow"></div>',
  iconSize: [14, 14],
  iconAnchor: [7, 7],
});
