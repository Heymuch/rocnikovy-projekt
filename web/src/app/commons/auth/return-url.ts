/**
 * Uchování cílové URL přes přesměrování na Keycloak.
 *
 * Guard před odesláním nepřihlášeného uživatele na login uloží, kam chtěl jít.
 * Po návratu z Keycloaku (v app initializeru, po `checkAuth()`) se URL vyzvedne
 * a zapíše do adresního řádku dřív, než router provede první navigaci –
 * router pak rovnou otevře původní stránku.
 */
const STORAGE_KEY = 'auth.returnUrl';

/** Povolíme jen interní cesty aplikace (žádné `//evil.com`, `https://…`). */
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

/** Vrátí uloženou URL (a smaže ji), nebo `null`. */
export function consumeReturnUrl(): string | null {
  const url = sessionStorage.getItem(STORAGE_KEY);
  clearReturnUrl();
  return isSafeInternalUrl(url) ? url : null;
}
