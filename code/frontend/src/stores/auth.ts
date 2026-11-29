import { defineStore } from 'pinia';
import { ref } from 'vue';
import { authApi } from '../api/services';
import type { User } from '../api/types';
export const useAuth = defineStore('auth', () => {
  const user = ref<User | null>(null);
  async function login(name: string, password: string) {
    const result = await authApi.login(name, password);
    sessionStorage.setItem('token', result.token);
    user.value = result.user;
    return result.user;
  }
  async function restore() {
    if (sessionStorage.getItem('token')) {
      try {
        user.value = await authApi.me();
      } catch {
        logout();
      }
    }
  }
  function logout() {
    sessionStorage.removeItem('token');
    user.value = null;
  }
  return { user, login, restore, logout };
});
