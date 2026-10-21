import { defineStore } from 'pinia';
import { ref } from 'vue';

type Theme = 'light' | 'dark';

export const useUserStore = defineStore('user', () => {
  const theme = ref<Theme>(
    (document.documentElement.getAttribute('data-theme') as Theme) || 'light'
  );
  const loggedIn = ref(true);
  const nickname = ref('沈茉');
  const level = ref('铜卡会员');
  const points = ref(2468);
  const account = ref('138****6620');

  function toggleTheme() {
    theme.value = theme.value === 'dark' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', theme.value);
    localStorage.setItem('haiwu-theme', theme.value);
  }

  function login(phone: string) {
    loggedIn.value = true;
    account.value = phone.includes('*') ? phone : `${phone.slice(0, 3)}****${phone.slice(-4)}`;
  }

  function logout() {
    loggedIn.value = false;
  }

  return { theme, loggedIn, nickname, level, points, account, toggleTheme, login, logout };
});
