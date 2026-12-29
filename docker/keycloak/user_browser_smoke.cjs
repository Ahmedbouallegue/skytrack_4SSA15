/** Live Angular and Keycloak smoke test. Run from the repository root. */
const { chromium } = require('playwright-core');
const fs = require('node:fs');
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');

const values = Object.fromEntries(fs.readFileSync('.env.keycloak.local', 'utf8').replace(/^\uFEFF/, '')
  .split(/\r?\n/).filter(line => /^SKYTRACK_DEMO_(ADMIN|USER)_PASSWORD=/.test(line))
  .map(line => {
    const separator = line.indexOf('=');
    return [line.slice(0, separator), line.slice(separator + 1).trim().replace(/^(['"])(.*?)\1$/, '$2')];
  }));
const app = 'http://localhost:4200';
const identity = 'http://localhost:8089';
let stage = 'launch the browser';

async function login(page, role) {
  stage = 'sign in as ' + role;
  await page.goto(app + '/admin');
  await page.waitForURL(app + '/login');
  await page.getByRole('button', { name: 'Se connecter avec Keycloak' }).click();
  await page.waitForURL(url => url.origin === identity && url.pathname.endsWith('/auth'));
  assert.equal(new URL(page.url()).searchParams.get('code_challenge_method'), 'S256');
  await page.locator('#username').fill('skytrack-' + role);
  await page.locator('#password').fill(values['SKYTRACK_DEMO_' + role.toUpperCase() + '_PASSWORD']);
  await page.locator('#kc-login').click();
  await page.waitForURL(app + '/admin');
}

function response(page, method, path) {
  return page.waitForResponse(reply => reply.url() === app + path && reply.request().method() === method);
}

async function checkPersonal(page) {
  await login(page, 'user');
  stage = 'read and save a real personal profile';
  const selected = response(page, 'GET', '/api/users/me');
  await page.getByRole('link', { name: 'Mon profil' }).click();
  const get = await selected;
  assert.equal(get.status(), 200);
  const profile = await get.json();
  assert.equal(profile.username, 'skytrack-user');
  assert.equal(await page.locator('#my-first').inputValue(), profile.firstName);
  const save = response(page, 'PUT', '/api/users/me');
  await page.getByRole('button', { name: 'Enregistrer' }).click();
  const saved = await save;
  assert.equal(saved.status(), 200);
  assert.equal((await saved.json()).id, profile.id);
  assert.deepEqual(saved.request().postDataJSON(), { firstName: profile.firstName, lastName: profile.lastName });
  assert.equal(await page.getByRole('link', { name: 'Utilisateurs' }).count(), 0);
  stage = 'verify the administrator route guard';
  await page.goto(app + '/admin/utilisateurs');
  await page.waitForURL(app + '/admin');
}

async function checkManagement(page) {
  await login(page, 'admin');
  stage = 'check all dashboard health indicators';
  await page.getByText('9/9 en ligne', { exact: true }).waitFor({ timeout: 45_000 });
  stage = 'load the live user directory';
  const list = response(page, 'GET', '/api/users');
  await page.getByRole('link', { name: 'Utilisateurs' }).click();
  assert.equal((await list).status(), 200);
  await page.locator('#user-search').fill('skytrack-user');
  await page.getByRole('button', { name: 'Détails de skytrack-user', exact: true }).waitFor();

  stage = 'create a synthetic profile using Angular';
  const name = 'user-browser-' + randomUUID().slice(0, 8);
  await page.getByRole('button', { name: 'Nouveau profil' }).click();
  await page.locator('#managed-username').fill(name);
  await page.locator('#managed-email').fill(name + '@example.invalid');
  await page.locator('#managed-first').fill('Synthetic');
  await page.locator('#managed-last').fill('Browser');
  const creation = response(page, 'POST', '/api/users');
  await page.getByRole('button', { name: 'Enregistrer' }).click();
  const created = await creation;
  assert.equal(created.status(), 201);
  const path = '/api/users/' + (await created.json()).id;

  stage = 'edit, deactivate, reactivate and close the synthetic profile';
  await page.locator('#user-search').fill(name);
  await page.locator('#managed-first').fill('Edited');
  const edit = response(page, 'PUT', path);
  await page.getByRole('button', { name: 'Enregistrer' }).click();
  assert.equal((await (await edit).json()).firstName, 'Edited');
  const deactivate = response(page, 'DELETE', path);
  await page.getByRole('button', { name: 'Désactiver', exact: true }).click();
  assert.equal((await deactivate).status(), 204);
  await page.locator('#user-filter').selectOption('inactive');
  await page.getByRole('button', { name: 'Détails de ' + name, exact: true }).click();
  await page.getByRole('checkbox', { name: 'Profil actif' }).check();
  const activate = response(page, 'PUT', path);
  await page.getByRole('button', { name: 'Enregistrer' }).click();
  assert.equal((await (await activate).json()).active, true);
  const cleanup = response(page, 'DELETE', path);
  await page.getByRole('button', { name: 'Désactiver', exact: true }).click();
  assert.equal((await cleanup).status(), 204);
}

(async () => {
  const browser = await chromium.launch({ executablePath: process.env.SKYTRACK_CHROME });
  try {
    await checkPersonal(await browser.newPage());
    await checkManagement(await browser.newPage());
    console.log('Live Chrome passed PKCE, regular profile, admin guard, 9/9 dashboard, directory search and profile lifecycle.');
  } finally {
    await browser.close();
  }
})().catch(error => {
  console.error('Browser check failed at ' + stage + ' (' + error.name + ').');
  process.exitCode = 1;
});
