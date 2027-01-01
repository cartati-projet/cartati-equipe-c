import { HttpErrorResponse } from '@angular/common/http';
import { describeError, errorCode } from './errors';

const http = (status: number, body: unknown) => new HttpErrorResponse({ status, error: body });

describe('describeError', () => {
  it('translates known codes', () => {
    expect(describeError(http(401, { code: 'INVALID_CREDENTIALS' }))).toContain('incorrect');
    expect(describeError(http(403, { code: 'ACCOUNT_BLOCKED' }))).toContain('bloqué');
    expect(describeError(http(422, { code: 'LIMIT_ABOVE_CEILING' }))).toContain('maximum');
  });

  it('never leaks technical details of server errors', () => {
    const message = describeError(http(500, { detail: 'NullPointerException at com.bankati...' }));
    expect(message).not.toContain('NullPointer');
  });

  it('explains network failures', () => {
    expect(describeError(http(0, null))).toContain('joindre');
  });

  it('exposes the stable code', () => {
    expect(errorCode(http(404, { code: 'CARD_NOT_FOUND' }))).toBe('CARD_NOT_FOUND');
    expect(errorCode(new Error('x'))).toBeNull();
  });
});
