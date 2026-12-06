export const PLANS = Object.freeze({
  daily: {
    id: 'daily',
    name: 'Daily',
    priceInr: 19,
    amountPaise: 1900,
    durationHours: 24,
    currency: 'INR'
  },
  weekly: {
    id: 'weekly',
    name: 'Weekly',
    priceInr: 99,
    amountPaise: 9900,
    durationHours: 24 * 7,
    currency: 'INR'
  },
  monthly: {
    id: 'monthly',
    name: 'Monthly',
    priceInr: 299,
    amountPaise: 29900,
    durationHours: 24 * 30,
    currency: 'INR'
  }
});

export function validatePlan(planId) {
  if (!planId || typeof planId !== 'string') return null;
  return PLANS[planId.toLowerCase()] ?? null;
}
