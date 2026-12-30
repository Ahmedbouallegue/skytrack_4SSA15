/** Live Chrome smoke for Keycloak, Mailpit, Angular, Gateway and PostgreSQL. */
const { chromium } = require('playwright-core');
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');

const app = 'http://localhost:4200';
const keycloak = 'http://localhost:8089';
const mailpit = 'http://localhost:8025';
const users = '/api/users';
const own = users + '/me';
const preferences = '/api/preferences/me';
const compose = ['compose', '--env-file', '.env.keycloak.local'];
const local = Object.fromEntries(fs.readFileSync('.env.keycloak.local', 'utf8').replace(/^\uFEFF/, '')
  .split(/\r?\n/).filter(line => /^[A-Z_]+=/.test(line)).map(line => {
    const separator = line.indexOf('=');
    return [line.slice(0, separator), line.slice(separator + 1).trim().replace(/^(['"])(.*?)\1$/, '$2')];
  }));
const adminPassword = local.SKYTRACK_DEMO_ADMIN_PASSWORD;
let stage = 'launch Chrome';

function account() {
  const username = 'registration-smoke-' + randomUUID().slice(0, 12);
  return { username, email: username + '@example.invalid', password: 'SkyTrack!' + randomUUID() };
}

function watch(page, method, path) {
  return page.waitForResponse(reply => reply.url() === app + path && reply.request().method() === method);
}

async function signInPage(page) {
  await page.goto(app + '/admin');
  await page.waitForURL(app + '/login');
  await page.getByRole('button', { name: 'Se connecter avec Keycloak' }).click();
  await page.waitForURL(url => url.origin === keycloak && url.pathname.endsWith('/auth'));
  assert.equal(new URL(page.url()).searchParams.get('code_challenge_method'), 'S256');
  await page.getByRole('link', { name: /forgot password/i }).waitFor();
}

async function login(page, username, password) {
  await signInPage(page);
  const token = watchToken(page);
  await page.locator('#username').fill(username);
  await page.locator('#password').fill(password);
  await page.locator('#kc-login').click();
  await page.waitForURL(app + '/admin');
  return token;
}

async function openRegistration(page) {
  await signInPage(page);
  await page.getByRole('link', { name: 'Register', exact: true }).click();
  await page.locator('#kc-register-form').waitFor();
  assert.equal(await page.locator('#kc-register-form select').count(), 0);
}

async function submit(page, identity) {
  for (const [field, value] of Object.entries({
    username: identity.username, email: identity.email,
    firstName: identity.firstName ?? 'SkyTrack', lastName: 'Registration',
  })) await page.locator('#' + field).fill(value);
  await page.locator('#kc-register-form input[type=submit], #kc-register-form button[type=submit]').click();
}

async function watchToken(page) {
  const reply = await page.waitForResponse(response => response.ok() &&
    response.url() === keycloak + '/realms/skytrack/protocol/openid-connect/token');
  return (await reply.json()).access_token;
}

function tokenClaims(token) {
  return JSON.parse(Buffer.from(token.split('.')[1], 'base64url'));
}

async function messages(page, address) {
  const reply = await page.request.get(mailpit + '/api/v1/search', { params: { query: 'to:' + address } });
  assert.equal(reply.status(), 200);
  return (await reply.json()).messages;
}

async function mailLink(page, address, kind) {
  const deadline = Date.now() + 15_000;
  while (Date.now() < deadline) {
    for (const entry of await messages(page, address)) {
      const reply = await page.request.get(mailpit + '/api/v1/message/' + entry.ID);
      assert.equal(reply.status(), 200);
      const message = await reply.json();
      assert.equal(message.From.Address, 'no-reply@skytrack.local');
      for (const match of message.Text.matchAll(/https?:\/\/[^\s<>]+/g)) {
        const url = new URL(match[0]);
        const token = url.searchParams.get('key');
        if (url.origin === keycloak && url.pathname.endsWith('/login-actions/action-token') && token &&
          tokenClaims(token).typ === kind) return { url, claims: tokenClaims(token) };
      }
    }
    await new Promise(resolve => setTimeout(resolve, 500));
  }
  throw new Error('Expected email did not arrive');
}

async function followAction(page, url) {
  await page.goto(url.toString());
  const proceed = page.getByRole('link', { name: /click here to proceed/i });
  if (await proceed.isVisible()) await proceed.click();
}

async function verifyRegistration(page, identity, {
  beforeVerification = async () => {}, testPasswordPolicy = false, onToken,
} = {}) {
  await openRegistration(page);
  await submit(page, identity);
  const mail = await mailLink(page, identity.email, 'verify-email');
  assert.equal(mail.claims.exp - mail.claims.iat, 1800);
  assert.equal(new URL(page.url()).origin, keycloak);
  const credentials = Buffer.from('analytics-preferences-service:' + local.SKYTRACK_ANALYTICS_CLIENT_SECRET)
    .toString('base64');
  const directGrant = await page.request.post(keycloak + '/realms/skytrack/protocol/openid-connect/token', {
    headers: { Authorization: 'Basic ' + credentials },
    form: { grant_type: 'password', username: identity.username, password: identity.password },
  });
  assert.equal(directGrant.status(), 400);
  assert.equal((await directGrant.json()).error, 'invalid_grant');
  await beforeVerification();
  await followAction(page, mail.url);
  if (testPasswordPolicy) {
    await completePassword(page, 'Short!');
    await page.getByText(/minimum length|at least 12/i).first().waitFor();
    await completePassword(page, identity.password, 'DifferentPassword123!');
    await page.locator('#input-error-password-confirm').waitFor();
  }
  const profile = watch(page, 'GET', own);
  const token = watchToken(page);
  await completePassword(page, identity.password);
  const accessToken = await token;
  const [profileResponse, concurrent] = await Promise.all([profile, onToken?.(accessToken)]);
  return [profileResponse, accessToken, concurrent];
}

async function requestReset(page, identifier) {
  await signInPage(page);
  await page.getByRole('link', { name: /forgot password/i }).click();
  await page.locator('#username').fill(identifier);
  await page.locator('#kc-reset-password-form input[type=submit], #kc-reset-password-form button[type=submit]').click();
  return (await page.getByText(/you should receive an email shortly/i).innerText()).trim();
}

async function completePassword(page, password, confirmation = password) {
  const field = page.locator('#password-new');
  await field.fill(password);
  await page.locator('#password-confirm').fill(confirmation);
  await field.locator('xpath=ancestor::form').locator('button[type=submit], input[type=submit]').first().click();
}

async function rejectedLogin(browser, username, password) {
  const page = await browser.newPage();
  try {
    await signInPage(page);
    await page.locator('#username').fill(username);
    await page.locator('#password').fill(password);
    await page.locator('#kc-login').click();
    await page.getByText(/invalid username or password/i).first().waitFor();
  } finally {
    await page.context().close();
  }
}

async function rejectedAction(browser, url, reason) {
  const page = await browser.newPage();
  try {
    await page.goto(url.toString());
    await page.getByText(reason).first().waitFor();
    assert.equal(await page.locator('#password-new').count(), 0);
  } finally {
    await page.context().close();
  }
}

async function recoverPassword(browser, identity) {
  const page = await browser.newPage();
  const unknown = await browser.newPage();
  const password = account().password;
  try {
    const knownNotice = await requestReset(page, identity.email);
    const missing = account().email;
    assert.equal(await requestReset(unknown, missing), knownNotice);
    assert.equal((await messages(unknown, missing)).length, 0);
    const mail = await mailLink(page, identity.email, 'reset-credentials');
    assert.equal(mail.claims.exp - mail.claims.iat, 300);
    await followAction(page, mail.url);
    await completePassword(page, 'Short!');
    await page.getByText(/minimum length|at least 12/i).first().waitFor();
    await completePassword(page, password);
    await page.waitForURL(url => url.origin === app || awaitLoginPath(url));
    await rejectedAction(browser, mail.url, /already been used|invalid code|expired/i);
    await rejectedLogin(browser, identity.username, identity.password);
    return password;
  } finally {
    await unknown.context().close();
    await page.context().close();
  }
}

function awaitLoginPath(url) {
  return url.origin === keycloak && url.pathname.endsWith('/auth');
}

async function setTemporaryPassword(page, subject, password) {
  const reply = await page.request.post(keycloak + '/realms/master/protocol/openid-connect/token', {
    form: { client_id: 'admin-cli', grant_type: 'password',
      username: local.KEYCLOAK_ADMIN_USERNAME, password: local.KEYCLOAK_ADMIN_PASSWORD },
  });
  assert.equal(reply.status(), 200);
  const token = (await reply.json()).access_token;
  const reset = await page.request.put(keycloak + '/admin/realms/skytrack/users/' + encodeURIComponent(subject) +
    '/reset-password', { headers: { Authorization: 'Bearer ' + token },
    data: { type: 'password', temporary: true, value: password } });
  assert.equal(reset.status(), 204);
}

async function api(page, method, path, status, token, data) {
  const response = await page.request.fetch(app + path, {
    method, data, headers: token ? { Authorization: 'Bearer ' + token } : {},
  });
  assert.equal(response.status(), status, method + ' ' + path);
  return status === 204 || status >= 400 ? undefined : response.json();
}

async function rejected(browser, identity, field) {
  const page = await browser.newPage();
  try {
    await openRegistration(page);
    await page.locator('#kc-register-form').evaluate(form => { form.noValidate = true; });
    await submit(page, identity);
    await page.locator('#input-error-' + field).waitFor({ timeout: 10_000 });
    assert.equal(new URL(page.url()).origin, keycloak);
  } finally {
    await page.context().close();
  }
}

async function collision(browser, admin, adminToken, field) {
  const identity = account();
  const reservation = {
    username: field === 'email' ? identity.username + '-reserved' : identity.username,
    email: field === 'username' ? 'reserved-' + identity.email : identity.email,
    firstName: 'Reserved', lastName: 'Profile', active: true,
  };
  const pending = await api(admin, 'POST', users, 201, adminToken, reservation);
  const path = users + '/' + pending.id;
  const page = await browser.newPage();
  try {
    const [initialProfile, token] = await verifyRegistration(page, identity, {
      beforeVerification: async () => {
        assert.deepEqual(await api(admin, 'GET', path, 200, adminToken), pending);
      },
    });
    if (field === 'both') {
      assert.equal(initialProfile.status(), 200);
      const linked = await initialProfile.json();
      assert.equal(linked.id, pending.id);
      assert.equal(linked.linked, true);
      return;
    }
    assert.equal(initialProfile.status(), 409);
    await api(page, 'PUT', own, 409, token, { firstName: 'Attempt', lastName: 'Collision' });
    assert.deepEqual(await api(admin, 'GET', path, 200, adminToken), pending);
    await page.getByRole('link', { name: 'Mon profil' }).click();
    await page.getByRole('alert').filter({ hasText: 'Contactez un administrateur SkyTrack' }).waitFor();
  } finally {
    await page.context().close();
    await api(admin, 'DELETE', path, 204, adminToken);
  }
}

async function checkRegistration(browser, admin, adminToken, identity) {
  const page = await browser.newPage();
  let profile;
  try {
    stage = 'register, prove protected access is blocked, and verify email from Mailpit';
    const [first, token, parallel] = await verifyRegistration(page, identity, {
      beforeVerification: async () => {
        const profiles = await api(admin, 'GET', users, 200, adminToken);
        assert(!profiles.some(row => row.username === identity.username));
        await api(page, 'GET', own, 401);
      },
      testPasswordPolicy: true,
      onToken: bearer => Promise.all(Array.from({ length: 12 }, () => api(page, 'GET', own, 200, bearer))),
    });
    stage = 'check verified claims and provision through concurrent authenticated requests';
    const claims = tokenClaims(token);
    assert.equal(claims.iss, keycloak + '/realms/skytrack');
    assert.equal(claims.azp, 'skytrack-web');
    assert.equal(claims.email_verified, true);
    assert.deepEqual(claims.resource_access['analytics-preferences-service'].roles, ['user']);
    assert.equal(first.status(), 200);
    profile = await first.json();
    assert(Number.isSafeInteger(profile.id) && profile.id > 0);
    assert(profile.linked && profile.active);
    assert.equal(profile.username, identity.username);
    assert.equal(profile.email, identity.email);
    assert.equal(profile.firstName, 'SkyTrack');
    assert.equal(profile.lastName, 'Registration');
    for (const result of parallel) assert.equal(result.id, profile.id);
    const subject = execFileSync('docker', [...compose, 'exec', '-T', 'user-db',
      'psql', '-XAt', '-U', 'skytrack_users', '-d', 'skytrack_users', '-c',
      'SELECT "KeycloakSubject" FROM user_profiles WHERE "Id" = ' + profile.id], { encoding: 'utf8' }).trim();
    assert.equal(subject, claims.sub);

    stage = 'edit Mon profil and deny anonymous or cross-account access';
    await page.waitForURL(app + '/admin');
    await page.getByRole('link', { name: 'Mon profil' }).click();
    await page.locator('#my-first').fill('Updated');
    const save = watch(page, 'PUT', own);
    await page.getByRole('button', { name: 'Enregistrer' }).click();
    assert.equal((await save).status(), 200);
    assert.equal((await api(page, 'GET', own, 200, token)).firstName, 'Updated');
    await api(page, 'GET', own, 401);
    await api(page, 'GET', users, 403, token);
    const adminProfile = await api(admin, 'GET', own, 200, adminToken);
    await api(page, 'GET', users + '/' + adminProfile.id, 403, token);
    await api(page, 'PUT', users + '/' + adminProfile.id, 403, token, {});
    await page.goto(app + '/admin/utilisateurs');
    await page.waitForURL(app + '/admin');

    stage = 'create and update personal preferences';
    await page.getByRole('link', { name: 'Mes préférences' }).click();
    await page.locator('#unit').selectOption('FAHRENHEIT');
    const created = watch(page, 'POST', preferences);
    await page.getByRole('button', { name: 'Enregistrer' }).click();
    assert.equal((await created).status(), 201);
    await page.locator('#unit').selectOption('CELSIUS');
    const updated = watch(page, 'PUT', preferences);
    await page.getByRole('button', { name: 'Enregistrer' }).click();
    assert.equal((await updated).status(), 200);
    const savedPreferences = await api(page, 'GET', preferences, 200, token);
    assert.equal(savedPreferences.temperatureUnit, 'CELSIUS');

    stage = 'recover through Mailpit, compare the generic response and reject reused links and old credentials';
    await logout(page);
    const resetPassword = await recoverPassword(browser, identity);
    const resetToken = await login(page, identity.username, resetPassword);
    assert.equal((await api(page, 'GET', own, 200, resetToken)).id, profile.id);
    assert.deepEqual(await api(page, 'GET', preferences, 200, resetToken), savedPreferences);
    assert.deepEqual(tokenClaims(resetToken).resource_access['analytics-preferences-service'].roles, ['user']);
    console.log('Forgot Password delivery, generic responses, password policy, single use and old-password rejection passed.');

    stage = 'change the password from Mon profil and return to Angular';
    await page.getByRole('link', { name: 'Mon profil' }).click();
    await page.getByRole('button', { name: 'Changer le mot de passe' }).click();
    await page.waitForURL(url => url.origin === keycloak && url.searchParams.get('kc_action') === 'UPDATE_PASSWORD');
    await page.locator('#password').fill(resetPassword);
    await page.locator('#kc-login').click();
    const changedPassword = account().password;
    await completePassword(page, changedPassword);
    await page.waitForURL(app + '/admin/mon-profil');
    await logout(page);
    const newToken = await login(page, identity.username, changedPassword);
    await rejectedLogin(browser, identity.username, resetPassword);
    assert.equal((await api(page, 'GET', own, 200, newToken)).id, profile.id);
    assert.deepEqual(await api(page, 'GET', preferences, 200, newToken), savedPreferences);
    console.log('Authenticated password change, return to Mon profil and profile and preference preservation passed.');

    if (process.argv.includes('--restart-user-service')) {
      stage = 'restart User Service and check PostgreSQL persistence';
      execFileSync('docker', [...compose, 'restart', 'user-service'], { timeout: 45_000 });
      execFileSync('docker', [...compose, 'up', '-d', '--no-deps', '--wait', 'user-service'], { timeout: 90_000 });
      const deadline = Date.now() + 90_000;
      let restored;
      while (Date.now() < deadline && !restored) {
        const response = await page.request.get(app + own, { headers: { Authorization: 'Bearer ' + newToken } });
        if (response.ok()) restored = await response.json();
        else await new Promise(resolve => setTimeout(resolve, 2000));
      }
      assert.equal(restored?.id, profile.id);
      assert.equal(restored.firstName, 'Updated');
      console.log('New profile persistence across User Service restart passed.');
    }

    stage = 'deactivate, reset the password as administrator and verify the profile stays inactive';
    await api(admin, 'DELETE', users + '/' + profile.id, 204, adminToken);
    await logout(page);
    const temporaryPassword = account().password;
    await setTemporaryPassword(admin, claims.sub, temporaryPassword);
    await signInPage(page);
    await page.locator('#username').fill(identity.username);
    await page.locator('#password').fill(temporaryPassword);
    await page.locator('#kc-login').click();
    const browserToken = watchToken(page);
    await completePassword(page, account().password);
    const inactiveToken = await browserToken;
    await api(page, 'GET', own, 403, inactiveToken);
    await api(page, 'PUT', own, 403, inactiveToken, { firstName: 'Attempt', lastName: 'Reactivate' });
    const matching = (await api(admin, 'GET', users, 200, adminToken)).filter(row => row.username === identity.username);
    assert.equal(matching.length, 1);
    assert.equal(matching[0].id, profile.id);
    assert.equal(matching[0].active, false);
    assert.deepEqual(await api(page, 'GET', preferences, 200, inactiveToken), savedPreferences);
    assert.deepEqual(tokenClaims(inactiveToken).resource_access['analytics-preferences-service'].roles, ['user']);
    console.log('Administrator temporary-password reset required a new password and preserved deactivation.');
  } finally {
    await page.context().close();
    if (profile) await api(admin, 'DELETE', users + '/' + profile.id, 204, adminToken);
  }
}

async function logout(page) {
  await page.getByRole('button', { name: 'Déconnexion', exact: true }).click();
  await page.waitForURL(app + '/login');
}

async function checkExpiry(browser) {
  const page = await browser.newPage();
  const identity = account();
  let profileId;
  try {
    stage = 'send a reset email for the expiration test';
    const [profile] = await verifyRegistration(page, identity);
    assert.equal(profile.status(), 200);
    profileId = (await profile.json()).id;
    await page.waitForURL(app + '/admin');
    await logout(page);
    await requestReset(page, identity.username);
    const mail = await mailLink(page, identity.email, 'reset-credentials');
    assert.equal(mail.claims.exp - mail.claims.iat, 300);
    stage = 'wait for the untouched reset link to expire';
    console.log('Waiting for a real Keycloak reset link to expire without opening it.');
    await new Promise(resolve => setTimeout(resolve, Math.max(0, mail.claims.exp * 1000 + 2_000 - Date.now())));
    await rejectedAction(browser, mail.url, /expired/i);
    console.log('An untouched, expired password reset link was rejected.');
  } finally {
    await page.context().close();
    if (profileId) {
      const admin = await browser.newPage();
      const adminToken = await login(admin, 'skytrack-admin', adminPassword);
      await api(admin, 'DELETE', users + '/' + profileId, 204, adminToken);
      await admin.context().close();
    }
  }
}

(async () => {
  const browser = await chromium.launch({ executablePath: process.env.SKYTRACK_CHROME });
  try {
    if (process.argv.includes('--expiry-only')) {
      await checkExpiry(browser);
      return;
    }
    stage = 'sign in as the existing administrator';
    const admin = await browser.newPage();
    const adminToken = await login(admin, 'skytrack-admin', adminPassword);
    const identity = account();
    await checkRegistration(browser, admin, adminToken, identity);
    console.log('Native registration, role, subject, concurrent provisioning, ownership, preferences and deactivation passed.');

    stage = 'reject duplicate username and email';
    await rejected(browser, { ...account(), username: identity.username }, 'username');
    await rejected(browser, { ...account(), email: identity.email }, 'email');
    stage = 'reject invalid email and missing required fields';
    await rejected(browser, { ...account(), email: 'invalid@' }, 'email');
    await rejected(browser, { ...account(), firstName: '' }, 'firstName');
    console.log('Duplicate username and email, invalid email, weak password and password confirmation checks passed.');

    stage = 'verify collision protection and preserve an exact legacy match after email verification';
    await collision(browser, admin, adminToken, 'username');
    await collision(browser, admin, adminToken, 'email');
    await collision(browser, admin, adminToken, 'both');
    console.log('Single-field collisions were rejected and the exact legacy match linked only after email proof.');
  } finally {
    await browser.close();
  }
})().catch(error => {
  console.error('Registration smoke failed at ' + stage + ' (' + error.name + ').');
  for (const frame of error.stack?.split('\n').slice(1) ?? []) {
    if (/^\s+at .*registration_browser_smoke\.cjs:\d+/.test(frame)) console.error(frame);
  }
  process.exitCode = 1;
});
