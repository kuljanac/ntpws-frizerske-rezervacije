import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import Ajv2020 from 'ajv/dist/2020.js'
import addFormats from 'ajv-formats'

const schema = JSON.parse(await readFile(new URL('../../docs/schemas/booking-request.schema.json', import.meta.url)))
const ajv = new Ajv2020({ allErrors: true })
addFormats(ajv)
const validate = ajv.compile(schema)

const valid = {
  employeeId: 1001,
  serviceId: 1001,
  customerName: 'Ana Test',
  customerEmail: 'ana@example.test',
  startsAt: '2026-12-03T10:00:00+01:00',
}
assert.equal(validate(valid), true, JSON.stringify(validate.errors))
console.log('Valjan primjer rezervacije prihvaćen.')

const invalid = { ...valid, employeeId: 0, customerEmail: 'neispravna-adresa', startsAt: 'sutra' }
assert.equal(validate(invalid), false)
assert.deepEqual(validate.errors.map((error) => error.instancePath).sort(),
  ['/customerEmail', '/employeeId', '/startsAt'])
console.log('Nevaljan primjer odbijen zbog identifikatora, e-maila i datuma.')
