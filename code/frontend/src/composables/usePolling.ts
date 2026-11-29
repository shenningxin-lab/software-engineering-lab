import { onMounted, onUnmounted } from 'vue';
import { showError } from '../api/client';
export function usePolling(load: () => Promise<unknown>, interval = 10000) {
  let timer: ReturnType<typeof setInterval> | undefined;
  let running = false;
  async function refresh(initial = false) {
    if (document.hidden || running) return;
    running = true;
    try {
      await load();
    } catch (e) {
      if (initial) showError(e);
    } finally {
      running = false;
    }
  }
  onMounted(() => {
    void refresh(true);
    timer = setInterval(() => void refresh(), interval);
  });
  onUnmounted(() => clearInterval(timer));
  return refresh;
}
