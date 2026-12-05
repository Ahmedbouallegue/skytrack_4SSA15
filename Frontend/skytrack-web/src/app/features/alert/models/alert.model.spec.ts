import { parseIds } from './alert.model';

it('parseIds', () => {
  expect(parseIds(' 1, 2')).toEqual([1, 2]);
  expect(parseIds(' ')).toEqual([]);
});
