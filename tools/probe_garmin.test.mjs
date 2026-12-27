import assert from 'node:assert/strict'
import { test } from 'node:test'
import { shape } from './probe_garmin.mjs'

test('reports names and types, never values', () => {
  const secret = { calendarDate: '2026-01-02', nested: [{ heart: 61 }, { heart: null }], map: { '2026-01-02': 'private-value' } }
  const text = [...shape(secret)].map(([k, v]) => `${k}:${[...v]}`).join('\n')
  assert.match(text, /\$\.nested\[\]\.heart:number,null/)
  for (const leaked of ['2026-01-02', '61', 'private-value']) assert.ok(!text.includes(leaked), leaked)
})
