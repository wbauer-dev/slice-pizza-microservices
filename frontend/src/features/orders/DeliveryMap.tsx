import type { TFunction } from "i18next";
import { Bike, Clock, House, PackageCheck } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Marker, Polyline } from "react-leaflet";
import { courierIcon, FitBounds, homeIcon, pizzeriaIcon, SliceMap } from "../../components/map/SliceMap";
import { useLang } from "../../i18n";
import { formatTime } from "../../lib/time";
import { useCourierPositions, useDelivery, usePizzeria } from "../delivery/deliveryApi";
import type { Order } from "./ordersApi";

function formatEta(seconds: number, t: TFunction) {
  return seconds >= 60
    ? t("delivery.minutes", { m: Math.floor(seconds / 60), s: seconds % 60 })
    : t("delivery.seconds", { s: seconds });
}

/** The tracking map: pizzeria, destination, route and the courier gliding along it in real time. */
export function DeliveryMap({ order }: { order: Order }) {
  const { t } = useTranslation();
  const lang = useLang();
  const pizzeria = usePizzeria();
  const delivery = useDelivery(order.id, true);
  const live = useCourierPositions((s) => s.positions[order.id]);
  const d = delivery.data;

  const home = order.address;
  const center = pizzeria.data ?? home;
  const courier = d?.courier;
  const moving = d?.status === "ON_THE_WAY";
  const courierPosition = moving && live ? { lat: live.lat, lng: live.lng } : courier?.position;
  const eta = moving ? (live?.etaSeconds ?? d?.etaSeconds ?? null) : null;

  let info: { icon: typeof Bike; text: string };
  if (!d || d.status === "WAITING") info = { icon: Clock, text: t("delivery.waiting") };
  else if (d.status === "ASSIGNED") info = { icon: PackageCheck, text: t("delivery.assigned", { name: courier?.name }) };
  else if (d.status === "ON_THE_WAY") info = { icon: Bike, text: t("delivery.onTheWay", { name: courier?.name ?? order.courierName }) };
  else info = { icon: House, text: t("delivery.delivered", { time: d.deliveredAt ? formatTime(d.deliveredAt, lang) : "" }) };

  return (
    <div className="relative">
      <SliceMap center={[center.lat, center.lng]} className="h-[26rem]">
        {pizzeria.data && <Marker position={[pizzeria.data.lat, pizzeria.data.lng]} icon={pizzeriaIcon} />}
        <Marker position={[home.lat, home.lng]} icon={homeIcon} />
        {moving && d?.route && (
          <Polyline
            positions={d.route.map((p) => [p.lat, p.lng] as [number, number])}
            pathOptions={{ color: "#d63b17", weight: 5, opacity: 0.75, dashArray: "2 10", lineCap: "round" }}
          />
        )}
        {courier && courierPosition && d?.status !== "DELIVERED" && (
          <Marker position={[courierPosition.lat, courierPosition.lng]} icon={courierIcon(courier.name)} zIndexOffset={1000} />
        )}
        {pizzeria.data && (
          <FitBounds points={[[pizzeria.data.lat, pizzeria.data.lng], [home.lat, home.lng]]} padding={70} />
        )}
      </SliceMap>

      <div className="pointer-events-none absolute inset-x-4 top-4 z-[500] flex flex-wrap items-start justify-between gap-2">
        <div className="pointer-events-auto rounded-2xl bg-white/95 px-4 py-3 shadow-lg ring-1 ring-stone-200 backdrop-blur">
          <p className="font-display text-lg font-semibold text-crust">{t(`order.headline.${order.status}`)}</p>
          <p className="mt-0.5 flex items-center gap-1.5 text-sm text-stone-600">
            <info.icon className="size-4 text-brand-600" />
            {info.text}
          </p>
        </div>
        {eta !== null && (
          <div className="pointer-events-auto rounded-2xl bg-crust px-4 py-3 text-cream shadow-lg">
            <p className="text-xs uppercase tracking-wider text-cream/70">{t("delivery.etaLabel")}</p>
            <p className="font-display text-2xl font-semibold tabular-nums">{formatEta(eta, t)}</p>
          </div>
        )}
      </div>
    </div>
  );
}
