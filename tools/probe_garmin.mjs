#!/usr/bin/env node
// Checks which readings your Garmin account really returns, without revealing any of them.
//
//   node tools/probe_garmin.mjs path/to/key.txt
//
// The key is read from a file outside Git. It is never printed, stored or sent anywhere but Garmin.
// Output holds field names and types only: no values, dates, identifiers or headers.
import { readFileSync } from 'node:fs'
import { pathToFileURL } from 'node:url'

const BASE = 'https://personal.connectapi.garmin.com'
const day = (back = 0) => new Date(Date.now() - back * 86_400_000).toLocaleDateString('sv')

export const endpoints = {
  summary: () => `/usersummary-service/usersummary/daily?calendarDate=${day()}`,
  sleep: () => `/sleep-service/sleep/dailySleep?date=${day()}`,
  hrv: () => `/hrv-service/hrv/${day()}`,
  activities: () => '/activitylist-service/activities/search/activities?start=0&limit=3',
  bodyBatteryDay: () => `/wellness-service/wellness/bodyBattery/reports/daily?startDate=${day()}&endDate=${day()}`,
  heartDay: () => `/wellness-service/wellness/dailyHeartRate?date=${day()}`,
  daysHistory: () => `/usersummary-service/v2/dailysummaries?startDate=${day(27)}&endDate=${day()}`,
  sleepHistory: () => `/sleep-service/sleep/dailySleepSummariesByDate?startDate=${day(27)}&endDate=${day()}`,
  hrvHistory: () => `/hrv-service/hrv/daily/${day(27)}/${day()}`,
  vo2max: () => `/metrics-service/metrics/maxmet/daily/${day(89)}/${day()}`,
  fitnessAge: () => `/fitnessage-service/fitnessage/v2/${day()}`,
  weight: () => `/weight-service/weight/range/${day(89)}/${day()}`,
  hydrationHistory: () => `/usersummary-service/stats/hydration/daily/${day(27)}/${day()}`,
  nutrition: () => `/nutrition-service/food/logs/${day()}?includeMedia=false`,
  weightGoal: () => `/goal-service/goal/user/effective/weightgoal/${day()}/${day()}`,
  acclimation: () => `/wellness-service/wellness/daily/spo2acclimation/${day()}`,
  snapshot: () => `/wellnessactivity-service/activity/summary/range/${day(27)}/${day()}`,
  heartZones: () => '/biometric-service/heartRateZones/v2',
  profile: () => '/userprofile-service/userprofile/settings',
}

/** Lists every field path with its type. Keys that look like data (dates, ids) are masked. */
export function shape(value, path = '$', found = new Map()) {
  const note = type => found.set(path, new Set([...(found.get(path) ?? []), type]))
  if (value === null) note('null')
  else if (Array.isArray(value)) {
    note('array')
    for (const item of value) shape(item, `${path}[]`, found)
  } else if (typeof value === 'object') {
    note('object')
    for (const [key, item] of Object.entries(value)) shape(item, `${path}.${/^[A-Za-z][A-Za-z0-9_]*$/.test(key) ? key : '<key>'}`, found)
  } else note(typeof value)
  return found
}

async function main(file) {
  if (!file) throw new Error('Usage: node tools/probe_garmin.mjs path/to/key.txt')
  const key = readFileSync(file, 'utf8').trim()
  // Checked here because a header error from Node would quote the key.
  if (!/^[!-~]+$/.test(key)) throw new Error('The file must hold the key alone, on one line.')
  const exchange = await fetch(`${BASE}/personalapitoken-service/personal-api/personal-api-key/token`, { method: 'POST', headers: { Authorization: `ApiKey ${key}` } })
  console.log(`token: HTTP ${exchange.status}`)
  if (!exchange.ok) return
  const token = (await exchange.text()).trim().replace(/^"|"$/g, '')
  if (!/^[!-~]+$/.test(token)) throw new Error('Garmin returned an unexpected token reply.')
  for (const [name, path] of Object.entries(endpoints)) {
    const response = await fetch(BASE + path(), { headers: { Authorization: `Bearer ${token}`, Accept: 'application/json' } })
    console.log(`\n## ${name}: HTTP ${response.status}`)
    if (response.status === 429) return console.log('Garmin asked to slow down. Stop here and try again later.')
    if (response.ok && response.status !== 204) {
      try {
        for (const [field, types] of shape(await response.json())) console.log(`${field}: ${[...types].join(' | ')}`)
      } catch { console.log('(empty or not JSON)') }
    }
    await new Promise(resolve => setTimeout(resolve, 1000))
  }
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? '').href) {
  // Only the message: a stack trace could include request details.
  main(process.argv[2]).catch(error => { console.error(error.message); process.exitCode = 1 })
}
