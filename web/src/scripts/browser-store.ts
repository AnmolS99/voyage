/** A value kept in local storage, or in memory for this page when storage is blocked. */
export function browserStore<T>(key: string, parse: (raw: any) => T) {
  let persistent = true;
  const load = () => {
    try {
      return parse(JSON.parse(localStorage.getItem(key) ?? "null"));
    } catch {
      persistent = false;
      return parse(null);
    }
  };
  const store = {
    value: load(),
    onChange: null as (() => void) | null,
    get persistent() { return persistent; },
    refresh() {
      if (persistent) store.value = load();
      store.onChange?.();
    },
    write() {
      try {
        localStorage.setItem(key, JSON.stringify(store.value));
      } catch {
        persistent = false;
      }
      store.onChange?.();
    },
  };
  // Another tab may have changed it meanwhile.
  addEventListener("storage", (e) => { if (e.key === key || e.key === null) store.refresh(); });
  return store;
}
