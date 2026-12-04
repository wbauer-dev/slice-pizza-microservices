import { useMemo, type ReactNode } from "react";
import { cn } from "../lib/utils";

/**
 * Draws a pizza from its topping list. The layout is seeded by the pizza id, so each pizza always
 * looks the same, and new menu items get a picture without any image files.
 */
type Props = {
  toppings: string[];
  seed: string;
  className?: string;
  title?: string;
};

type Placement = { x: number; y: number; rotate: number };

type ToppingStyle = {
  count: number;
  /** minimum distance between two pieces of this topping */
  spacing: number;
  draw: (index: number) => ReactNode;
};

const SAUCES = new Set(["tomato", "cream"]);

const TOPPINGS: Record<string, ToppingStyle> = {
  salami: {
    count: 7,
    spacing: 27,
    draw: () => (
      <>
        <circle r="12" fill="#b3261e" stroke="#8c1d17" strokeWidth="1.5" />
        <circle cx="-4" cy="-3" r="1.8" fill="#f2b8a8" />
        <circle cx="4" cy="2" r="1.5" fill="#f2b8a8" />
        <circle cx="-1" cy="6" r="1.3" fill="#f2b8a8" />
        <circle cx="5" cy="-6" r="1.1" fill="#f2b8a8" />
      </>
    ),
  },
  "spicy-salami": {
    count: 8,
    spacing: 23,
    draw: () => (
      <>
        <circle r="10" fill="#9f1d14" stroke="#7a150e" strokeWidth="1.3" />
        <circle cx="-3" cy="-2" r="1.4" fill="#f59e8b" />
        <circle cx="3" cy="3" r="1.2" fill="#f59e8b" />
        <circle cx="2" cy="-4" r="0.9" fill="#2b0d08" />
        <circle cx="-3" cy="4" r="0.9" fill="#2b0d08" />
      </>
    ),
  },
  ham: {
    count: 6,
    spacing: 27,
    draw: () => (
      <path
        d="M-12,-6 Q-4,-13 8,-8 Q14,-2 10,6 Q2,12 -8,9 Q-14,3 -12,-6Z"
        fill="#f4a6a0"
        stroke="#e07f78"
        strokeWidth="1.2"
      />
    ),
  },
  prosciutto: {
    count: 5,
    spacing: 32,
    draw: () => (
      <>
        <path d="M-17,-3 C-9,-13 4,1 17,-7 C15,4 6,11 -2,7 C-8,5 -12,9 -17,4Z" fill="#e2827a" />
        <path d="M-13,1 C-6,-6 4,3 13,-3" fill="none" stroke="#fbe3df" strokeWidth="2" strokeLinecap="round" />
      </>
    ),
  },
  tuna: {
    count: 7,
    spacing: 19,
    draw: () => (
      <>
        <path d="M-8,-4 Q-2,-9 6,-6 Q10,0 6,5 Q-1,9 -7,5 Q-10,0 -8,-4Z" fill="#c9a27c" />
        <path d="M-4,-3 L3,3 M0,-5 L5,0" stroke="#e6c9a8" strokeWidth="1.2" strokeLinecap="round" />
      </>
    ),
  },
  mushrooms: {
    count: 7,
    spacing: 23,
    draw: () => (
      <>
        <path d="M-9,1 C-9,-9 9,-9 9,1 Z" fill="#e8d8c0" stroke="#9c7b55" strokeWidth="1.3" />
        <path d="M-3,1 L-3,8 Q0,10 3,8 L3,1 Z" fill="#f1e6d4" stroke="#9c7b55" strokeWidth="1.3" />
      </>
    ),
  },
  olives: {
    count: 9,
    spacing: 15,
    draw: () => <circle r="5" fill="none" stroke="#2d2a26" strokeWidth="3.4" />,
  },
  onions: {
    count: 7,
    spacing: 19,
    draw: () => (
      <>
        <path d="M-10,2 A10,10 0 0 1 10,2" fill="none" stroke="#b46aa8" strokeWidth="2.6" strokeLinecap="round" />
        <path d="M-6,2 A6,6 0 0 1 6,2" fill="none" stroke="#d8a6cf" strokeWidth="2" strokeLinecap="round" />
      </>
    ),
  },
  peppers: {
    count: 8,
    spacing: 17,
    draw: (i) => (
      <path
        d="M-9,3 Q0,-9 9,3"
        fill="none"
        stroke={i % 2 === 0 ? "#3f9d45" : "#e8b83b"}
        strokeWidth="3.6"
        strokeLinecap="round"
      />
    ),
  },
  basil: {
    count: 5,
    spacing: 30,
    draw: () => (
      <>
        <path d="M0,-13 C9,-6 9,6 0,13 C-9,6 -9,-6 0,-13Z" fill="#2f7d32" />
        <path d="M0,-11 L0,11" stroke="#5aa55c" strokeWidth="1.1" />
      </>
    ),
  },
  rucola: {
    count: 13,
    spacing: 13,
    draw: () => (
      <path
        d="M0,-11 L3,-7 L6,-8 L4,-3 L7,-1 L3,1 L4,6 L0,11 L-4,6 L-3,1 L-7,-1 L-4,-3 L-6,-8 L-3,-7Z"
        fill="#4d7c2a"
        stroke="#3b6320"
        strokeWidth="0.8"
        strokeLinejoin="round"
      />
    ),
  },
  chili: {
    count: 10,
    spacing: 13,
    draw: () => (
      <>
        <circle r="4" fill="none" stroke="#e11d1d" strokeWidth="2" />
        <circle r="1" fill="#fde68a" />
      </>
    ),
  },
  pineapple: {
    count: 8,
    spacing: 17,
    draw: () => (
      <path d="M-7,5 L0,-7 L7,5 Z" fill="#f7d04a" stroke="#d9a520" strokeWidth="1.2" strokeLinejoin="round" />
    ),
  },
  artichokes: {
    count: 6,
    spacing: 21,
    draw: () => (
      <>
        <path d="M0,-10 C7,-6 8,4 0,10 C-8,4 -7,-6 0,-10Z" fill="#9bb46a" stroke="#6f8a45" strokeWidth="1.3" />
        <path d="M0,-6 L0,7 M-3,-2 L0,2 M3,-2 L0,2" stroke="#6f8a45" strokeWidth="1" fill="none" />
      </>
    ),
  },
  "cherry-tomatoes": {
    count: 7,
    spacing: 19,
    draw: () => (
      <>
        <circle r="7" fill="#e5392a" />
        <circle r="4.5" fill="#f26b5b" />
        <circle cx="-1.5" cy="-1" r="0.9" fill="#fde68a" />
        <circle cx="1.5" cy="1.2" r="0.9" fill="#fde68a" />
      </>
    ),
  },
  gorgonzola: {
    count: 7,
    spacing: 19,
    draw: () => (
      <>
        <path d="M-8,-5 Q0,-10 8,-4 Q10,4 3,8 Q-6,9 -9,2Z" fill="#f4f5ef" />
        <circle cx="-2" cy="-1" r="1.3" fill="#5b7aa5" />
        <circle cx="3" cy="2" r="1" fill="#5b7aa5" />
        <circle cx="0" cy="5" r="0.9" fill="#5b7aa5" />
      </>
    ),
  },
  parmesan: {
    count: 11,
    spacing: 12,
    draw: () => <rect x="-6" y="-1.5" width="12" height="3" rx="1" fill="#f3dc8f" stroke="#e2c46a" strokeWidth="0.6" />,
  },
};

/** FNV-1a hash → mulberry32 PRNG: deterministic "randomness" per pizza and topping. */
function random(seed: string) {
  let h = 2166136261;
  for (let i = 0; i < seed.length; i++) {
    h ^= seed.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  let state = h >>> 0;
  return () => {
    state = (state + 0x6d2b79f5) | 0;
    let t = Math.imul(state ^ (state >>> 15), 1 | state);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function scatter(seed: string, count: number, spacing: number, maxRadius: number): Placement[] {
  const rand = random(seed);
  const placed: Placement[] = [];
  for (let n = 0; n < count; n++) {
    let candidate: Placement = { x: 0, y: 0, rotate: 0 };
    for (let attempt = 0; attempt < 25; attempt++) {
      const r = maxRadius * Math.sqrt(rand());
      const a = rand() * Math.PI * 2;
      candidate = { x: 100 + r * Math.cos(a), y: 100 + r * Math.sin(a), rotate: rand() * 360 };
      if (placed.every((p) => Math.hypot(p.x - candidate.x, p.y - candidate.y) >= spacing)) break;
    }
    placed.push(candidate);
  }
  return placed;
}

export function PizzaIllustration({ toppings, seed, className, title }: Props) {
  const layers = useMemo(() => {
    const sauce = toppings.includes("cream") ? "cream" : "tomato";
    const cheese = toppings.includes("mozzarella") ? scatter(`${seed}:mozzarella`, 9, 30, 58) : [];
    const pieces = toppings
      .filter((t) => !SAUCES.has(t) && t !== "mozzarella" && TOPPINGS[t])
      .map((t) => ({ topping: t, placements: scatter(`${seed}:${t}`, TOPPINGS[t].count, TOPPINGS[t].spacing, 64) }));
    const jitter = random(`${seed}:crust`);
    const crustSpots = Array.from({ length: 14 }, (_, i) => {
      const a = (i / 14) * Math.PI * 2 + jitter() * 0.3;
      return { x: 100 + 90 * Math.cos(a), y: 100 + 90 * Math.sin(a) };
    });
    return { sauce, cheese, pieces, crustSpots };
  }, [toppings, seed]);

  return (
    <svg
      viewBox="0 0 200 200"
      role={title ? "img" : undefined}
      aria-hidden={title ? undefined : true}
      className={cn("drop-shadow-[0_10px_18px_rgba(59,36,22,0.25)]", className)}
    >
      {title && <title>{title}</title>}
      {/* crust */}
      <circle cx="100" cy="100" r="96" fill="#e3a857" />
      <circle cx="100" cy="100" r="90" fill="none" stroke="#f0c27b" strokeWidth="6" />
      {layers.crustSpots.map((p, i) => (
        <ellipse key={i} cx={p.x} cy={p.y} rx="3.5" ry="2" fill="#b9752f" opacity="0.45" />
      ))}
      {/* sauce */}
      <circle cx="100" cy="100" r="83" fill={layers.sauce === "cream" ? "#f6ead0" : "#d4412a"} />
      {layers.sauce === "tomato" && <circle cx="100" cy="100" r="83" fill="none" stroke="#b8321f" strokeWidth="3" opacity="0.6" />}
      {/* cheese */}
      {layers.cheese.map((p, i) => (
        <ellipse
          key={i}
          cx={p.x}
          cy={p.y}
          rx={14 + (i % 3) * 2}
          ry={11 + (i % 2) * 3}
          transform={`rotate(${p.rotate} ${p.x} ${p.y})`}
          fill="#fdf3d7"
          opacity="0.96"
        />
      ))}
      {/* toppings */}
      {layers.pieces.map(({ topping, placements }) =>
        placements.map((p, i) => (
          <g key={`${topping}-${i}`} transform={`translate(${p.x} ${p.y}) rotate(${p.rotate})`}>
            {TOPPINGS[topping].draw(i)}
          </g>
        )),
      )}
      {/* slices */}
      {[0, 45, 90, 135].map((angle) => (
        <line
          key={angle}
          x1="100"
          y1="17"
          x2="100"
          y2="183"
          transform={`rotate(${angle} 100 100)`}
          stroke="#5a2d0c"
          strokeOpacity="0.16"
          strokeWidth="1.5"
        />
      ))}
    </svg>
  );
}
