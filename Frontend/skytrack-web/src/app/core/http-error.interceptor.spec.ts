import { HttpErrorResponse } from '@angular/common/http';
import { errorMessage } from './http-error.interceptor';

const msg = (error: unknown) => errorMessage(new HttpErrorResponse({ status: 400, error }));

describe('errorMessage', () => {
  it('lit un ProblemDetail', () =>
    expect(msg({ detail: 'Validation failed', errors: { name: 'required' } })).toBe('Validation failed (name : required)'));
  it('lit un ApiError (analytics)', () =>
    expect(msg({ message: 'KO', validationErrors: { userId: 'required' } })).toBe('KO (userId : required)'));
  it('lit un ApiError (forecast)', () => expect(msg({ message: 'KO', details: ['date : x'] })).toBe('KO (date : x)'));
  it('accepte un corps vide ou du texte', () => {
    expect(msg(null)).toContain('injoignable');
    expect(msg('<html>')).toContain('injoignable');
  });
});
