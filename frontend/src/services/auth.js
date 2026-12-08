const KEY = 'sp_user';

export function getUser() {
  try {
    localStorage.removeItem(KEY);
    return JSON.parse(sessionStorage.getItem(KEY));
  } catch {
    return null;
  }
}

export function saveUser(user) {
  sessionStorage.setItem(KEY, JSON.stringify(user));
}

export function logout() {
  sessionStorage.removeItem(KEY);
  localStorage.removeItem(KEY);
}
