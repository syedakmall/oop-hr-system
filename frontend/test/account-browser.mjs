import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';

/** Runs only against the disposable Stage 7 account fixture started by session-browser.mjs. */
export async function verifyAccountScreens({ evaluate, send, navigate, click, until, heading, contains, signIn,
  logout, viewport, pageLink, advance, admin, existingPassword }) {
  const password = randomUUID(), next = randomUUID();
  const generic = 'Unable to verify these activation details.';
  async function button(label) {
    const expr = `[...document.querySelectorAll('button')].find(b => b.textContent.trim() === ${JSON.stringify(label)} && !b.disabled)`;
    await until(() => evaluate(`Boolean(${expr})`), label);
    await evaluate(`(${expr}).click()`);
  }
  async function fill(name, value) {
    await evaluate(`(() => {
      const input = document.querySelector('input[name=' + ${JSON.stringify(name)} + ']');
      Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(input, ${JSON.stringify(value)});
      input.dispatchEvent(new Event('input', {bubbles:true}));
    })()`);
  }
  async function submitExpect(label, error) {
    await button(label);
    await until(() => evaluate(`document.querySelector('[role=alert]')?.textContent.includes(${JSON.stringify(error)}) &&
      !document.querySelector('form fieldset')?.disabled`), 'Java validation feedback');
  }
  async function adminLogin() { await signIn('office', admin); await heading('Dashboard'); }
  async function detail(status) {
    await navigate('/employees/E003');
    await until(() => evaluate(`document.querySelector('.account-access dd')?.textContent === ${JSON.stringify(status)}`), status);
  }
  async function issue(reissue = false) {
    await button(reissue ? 'Reissue activation code' : 'Generate activation code');
    await button('Confirm issuance');
    await until(() => evaluate("Boolean(document.querySelector('.issued-code code'))"), 'issued code');
    const code = await evaluate("document.querySelector('.issued-code code').textContent");
    assert.ok(await evaluate("Boolean(document.querySelector('.account-access time[datetime]')?.textContent)"));
    await button('Done');
    assert.ok(!await evaluate("Boolean(document.querySelector('.issued-code'))"));
    return code;
  }
  async function begin() { await click('a[href="/activate"]'); await heading('Activate your account'); }
  async function details(email, code) {
    await fill('employeeId', 'E003'); await fill('email', email); await fill('code', code);
  }
  async function cleanBrowser(secrets) {
    const clean = await evaluate(`(() => {
      const text = [location.href, JSON.stringify(history.state), JSON.stringify(localStorage), JSON.stringify(sessionStorage),
        ...performance.getEntriesByType('resource').map(e => e.name)].join(' ');
      return ${JSON.stringify(secrets)}.every(secret => !text.includes(secret));
    })()`);
    assert.ok(clean, 'No test secret appears in URLs, history state or web storage');
  }
  async function fits() {
    assert.ok(await evaluate('document.documentElement.scrollWidth <= innerWidth'), 'Page fits viewport');
  }
  async function checkMaskedFields(includeCurrent) {
    const expected = [
      ['newPassword', 'New password', 'password', 'new-password'],
      ['confirmation', 'Confirm new password', 'password', 'new-password'],
    ];
    if (includeCurrent) expected.unshift(['currentPassword', 'Current password', 'password', 'current-password']);
    assert.deepEqual(await evaluate(`Array.from(document.querySelectorAll('form input'), input =>
      [input.name, input.labels[0]?.textContent, input.type, input.autocomplete])`), expected);
    assert.equal(await evaluate("document.querySelectorAll('form .field button').length"), 0);
  }

  await navigate('/login');
  await adminLogin();
  await detail('Not activated');
  const email = await evaluate("[...document.querySelectorAll('dt')].find(el => el.textContent === 'Email').nextElementSibling.textContent");
  const expired = await issue();
  await logout();
  await advance('next-day');
  await begin();
  await details(email, expired);
  await submitExpect('Verify details', generic);
  await click('a[href="/login"]');
  await adminLogin();
  await detail('Code expired');
  const locked = await issue(true);
  await logout();
  await begin();
  await details(email, 'incorrect');
  for (let i = 0; i < 5; i++) await submitExpect('Verify details', generic);
  await details(email, locked);
  await submitExpect('Verify details', generic);
  await click('a[href="/login"]');
  await adminLogin();
  await detail('Code locked');
  const first = await issue(true);
  await button('Reissue activation code');
  await button('Cancel');
  await logout();
  await begin(); await details(email, first);
  await button('Verify details'); await heading('Create your password'); // cancellation kept first code valid
  await button('Back to activation details');
  assert.equal(await evaluate("document.querySelector('[name=code]').value"), '');
  await click('a[href="/login"]');
  await adminLogin();
  await detail('Code issued');
  const code = await issue(true);
  await cleanBrowser([code, admin]);
  await detail('Code issued');
  assert.ok(!await evaluate("Boolean(document.querySelector('.issued-code'))"), 'Status cannot redisplay the code');
  await logout();
  console.log('PASS: admin status, private issuance, expiry, five-attempt lock, confirmation, cancellation and reissue');

  await advance('next-minute');
  await viewport(390, 844);
  await begin(); await fits();
  await details(email, first);
  await submitExpect('Verify details', generic);
  await details(email, code);
  await button('Verify details'); await heading('Create your password'); await fits();
  await checkMaskedFields(false);
  await fill('newPassword', password); await fill('confirmation', next);
  await submitExpect('Activate account', 'Enter and confirm a non-empty password.');
  await fill('confirmation', password);
  await cleanBrowser([first, code, password, next]);
  await button('Activate account'); await heading('Sign in'); await contains('Account activated.');
  await begin(); await details(email, code);
  await submitExpect('Verify details', generic);
  await click('a[href="/login"]');
  await signIn('E003', password); await contains('Welcome,');
  await pageLink('/employee/performance'); await heading('My Performance');
  await pageLink('/employee/development'); await heading('My Development');
  await click('.menu-btn'); await click('a[href="/employee/settings"]'); await heading('Account Settings');
  await fits();
  await checkMaskedFields(true);
  async function passwordFields(current, confirm) {
    await fill('currentPassword', current); await fill('newPassword', next); await fill('confirmation', confirm);
  }
  await passwordFields(next, next);
  await submitExpect('Save password', 'Current password could not be verified.');
  await passwordFields(password, password);
  await submitExpect('Save password', 'Enter and confirm a non-empty password.');
  await passwordFields(password, next);
  await button('Save password'); await heading('Sign in'); await contains('Password changed.');
  await cleanBrowser([code, password, next]);
  await signIn('E003', password); await contains('Incorrect username or password.');
  await signIn('E003', next); await contains('Welcome,');
  await viewport(1440, 1000);
  await click('a[href="/employee/settings"]'); await heading('Account Settings'); await fits();
  const isolated = await send('Runtime.evaluate', {
    expression: "Promise.all([fetch('/api/accounts/E002/status').then(r => r.status), fetch('/api/me/overview?employeeId=E002').then(r => r.json()).then(s => s.employeeId)])",
    awaitPromise: true, returnByValue: true,
  });
  assert.deepEqual(isolated.result.value, [403, 'E003']);
  await logout();
  await signIn('E002', existingPassword); await contains('Welcome,'); await logout();
  await adminLogin(); await detail('Active');
  assert.ok(!await evaluate("Boolean(document.querySelector('.account-access button'))"));
  await navigate('/employees'); await heading('Employees');
  await cleanBrowser([code, password, next, existingPassword]);
  console.log('PASS: desktop/mobile activation and settings, Java feedback, replay rejection, password rotation, legacy login, roles and personal records');
}
