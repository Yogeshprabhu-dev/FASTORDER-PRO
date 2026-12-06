import test from 'node:test';
import assert from 'node:assert/strict';
import { RateLimiter } from '../security/rateLimiter.mjs';

test('rate limiter blocks requests exceeding threshold and resets after window', () => {
  let now = 1_000_000;
  const limiter = new RateLimiter({ windowMs: 10_000, maxRequests: 3, clock: () => now });

  assert.equal(limiter.check('user-1').allowed, true);
  assert.equal(limiter.check('user-1').allowed, true);
  assert.equal(limiter.check('user-1').allowed, true);

  const blocked = limiter.check('user-1');
  assert.equal(blocked.allowed, false);
  assert.equal(blocked.remaining, 0);
  assert.equal(blocked.retryAfterSec > 0, true);

  // Different key unaffected
  assert.equal(limiter.check('user-2').allowed, true);

  // Advance past window
  now += 11_000;
  assert.equal(limiter.check('user-1').allowed, true);
});
