import { MapPin, TriangleAlert } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Circle, Marker } from "react-leaflet";
import { homeIcon, OnMapClick, pizzeriaIcon, presetIcon, SliceMap } from "../../components/map/SliceMap";
import { DELIVERY_RADIUS_M, distanceMeters, usePizzeria } from "../delivery/deliveryApi";
import type { Address } from "../orders/ordersApi";
import { DEMO_ADDRESSES } from "./addresses";

/** Click anywhere in the delivery area to deliver there; no geocoding, the label is the coordinate. */
export function AddressMap({ selected, onSelect }: { selected: Address; onSelect: (address: Address) => void }) {
  const { t } = useTranslation();
  const pizzeria = usePizzeria();
  const [outside, setOutside] = useState(false);

  if (!pizzeria.data) return <div className="mt-4 h-72 animate-pulse rounded-3xl bg-stone-100" />;
  const center = pizzeria.data;

  const pick = (lat: number, lng: number) => {
    if (distanceMeters(center, { lat, lng }) > DELIVERY_RADIUS_M) {
      setOutside(true);
      return;
    }
    setOutside(false);
    // not "lat"/"lng" as interpolation keys: "lng" is i18next's option for the target language
    onSelect({ lat, lng, label: t("checkout.pinLabel", { latitude: lat.toFixed(5), longitude: lng.toFixed(5) }) });
  };

  return (
    <div className="mt-4">
      <SliceMap center={[center.lat, center.lng]} zoom={13} className="h-72 cursor-crosshair">
        <Circle
          center={[center.lat, center.lng]}
          radius={DELIVERY_RADIUS_M}
          pathOptions={{ color: "#d63b17", weight: 1.5, fillColor: "#ec5128", fillOpacity: 0.06, dashArray: "6 6" }}
        />
        <Marker position={[center.lat, center.lng]} icon={pizzeriaIcon} />
        {DEMO_ADDRESSES.map((a) => (
          <Marker
            key={a.label}
            position={[a.lat, a.lng]}
            icon={presetIcon}
            eventHandlers={{ click: () => onSelect({ lat: a.lat, lng: a.lng, label: `${a.label}, ${a.district}` }) }}
          />
        ))}
        <Marker position={[selected.lat, selected.lng]} icon={homeIcon} zIndexOffset={1000} />
        <OnMapClick onClick={pick} />
      </SliceMap>
      <p className="mt-2 flex items-center gap-1.5 text-sm text-stone-600">
        {outside ? (
          <>
            <TriangleAlert className="size-4 text-brand-600" />
            {t("checkout.outOfArea")}
          </>
        ) : (
          <>
            <MapPin className="size-4 text-brand-600" />
            {t("checkout.selected", { label: selected.label })} · {t("checkout.mapHint")}
          </>
        )}
      </p>
    </div>
  );
}
