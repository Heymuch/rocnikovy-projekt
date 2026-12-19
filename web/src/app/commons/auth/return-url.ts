const STORAGE_KEY = 'auth.returnUrl';

function isSafeInternalUrl(url: string | null): url is string {
  return !!url && url.startsWith('/') && !url.startsWith('//');
}

export function saveReturnUrl(url: string): void {
  if (isSafeInternalUrl(url)) {
    sessionStorage.setItem(STORAGE_KEY, url);
  }
}

export function clearReturnUrl(): void {
  sessionStorage.removeItem(STORAGE_KEY);
}

export function consumeReturnUrl(): string | null {
  const url = sessionStorage.getItem(STORAGE_KEY);
  clearReturnUrl();
  return isSafeInternalUrl(url) ? url : null;
}
