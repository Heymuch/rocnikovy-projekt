import { HttpErrorResponse } from '@angular/common/http';

import { apiErrorKey, globalApiErrorKey, isAccountBlocked } from './api-error';

const httpError = (status: number, error: unknown = null) =>
  new HttpErrorResponse({ status, error, url: '/api/orders' });

describe('api-error', () => {
  it('rozpozná zablokovaný účet podle zprávy z backendu', () => {
    expect(isAccountBlocked(httpError(403, 'Your account has been blocked.'))).toBe(true);
    expect(isAccountBlocked(httpError(403, 'Admin access required.'))).toBe(false);
    expect(isAccountBlocked(httpError(403, { message: 'Your account has been blocked.' }))).toBe(
      true,
    );
  });

  it('vybere konkrétní klíč podle statusu, jinak fallback', () => {
    const map = { 404: 'order.errors.notFound', 409: 'order.form.conflict' };

    expect(
      apiErrorKey(httpError(409, 'Only orders in IN_QUEUE…'), 'order.form.updateError', map),
    ).toBe('order.form.conflict');
    expect(apiErrorKey(httpError(404, 'Order not found.'), 'order.form.updateError', map)).toBe(
      'order.errors.notFound',
    );
    expect(apiErrorKey(httpError(500), 'order.form.updateError', map)).toBe(
      'order.form.updateError',
    );
    expect(apiErrorKey(new Error('x'), 'order.form.updateError', map)).toBe(
      'order.form.updateError',
    );
  });

  it('zablokovaný účet má přednost před mapou statusů', () => {
    expect(
      apiErrorKey(httpError(403, 'Your account has been blocked.'), 'common.state.loadError', {
        403: 'order.errors.forbidden',
      }),
    ).toBe('common.errors.blocked');
  });

  it('globální chyby: 401, zablokovaný účet, 5xx, výpadek spojení', () => {
    expect(globalApiErrorKey(httpError(401))).toBe('common.errors.unauthorized');
    expect(globalApiErrorKey(httpError(403, 'Your account has been blocked.'))).toBe(
      'common.errors.blocked',
    );
    expect(globalApiErrorKey(httpError(503))).toBe('common.errors.server');
    expect(globalApiErrorKey(httpError(0))).toBe('common.errors.network');
    expect(globalApiErrorKey(httpError(403, 'Admin access required.'))).toBeNull();
    expect(globalApiErrorKey(httpError(404))).toBeNull();
    expect(globalApiErrorKey(httpError(409))).toBeNull();
  });
});
