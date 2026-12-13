import { test } from 'node:test'
import assert from 'node:assert/strict'
import { salonDateTime, formatTime } from './time.js'
import { tokenFromLink, withQuery } from './api.js'

test('absence timestamps use the salon offset in winter and summer', () => {
  assert.equal(salonDateTime('2026-12-01T09:00'), '2026-12-01T09:00:00+01:00')
  assert.equal(salonDateTime('2026-07-01T09:00'), '2026-07-01T09:00:00+02:00')
  assert.equal(formatTime('2026-07-01T07:00:00Z'), '09:00')
})

test('local time input rejects missing and ambiguous times at daylight-saving boundaries', () => {
  assert.throws(() => salonDateTime('2026-03-29T02:15'), { message: 'time.invalid_local_time' })
  assert.throws(() => salonDateTime('2026-10-25T02:15'), { message: 'time.ambiguous_local_time' })
})

test('management extracts a correctly shaped fragment and ignores query-string tokens', () => {
  const token = 'a'.repeat(43)
  assert.equal(tokenFromLink('https://example.test/upravljanje#token=' + token), token)
  assert.equal(tokenFromLink('https://example.test/upravljanje?token=' + token), '')
  assert.equal(tokenFromLink('https://example.test/upravljanje#token=invalid'), '')
})

test('CMS query encodes input and keeps zero-based page numbers', () => {
  assert.equal(withQuery('/news', { q: 'a&b', page: 0, categoryId: '' }), '/news?q=a%26b&page=0')
})
