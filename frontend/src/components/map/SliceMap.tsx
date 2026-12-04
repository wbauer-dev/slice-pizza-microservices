import L, { type LatLngExpression } from "leaflet";
import "leaflet/dist/leaflet.css";
import { WifiOff } from "lucide-react";
import { Fragment, useEffect, useRef, useState, type ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { Circle, MapContainer, Marker, TileLayer, useMap, useMapEvents } from "react-leaflet";
import { useAppConfig } from "../../lib/config";
import { cn } from "../../lib/utils";

/** Remembered for the browser session, so later maps start offline right away. */
const TILES_BLOCKED = "slice.tilesBlocked";
const TILE_TIMEOUT_MS = 5000;

/**
 * Map tiles come from the URL the gateway hands out (MAP_TILE_URL, default OpenStreetMap). If they are
 * unreachable – blocked by a proxy, no internet – the map switches to an offline view: a grid plus distance
 * rings. Markers, routes and the live courier work the same either way.
 */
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
  const { t } = useTranslation();
  const config = useAppConfig();
  const [blocked, setBlocked] = useState(() => sessionStorage.getItem(TILES_BLOCKED) === "1");
  const tileUrl = config.data?.map.tileUrl;
  const offline = blocked || tileUrl === "none" || config.isError;

  const markBlocked = () => {
    sessionStorage.setItem(TILES_BLOCKED, "1");
    setBlocked(true);
  };

  return (
    // "isolate": Leaflet's panes use z-index 400+, which must not cover the sticky header
    <div className={cn("slice-map relative isolate overflow-hidden rounded-3xl ring-1 ring-stone-200/70", offline && "slice-map-offline", className)}>
      <MapContainer center={center} zoom={zoom} scrollWheelZoom={false} className="size-full">
        {offline ? (
          <OfflineBackdrop center={center} />
        ) : (
          tileUrl && <WatchedTiles url={tileUrl} attribution={config.data!.map.attribution} onBlocked={markBlocked} />
        )}
        {children}
      </MapContainer>
      {offline && (
        <span className="absolute bottom-2 left-2 z-[500] inline-flex items-center gap-1.5 rounded-full bg-white/90 px-2.5 py-1 text-[11px] font-semibold text-stone-600 shadow ring-1 ring-stone-200">
          <WifiOff className="size-3.5" />
          {t("map.offline")}
        </span>
      )}
    </div>
  );
}

/** A tile layer that gives up when tiles fail or nothing arrives in time. */
function WatchedTiles({ url, attribution, onBlocked }: { url: string; attribution: string; onBlocked: () => void }) {
  const loaded = useRef(false);
  const errors = useRef(0);
  useEffect(() => {
    const timer = setTimeout(() => !loaded.current && onBlocked(), TILE_TIMEOUT_MS);
    return () => clearTimeout(timer);
  }, [url, onBlocked]);
  return (
    <TileLayer
      url={url}
      attribution={attribution}
      maxZoom={19}
      // tile servers like OpenStreetMap require a Referer; never depend on the page's referrer policy for that
      referrerPolicy="strict-origin-when-cross-origin"
      eventHandlers={{
        tileload: () => {
          loaded.current = true;
        },
        tileerror: () => {
          errors.current += 1;
          if (!loaded.current && errors.current >= 3) onBlocked();
        },
      }}
    />
  );
}

/** Offline view: a light grid that pans and zooms with the map, and rings every kilometre around the centre. */
function OfflineBackdrop({ center }: { center: LatLngExpression }) {
  const c = L.latLng(center);
  return (
    <>
      <OfflineGrid />
      {[1, 2, 3, 4].map((km) => (
        <Fragment key={km}>
          <Circle
            center={c}
            radius={km * 1000}
            interactive={false}
            pathOptions={{ color: "#c98a3c", weight: 1, opacity: 0.6, fill: false, dashArray: "4 6" }}
          />
          {/* label on the ring's northern edge (1° latitude ≈ 111.32 km) */}
          <Marker position={[c.lat + km / 111.32, c.lng]} icon={ringLabel(km)} interactive={false} keyboard={false} />
        </Fragment>
      ))}
    </>
  );
}

function ringLabel(km: number) {
  return L.divIcon({
    className: "",
    html: `<span class="rounded-full bg-cream px-1.5 text-[10px] font-semibold text-[#a16a2a]">${km} km</span>`,
    iconSize: [40, 14],
    iconAnchor: [20, 7],
  });
}

const GridTiles = L.GridLayer.extend({ createTile: createGridTile });

function OfflineGrid() {
  const map = useMap();
  useEffect(() => {
    const layer = new GridTiles() as L.GridLayer;
    layer.addTo(map);
    return () => {
      layer.remove();
    };
  }, [map]);
  return null;
}

function createGridTile(): HTMLElement {
  const tile = document.createElement("canvas");
  tile.width = tile.height = 256;
  const ctx = tile.getContext("2d")!;
  ctx.strokeStyle = "rgba(120, 90, 60, 0.12)";
  ctx.lineWidth = 1;
  for (let i = 0; i <= 256; i += 64) {
    ctx.beginPath();
    ctx.moveTo(i + 0.5, 0);
    ctx.lineTo(i + 0.5, 256);
    ctx.moveTo(0, i + 0.5);
    ctx.lineTo(256, i + 0.5);
    ctx.stroke();
  }
  return tile;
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
