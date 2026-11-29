import type { Directive } from 'vue';
function enabled() {
  return (
    document.body.classList.contains('motion') &&
    !matchMedia('(prefers-reduced-motion: reduce)').matches
  );
}
const cleanups = new WeakMap<HTMLElement, () => void>();
function pulse(el: HTMLElement, name: string) {
  if (!enabled()) return;
  cleanups.get(el)?.();
  el.classList.remove(name);
  void el.offsetWidth;
  el.classList.add(name);
  const cleanup = () => {
    el.classList.remove(name);
    el.removeEventListener('animationend', finish);
    el.removeEventListener('animationcancel', finish);
    cleanups.delete(el);
  };
  const finish = (event: AnimationEvent) => {
    if (event.target === el) cleanup();
  };
  cleanups.set(el, cleanup);
  el.addEventListener('animationend', finish);
  el.addEventListener('animationcancel', finish);
}
// Mounted only: refreshed or newly inserted data after the first batch stays still.
export const firstEnter: Directive<HTMLElement, number | false> = {
  mounted(el, { value }) {
    if (value === false || !enabled()) return;
    el.style.setProperty('--enter-delay', `${Math.min(value, 3) * 30}ms`);
    pulse(el, 'motion-list-enter');
  },
};
export const increasePulse: Directive<HTMLElement, number> = {
  updated(el, { value, oldValue }) {
    if (oldValue != null && value > oldValue) pulse(el, 'motion-count-pulse');
  },
};
export const statusHighlight: Directive<HTMLElement, string> = {
  updated(el, { value, oldValue }) {
    if (value !== oldValue) pulse(el, 'motion-status-highlight');
  },
};
