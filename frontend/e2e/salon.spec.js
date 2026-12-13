import { randomUUID } from 'node:crypto'
import { expect, test } from '@playwright/test'
import { DateTime } from 'luxon'

const day = () => DateTime.now().setZone('Europe/Zagreb').plus({ days: 3 }).startOf('day')
const stamp = () => randomUUID().slice(0, 8)
const adminEmail = process.env.SALON_ADMIN_EMAIL
const adminPassword = process.env.SALON_ADMIN_PASSWORD

test.beforeAll(() => {
  if (!adminEmail || !adminPassword) {
    throw new Error('Postavi SALON_ADMIN_EMAIL i SALON_ADMIN_PASSWORD za zasebnu E2E bazu.')
  }
})

async function admin(request, method, route, data) {
  const response = await request.fetch('/api/admin' + route, {
    method, data, headers: { Authorization: 'Basic ' + Buffer.from(adminEmail + ':' + adminPassword).toString('base64') },
  })
  expect(response.ok(), method + ' ' + route).toBeTruthy()
  return response.headers()['content-type']?.includes('application/json') ? response.json() : null
}

async function fixture(request, date) {
  const label = stamp()
  const name = 'Usluga ' + label
  const displayName = 'Frizer ' + label
  const service = await admin(request, 'POST', '/services', { name, durationMinutes: 30, priceEur: 22 })
  const employee = await admin(request, 'POST', '/employees', { displayName })
  const path = '/employees/' + employee.id
  await admin(request, 'POST', path + '/services/' + service.id)
  await admin(request, 'PUT', path + '/hours/' + date.weekday, { startTime: '09:00', endTime: '17:00' })
  return { serviceId: service.id, employeeId: employee.id, name, displayName }
}

async function confirmAction(page, trigger, label) {
  await trigger.click()
  await page.getByRole('dialog').getByRole('button', { name: label, exact: true }).click()
  await expect(page.getByRole('dialog')).toHaveCount(0)
}

async function login(page, email, password) {
  await page.getByLabel('E-mail', { exact: true }).fill(email)
  await page.getByLabel('Lozinka', { exact: true }).fill(password)
  await page.getByRole('button', { name: 'Prijavi se' }).click()
}

test('guest books, reopens a private link, changes the time, and cancels on mobile', async ({ page, request }) => {
  const date = day()
  const item = await fixture(request, date)
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Rezervirajte termin' })).toBeVisible()
  await expect(page.getByRole('heading', { name: item.name, exact: true })).toBeVisible()
  await expect(page.getByText(item.displayName, { exact: true })).toBeVisible()
  expect(await page.locator('body').evaluate((body) => body.scrollWidth)).toBeLessThanOrEqual(390)
  await page.getByLabel('Usluga', { exact: true }).selectOption(String(item.serviceId))
  await page.getByLabel('Frizer', { exact: true }).selectOption(String(item.employeeId))
  await page.getByLabel('Datum', { exact: true }).fill(date.toISODate())
  await page.getByRole('button', { name: '09:00', exact: true }).click()
  await page.getByRole('button', { name: 'Potvrdi rezervaciju' }).click()
  await expect(page.getByText('Ispunite ovo polje.').first()).toBeVisible()
  await expect(page.getByLabel('Ime i prezime')).toBeFocused()
  await page.getByLabel('Ime i prezime').fill('Gost Demo')
  await page.getByLabel('E-mail', { exact: true }).fill('gost@example.test')
  const concurrent = await request.post('/api/bookings', { data: {
    employeeId: item.employeeId, serviceId: item.serviceId, startsAt: date.set({ hour: 9 }).toISO(),
    customerName: 'Drugi gost', customerEmail: 'drugi@example.test',
  } })
  expect(concurrent.status()).toBe(201)
  await page.getByRole('button', { name: 'Potvrdi rezervaciju' }).click()
  await expect(page.getByRole('alert')).toContainText('Odabrani termin je zauzet')
  await expect(page.getByRole('button', { name: '09:00', exact: true })).toHaveCount(0)
  await page.getByRole('button', { name: '10:00', exact: true }).click()
  await expect(page.getByLabel('Ime i prezime')).toHaveValue('Gost Demo')
  await page.getByRole('button', { name: 'Potvrdi rezervaciju' }).click()
  await expect(page.getByRole('heading', { name: 'Rezervacija je potvrđena' })).toBeVisible()
  const privateLink = await page.getByRole('textbox', { name: 'Privatna poveznica' }).inputValue()
  expect(new URL(privateLink).search).toBe('')
  expect(new URL(privateLink).hash).toMatch(/^#token=[A-Za-z0-9_-]{43}$/)
  await page.getByRole('link', { name: 'Upravljaj rezervacijom' }).click()
  await expect(page).toHaveURL('/upravljanje')
  await expect(page.getByRole('heading', { name: item.name })).toBeVisible()
  await page.getByLabel('Novi datum').fill(date.toISODate())
  await page.getByRole('button', { name: '10:15', exact: true }).click()
  await page.getByRole('button', { name: 'Promijeni termin' }).click()
  await expect(page.getByRole('status').filter({ hasText: 'Termin je promijenjen.' })).toBeVisible()
  await page.goto(privateLink)
  await expect(page.getByText(new RegExp('^' + item.displayName + '.*10:15.*10:45$'))).toBeVisible()
  await page.getByRole('button', { name: 'Otkaži rezervaciju' }).click()
  const question = page.getByRole('dialog', { name: 'Želite li otkazati rezervaciju?' })
  await expect(question).toContainText(item.name)
  await question.getByRole('button', { name: 'Odustani' }).click()
  await expect(question).toBeHidden()
  await expect(page.getByRole('heading', { name: item.name })).toBeVisible()
  await confirmAction(page, page.getByRole('button', { name: 'Otkaži rezervaciju' }), 'Otkaži rezervaciju')
  await expect(page.getByText('Rezervacija je otkazana.')).toBeVisible()
  await page.goto(privateLink)
  await expect(page.getByRole('alert')).toContainText('rezervacija više nije aktivna')
})

test('administrator edits the catalog and schedule, manages absences, and cancels a reservation', async ({ page, request }) => {
  const date = day()
  const key = stamp()
  const service = 'Šišanje ' + key
  const employee = 'Ana ' + key
  await page.goto('/prijava')
  await login(page, adminEmail, randomUUID())
  await expect(page.getByRole('alert')).toContainText('Pogrešan e-mail ili lozinka')
  await login(page, adminEmail, adminPassword)
  await expect(page.getByRole('heading', { name: 'Administracija' })).toBeVisible()
  await page.getByLabel('Naziv usluge').fill(service)
  await page.getByLabel('Cijena (€)').fill('24.50')
  await page.getByRole('button', { name: 'Dodaj', exact: true }).click()
  const serviceRecord = page.locator('.record').filter({ hasText: service })
  await serviceRecord.getByRole('button', { name: 'Uredi' }).click()
  await page.getByLabel('Cijena (€)').fill('28.00')
  await page.getByRole('button', { name: 'Spremi promjene' }).click()
  await expect(serviceRecord).toContainText(/28,00/)

  await page.getByRole('button', { name: 'Frizeri', exact: true }).click()
  await page.getByLabel('Ime frizera').fill(employee)
  await page.getByRole('button', { name: 'Dodaj', exact: true }).click()
  await expect(page.locator('.record').filter({ hasText: employee })).toBeVisible()

  await page.getByRole('button', { name: 'Raspored i dodjele' }).click()
  await page.getByLabel('Frizer', { exact: true }).selectOption({ label: employee })
  await page.getByLabel('Usluga', { exact: true }).selectOption({ label: service })
  await page.getByRole('button', { name: 'Dodijeli', exact: true }).click()
  await expect(page.getByText('Usluga je dodijeljena.')).toBeVisible()
  await page.getByLabel('Dan', { exact: true }).selectOption(String(date.weekday))
  await page.getByLabel('Početak rada').fill('09:00')
  await page.getByLabel('Kraj rada').fill('17:00')
  await page.getByRole('button', { name: 'Spremi raspored' }).click()
  await expect(page.getByText('Radno vrijeme je spremljeno.')).toBeVisible()

  await page.getByRole('button', { name: 'Odsutnosti', exact: true }).click()
  await page.getByLabel('Frizer', { exact: true }).selectOption({ label: employee })
  await page.getByLabel('Početak odsutnosti').fill(date.set({ hour: 10 }).toFormat("yyyy-MM-dd'T'HH:mm"))
  await page.getByLabel('Kraj odsutnosti').fill(date.set({ hour: 11 }).toFormat("yyyy-MM-dd'T'HH:mm"))
  await page.getByLabel('Razlog (opcionalno)').fill('Odsutnost ' + key)
  await page.getByRole('button', { name: 'Dodaj odsutnost' }).click()
  const absence = page.locator('.record').filter({ hasText: 'Odsutnost ' + key })
  await expect(absence).toBeVisible()
  await confirmAction(page, absence.getByRole('button', { name: 'Ukloni' }), 'Ukloni')
  await expect(page.getByText('Odsutnost je uklonjena.')).toBeVisible()

  const employees = await admin(request, 'GET', '/employees')
  const services = await admin(request, 'GET', '/services')
  const result = await request.post('/api/bookings', { data: {
    employeeId: employees.find((item) => item.displayName === employee).id,
    serviceId: services.find((item) => item.name === service).id,
    customerName: 'Klijent ' + key, customerEmail: 'demo@example.test',
    startsAt: date.set({ hour: 10 }).toISO(),
  } })
  expect(result.status()).toBe(201)
  await page.getByRole('button', { name: 'Rezervacije', exact: true }).click()
  const booking = page.locator('.record').filter({ hasText: 'Klijent ' + key })
  await expect(booking).toContainText('Potvrđena')
  await confirmAction(page, booking.getByRole('button', { name: 'Otkaži', exact: true }), 'Otkaži')
  await expect(booking).toContainText('Otkazana')
  await page.getByRole('button', { name: 'Google Calendar' }).click()
  await expect(page.getByText('Na čekanju', { exact: true })).toBeVisible()

  await page.getByRole('button', { name: 'Usluge', exact: true }).click()
  await confirmAction(page, serviceRecord.getByRole('button', { name: 'Deaktiviraj' }), 'Deaktiviraj')
  await expect(serviceRecord).toContainText('Deaktivirano')
})

test('registration signs in a customer and CMS publishes only after an explicit action', async ({ page, context }) => {
  const key = stamp()
  const category = 'Novosti ' + key
  const title = 'Nova kolekcija ' + key
  await page.goto('/o-projektu')
  await expect(page.getByRole('heading', { name: 'O projektu' })).toBeVisible()
  await page.goto('/registracija')
  await page.getByLabel('E-mail', { exact: true }).fill(key + '@example.test')
  await page.getByLabel('Lozinka', { exact: true }).fill(randomUUID())
  await page.getByRole('button', { name: 'Izradi račun' }).click()
  await expect(page.getByRole('button', { name: 'Odjava' })).toBeVisible()
  await expect(page.getByRole('link', { name: 'CMS', exact: true })).toHaveCount(0)
  await page.getByRole('link', { name: 'Moj profil' }).click()
  await expect(page.getByRole('heading', { name: 'Moj profil' })).toBeVisible()
  await page.getByLabel('Prikazno ime').fill('Kupac ' + key)
  await page.getByRole('button', { name: 'Spremi profil' }).click()
  await expect(page.getByText('Profil je spremljen.')).toBeVisible()
  await page.getByRole('button', { name: 'Odjava' }).click()
  await page.getByRole('link', { name: 'Prijava', exact: true }).click()
  await login(page, adminEmail, adminPassword)
  await page.getByRole('link', { name: 'Moj profil' }).click()
  await expect(page.getByRole('heading', { name: 'Moj profil' })).toBeVisible()
  await page.getByLabel('Prikazno ime').fill('Autor ' + key)
  await page.getByRole('button', { name: 'Spremi profil' }).click()
  await expect(page.getByText('Profil je spremljen.')).toBeVisible()
  await page.getByRole('link', { name: 'CMS', exact: true }).click()
  await page.getByRole('button', { name: 'Kategorije' }).click()
  await page.getByLabel('Naziv kategorije').fill(category)
  await page.getByRole('button', { name: 'Dodaj kategoriju' }).click()
  await expect(page.getByText('Kategorija je spremljena.')).toBeVisible()
  await page.getByRole('button', { name: 'Vijesti', exact: true }).click()
  await page.getByRole('button', { name: 'Nova vijest' }).click()
  await page.getByLabel('Naslov').fill(title)
  await page.getByLabel('Kategorija', { exact: true }).first().selectOption({ label: category })
  await page.getByLabel('Sažetak').fill('Opis nove kolekcije')
  const editor = page.getByRole('textbox', { name: 'Tekst vijesti' })
  await editor.fill('Ovo je tekst vijesti')
  await editor.press('ControlOrMeta+a')
  await page.getByRole('button', { name: 'Podebljano' }).click()
  await page.getByRole('button', { name: 'Spremi nacrt' }).click()
  await expect(page.getByText('Nacrt je spremljen.')).toBeVisible()

  const guest = await context.newPage()
  await guest.goto('/novosti')
  await guest.getByLabel('Pretraži vijesti').fill(key)
  await guest.getByRole('button', { name: 'Primijeni filtre' }).click()
  await expect(guest.getByText('Nema vijesti za odabrane filtre.')).toBeVisible()

  const row = page.locator('.record').filter({ hasText: title })
  await row.getByRole('button', { name: 'Slika', exact: true }).click()
  const png = await page.evaluate(() => {
    const canvas = document.createElement('canvas')
    canvas.width = canvas.height = 4
    return canvas.toDataURL('image/png').split(',')[1]
  })
  const upload = { name: 'salon.png', mimeType: 'image/png', buffer: Buffer.from(png, 'base64') }
  await page.getByLabel('JPEG ili PNG slika').setInputFiles(upload)
  await page.getByLabel('Opis slike').fill('Prva slika')
  await page.getByRole('button', { name: 'Prenesi sliku' }).click()
  await expect(page.getByRole('img', { name: 'Prva slika' })).toBeVisible()
  await page.getByLabel('JPEG ili PNG slika').setInputFiles(upload)
  await page.getByLabel('Opis slike').fill('Zamjenska slika')
  await page.getByRole('button', { name: 'Zamijeni sliku' }).click()
  await expect(page.getByRole('img', { name: 'Zamjenska slika' })).toBeVisible()
  await row.getByRole('button', { name: 'Objavi', exact: true }).click()
  await expect(row).toContainText('Objavljeno')
  await guest.reload()
  await guest.getByLabel('Kategorija', { exact: true }).selectOption({ label: category })
  await guest.getByRole('button', { name: 'Primijeni filtre' }).click()
  await guest.getByRole('link', { name: title }).click()
  await expect(guest.getByRole('heading', { name: title })).toBeVisible()
  await expect(guest.locator('.article-body :is(b, strong)')).toHaveText('Ovo je tekst vijesti')
  await expect(guest.getByText('Autor ' + key, { exact: false })).toBeVisible()
  await expect(guest.getByRole('img', { name: 'Zamjenska slika' })).toBeVisible()
  await expect.poll(() => guest.getByRole('img', { name: 'Zamjenska slika' })
    .evaluate((img) => img.naturalWidth)).toBe(4)

  await confirmAction(page, page.getByRole('button', { name: 'Ukloni sliku' }), 'Ukloni sliku')
  await expect(page.getByText('Slika je uklonjena.')).toBeVisible()
  await guest.reload()
  await expect(guest.getByRole('heading', { name: title })).toBeVisible()
  await expect(guest.getByRole('img', { name: 'Zamjenska slika' })).toHaveCount(0)

  await row.getByRole('button', { name: 'Vrati u nacrt' }).click()
  await expect(row).toContainText('Nacrt')
  await guest.reload()
  await expect(guest.getByRole('alert')).toContainText('Vijest nije pronađena')
})
