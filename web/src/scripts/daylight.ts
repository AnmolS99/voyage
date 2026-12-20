export type Theme = "light" | "dark";
export type Locations = Record<string, number[]>;

// Base.astro inlines both functions in <head> from their source, so the theme is set
// before first paint. Neither may use anything outside its own body and parameters.

/** Whether the sun is down in the time zone's city. A port of the apps' `Daylight.isNight`. */
export function isNight(now: Date, timeZone: string, locations: Locations) {
  const minute = Math.floor(now.getTime() / 60_000) * 60_000;
  const location = locations[timeZone];
  if (!location) {
    const hour = Number(new Intl.DateTimeFormat("en-GB", { hour: "2-digit", hourCycle: "h23", timeZone }).format(minute));
    return hour < 7 || hour >= 19;
  }
  const radians = (degrees: number) => degrees * Math.PI / 180;
  const { sin, cos } = Math;
  const days = minute / 86_400_000 - 10_957.5; // since noon on 1 January 2000
  const anomaly = radians(357.528 + 0.9856003 * days);
  const sunLongitude = radians(280.460 + 0.9856474 * days + 1.915 * sin(anomaly) + 0.020 * sin(2 * anomaly));
  const tilt = radians(23.439);
  const declination = Math.asin(sin(tilt) * sin(sunLongitude));
  const rightAscension = Math.atan2(cos(tilt) * sin(sunLongitude), cos(sunLongitude));
  const hourAngle = radians(280.46061837 + 360.98564736629 * days + location[1]) - rightAscension;
  const latitude = radians(location[0]);
  const height = sin(latitude) * sin(declination) + cos(latitude) * cos(declination) * cos(hourAngle);
  return height < sin(radians(-0.833));
}

/** Sets `data-theme` on <html> and rechecks it on every minute. Fires `themechange` when it flips. */
export function followDaylight(night: typeof isNight, locations: Locations, colors: Record<Theme, string>) {
  const root = document.documentElement;
  let timer: number;
  function refresh() {
    clearTimeout(timer);
    timer = window.setTimeout(refresh, 60_000 - Date.now() % 60_000);
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone;
    const theme = night(new Date(), zone, locations) ? "dark" : "light";
    if (root.dataset.theme === theme) return;
    root.dataset.theme = theme;
    document.querySelector<HTMLMetaElement>("meta[name=theme-color]")!.content = colors[theme];
    document.dispatchEvent(new Event("themechange"));
  }
  refresh();
  window.addEventListener("pageshow", refresh);
  document.addEventListener("visibilitychange", () => {
    if (!document.hidden) refresh();
  });
}
