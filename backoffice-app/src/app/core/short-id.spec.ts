import { shortId } from './short-id';

describe('shortId', () => {
  it('shortens a UUID to its first 8 characters', () => {
    expect(shortId('123e4567-e89b-12d3-a456-426614174000')).toBe('123e4567…');
  });
  it('keeps short values and handles missing ones', () => {
    expect(shortId('abc')).toBe('abc');
    expect(shortId(null)).toBe('—');
    expect(shortId(undefined)).toBe('—');
  });
});
