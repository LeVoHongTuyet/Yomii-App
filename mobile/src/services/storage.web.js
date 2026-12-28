// Web: expo-secure-store không hỗ trợ trình duyệt, nên dùng localStorage thay thế
export async function getItemAsync(key) {
  return globalThis.localStorage?.getItem(key) ?? null;
}

export async function setItemAsync(key, value) {
  globalThis.localStorage?.setItem(key, value);
}

export async function deleteItemAsync(key) {
  globalThis.localStorage?.removeItem(key);
}
