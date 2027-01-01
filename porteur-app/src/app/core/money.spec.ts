import { centsToInput, formatMoney, groupCardNumber, parseMoneyToCents } from './money';

describe('money', () => {
  it('formats cents without floating point', () => {
    expect(formatMoney(12550).replace(/\s/g, ' ')).toBe('125,50 MAD');
    expect(formatMoney(5).replace(/\s/g, ' ')).toBe('0,05 MAD');
    expect(formatMoney(123456789).replace(/\s/g, ' ')).toBe('1 234 567,89 MAD');
    expect(formatMoney(-250).replace(/\s/g, ' ')).toBe('-2,50 MAD');
  });

  it('parses user input to integer cents', () => {
    expect(parseMoneyToCents('125')).toBe(12500);
    expect(parseMoneyToCents('125,5')).toBe(12550);
    expect(parseMoneyToCents('125.50')).toBe(12550);
    expect(parseMoneyToCents(' 0,05 ')).toBe(5);
    expect(parseMoneyToCents('1 500')).toBe(150000);
  });

  it('never produces the floating point errors of 0.1 + 0.2', () => {
    expect(parseMoneyToCents('0,1')! + parseMoneyToCents('0,2')!).toBe(30);
    expect(parseMoneyToCents('19,99')).toBe(1999);
    expect(parseMoneyToCents('1,15')).toBe(115);
  });

  it('rejects anything that is not a plain amount', () => {
    for (const bad of ['', 'abc', '-5', '1,234', '1.2.3', '1e5', '12,', ',5', '10 MAD', '1000000000']) {
      expect(parseMoneyToCents(bad)).toBeNull();
    }
  });

  it('round-trips through the input format', () => {
    expect(parseMoneyToCents(centsToInput(98765))).toBe(98765);
  });

  it('groups a card number by four', () => {
    expect(groupCardNumber('4000000000000002')).toBe('4000 0000 0000 0002');
    expect(groupCardNumber('400000******0002')).toBe('4000 00** **** 0002');
  });
});
