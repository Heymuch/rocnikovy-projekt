import { clearReturnUrl, consumeReturnUrl, saveReturnUrl } from './return-url';

describe('return-url', () => {
  beforeEach(() => sessionStorage.clear());

  it('uloženou adresu vrátí jen jednou', () => {
    saveReturnUrl('/order-overview/123');

    expect(consumeReturnUrl()).toBe('/order-overview/123');
    expect(consumeReturnUrl()).toBeNull();
  });

  it('neuloží adresu mimo aplikaci (ochrana proti přesměrování jinam)', () => {
    saveReturnUrl('https://evil.example');
    expect(consumeReturnUrl()).toBeNull();

    saveReturnUrl('//evil.example');
    expect(consumeReturnUrl()).toBeNull();
  });

  it('nevrátí podvrženou hodnotu, kterou do úložiště zapsal někdo jiný', () => {
    sessionStorage.setItem('auth.returnUrl', '//evil.example');

    expect(consumeReturnUrl()).toBeNull();
  });

  it('clearReturnUrl uloženou adresu smaže', () => {
    saveReturnUrl('/users');
    clearReturnUrl();

    expect(consumeReturnUrl()).toBeNull();
  });
});
