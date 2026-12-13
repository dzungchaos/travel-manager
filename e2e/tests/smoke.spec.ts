import { test, expect } from '@playwright/test';

// Starter test. Replace and extend with your critical user flows (sign in, search, checkout...),
// one file per flow, written from the acceptance criteria in docs/superpowers/specs/.
// Keep tests independent and use test accounts/data only: they run against staging.
test('home page loads', async ({ page }) => {
  const response = await page.goto('/');
  expect(response, 'no response from BASE_URL').not.toBeNull();
  expect(response!.status()).toBeLessThan(400);
});
