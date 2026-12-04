import { Flame, Leaf, Sprout } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Badge, type BadgeProps } from "../../components/ui/badge";

const TAGS: Record<string, { tone: BadgeProps["tone"]; icon: typeof Leaf }> = {
  vegan: { tone: "green", icon: Sprout },
  vegetarian: { tone: "lime", icon: Leaf },
  spicy: { tone: "hot", icon: Flame },
};

export function PizzaTags({ tags }: { tags: string[] }) {
  const { t } = useTranslation();
  // A vegan pizza is also vegetarian; showing both is noise.
  const visible = tags.includes("vegan") ? tags.filter((tag) => tag !== "vegetarian") : tags;
  return (
    <div className="flex flex-wrap gap-1.5">
      {visible
        .filter((tag) => TAGS[tag])
        .map((tag) => {
          const { tone, icon: Icon } = TAGS[tag];
          return (
            <Badge key={tag} tone={tone}>
              <Icon aria-hidden />
              {t(`tags.${tag}`)}
            </Badge>
          );
        })}
    </div>
  );
}
