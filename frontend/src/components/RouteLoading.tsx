/** Placeholder while a lazily loaded page arrives on the first visit (React Router's HydrateFallback). */
export function RouteLoading() {
  return (
    <div className="flex min-h-dvh items-center justify-center bg-cream" aria-busy="true">
      <img src="/favicon.svg" alt="" className="size-12 opacity-80 motion-safe:animate-spin" />
    </div>
  );
}
