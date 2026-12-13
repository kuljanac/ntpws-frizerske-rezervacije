// Snima ključne zaslone u docs/screenshots. Pokreće se dok aplikacija radi:
// pwsh scripts/Capture-Screenshots.ps1 (postavlja SALON_* varijable iz lokalnih postavki).
import { mkdir } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import { chromium } from '@playwright/test'

const base = process.env.SALON_URL || 'http://localhost:5173'
const output = fileURLToPath(new URL('../../docs/screenshots/', import.meta.url))
const accounts = {
  admin: [process.env.SALON_ADMIN_EMAIL, process.env.SALON_ADMIN_PASSWORD],
  editor: [process.env.SALON_EDITOR_EMAIL, process.env.SALON_EDITOR_PASSWORD],
}
if (Object.values(accounts).flat().some((value) => !value)) throw new Error('Nedostaju SALON_* varijable za prijavu.')

await mkdir(output, { recursive: true })
const browser = await chromium.launch({ channel: process.env.SALON_BROWSER_CHANNEL || 'msedge' })

async function page(viewport = { width: 1280, height: 860 }) {
  const context = await browser.newContext({ viewport, locale: 'hr-HR', timezoneId: 'Europe/Zagreb' })
  return context.newPage()
}

async function shot(target, name, options = {}) {
  await target.waitForLoadState('networkidle')
  await target.screenshot({ path: output + name + '.png', ...options })
  console.log('docs/screenshots/' + name + '.png')
}

async function login(target, [email, password]) {
  await target.goto(base + '/prijava')
  await target.getByLabel('E-mail').fill(email)
  await target.getByLabel('Lozinka').fill(password)
  await target.getByRole('button', { name: 'Prijavi se' }).click()
  await target.waitForURL((url) => !url.pathname.startsWith('/prijava'))
}

const visitor = await page()
await visitor.goto(base + '/')
await shot(visitor, '01-pocetna', { fullPage: true })
await visitor.goto(base + '/novosti')
await shot(visitor, '02-novosti')
await visitor.getByRole('link', { name: 'Kako odabrati pravi šampon' }).click()
await shot(visitor, '03-detalj-vijesti')
await visitor.goto(base + '/novosti')
await visitor.getByLabel('Pretraži vijesti').fill('nepostojeći pojam')
await visitor.getByRole('button', { name: 'Primijeni filtre' }).click()
await shot(visitor, '04-pretraga-bez-rezultata')
await visitor.goto(base + '/')
const workday = new Date()
do workday.setDate(workday.getDate() + 1); while ([0, 6].includes(workday.getDay()))
await visitor.getByLabel('Usluga').selectOption('1001')
await visitor.getByLabel('Frizer').selectOption('1001')
await visitor.getByLabel('Datum').fill(workday.toLocaleDateString('sv-SE'))
await visitor.locator('.slot').first().click()
await visitor.locator('#rezervacija').scrollIntoViewIfNeeded()
await shot(visitor, '05-rezervacija-termina')
await visitor.goto(base + '/prijava')
await visitor.getByLabel('E-mail').fill('nije-email')
await visitor.getByRole('button', { name: 'Prijavi se' }).click()
await shot(visitor, '06-prijava-pogreske-uz-polja')
await visitor.goto(base + '/admin')
await shot(visitor, '07-admin-bez-prijave-preusmjerava')

const admin = await page()
await login(admin, accounts.admin)
for (const [tab, name] of [['Korisnici', '08-admin-korisnici'], ['Rezervacije', '09-admin-rezervacije'],
  ['Google Calendar', '10-admin-google-calendar'], ['Raspored i dodjele', '11-admin-raspored']]) {
  await admin.getByRole('button', { name: tab, exact: true }).click()
  await shot(admin, name)
}
await admin.goto(base + '/cms')
await shot(admin, '12-cms-administrator')
await admin.getByRole('button', { name: 'Kategorije' }).click()
await shot(admin, '13-cms-kategorije')

const editor = await page()
await login(editor, accounts.editor)
await editor.getByRole('button', { name: 'Nova vijest' }).click()
await editor.getByLabel('Naslov').fill('Primjer nove vijesti')
await shot(editor, '14-cms-urednik-nova-vijest', { fullPage: true })
await editor.goto(base + '/profil')
await shot(editor, '15-profil-i-promjena-lozinke', { fullPage: true })

const mobile = await page({ width: 390, height: 844 })
await mobile.goto(base + '/')
await shot(mobile, '16-mobilni-pocetna', { fullPage: true })
await mobile.goto(base + '/novosti')
await shot(mobile, '17-mobilni-novosti')

await browser.close()
