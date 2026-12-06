/**
 * Bounded in-memory sliding-window rate limiter.
 */
export class RateLimiter {
  constructor({ windowMs = 60_000, maxRequests = 60, maxKeys = 5_000, clock = () => Date.now() } = {}) {
    this.windowMs = windowMs;
    this.maxRequests = maxRequests;
    this.maxKeys = maxKeys;
    this.clock = clock;
    this.buckets = new Map();
  }

  check(key) {
    const now = this.clock();
    const cutoff = now - this.windowMs;

    if (this.buckets.size >= this.maxKeys) {
      this.prune(cutoff);
    }

    const existing = this.buckets.get(key) || [];
    const recent = existing.filter((ts) => ts > cutoff);

    if (recent.length >= this.maxRequests) {
      this.buckets.set(key, recent);
      const retryAfterSec = Math.max(1, Math.ceil((recent[0] + this.windowMs - now) / 1000));
      return { allowed: false, remaining: 0, retryAfterSec };
    }

    recent.push(now);
    this.buckets.set(key, recent);
    return { allowed: true, remaining: this.maxRequests - recent.length, retryAfterSec: 0 };
  }

  prune(cutoff) {
    for (const [k, list] of this.buckets.entries()) {
      const valid = list.filter((ts) => ts > cutoff);
      if (valid.length === 0) {
        this.buckets.delete(k);
      } else {
        this.buckets.set(k, valid);
      }
    }
    if (this.buckets.size >= this.maxKeys) {
      this.buckets.clear();
    }
  }
}

export function rateLimitMiddleware(limiter) {
  return (req, res, next) => {
    const key = req.user?.uid || req.ip || 'anonymous';
    const result = limiter.check(`${req.path}:${key}`);
    if (!result.allowed) {
      res.setHeader('Retry-After', String(result.retryAfterSec));
      return res.status(429).json({ error: 'RATE_LIMIT_EXCEEDED' });
    }
    next();
  };
}
