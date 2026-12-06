import { latestApprovedPopulation, loadPages } from '../villageCard.js'

// Same regional extent used by Qaryati's geocoding provider.
export const extent = [[29.4, 34.2], [33.4, 35.95]]

export function positionOf({ latitude, longitude }) {
  const validNumber = n => typeof n === 'number' || (typeof n === 'string' && n.trim() !== '')
  if (!validNumber(latitude) || !validNumber(longitude)) return null
  const lat = Number(latitude)
  const lng = Number(longitude)
  if (!(lat >= extent[0][0] && lat <= extent[1][0] && lng >= extent[0][1] && lng <= extent[1][1])) return null
  return [lat, lng]
}

export function coordinateStatusOf({ latitude, longitude }) {
  if (latitude == null || longitude == null
    || (typeof latitude === 'string' && latitude.trim() === '')
    || (typeof longitude === 'string' && longitude.trim() === '')) return 'missing'
  return positionOf({ latitude, longitude }) ? 'located' : 'invalid'
}

export async function loadMapVillages(request, signal) {
  const rows = await loadPages(request, '/villages', {}, { credentials: 'omit', signal })
  return [...new Map(rows.map(row => [row.id, row])).values()]
    .sort((a, b) => a.nameAr.localeCompare(b.nameAr, 'ar'))
}

export async function loadPreviewPopulation(request, id, signal) {
  const rows = await loadPages(request, `/villages/${id}/population-records`, { status: 'APPROVED' }, { credentials: 'omit', signal })
  return latestApprovedPopulation(rows)
}

export function findPhotograph(photos, locality, governorate) {
  const normalize = text => text?.trim().normalize('NFC')
  return photos.find(photo => photo.locality === normalize(locality) && photo.governorate === normalize(governorate))
}
