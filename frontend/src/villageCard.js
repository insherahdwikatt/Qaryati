const present = value => value != null && String(value).trim() !== ''

export function cardFilename(village) {
  const name = (village.nameEn || village.nameAr || String(village.id))
    .normalize('NFKC').split('').filter(char => char.charCodeAt(0) > 31).join('')
    .replace(/[<>:"/\\|?*]/g, '')
    .trim().replace(/\s+/g, '_').slice(0, 100)
  return `Qaryati_${name || village.id}.pdf`
}

export function buildVillageCard(village, governorates, collections, issuedAt = new Date()) {
  village = { ...village }
  for (const field of ['nameEn', 'locationDescription', 'nameOrigin']) {
    village[field] = present(village[field]) ? village[field].trim() : null
  }
  const approved = module => (collections[module] || []).filter(row =>
    (module === 'population-records' ? row.status : row.verificationStatus) === 'APPROVED'
    && row.workflowManaged !== false)
  const latestPopulation = latestApprovedPopulation(collections['population-records'] || [])
  const sections = [
    ['heritage-items', 'المعالم والتراث'],
    ['economic-activities', 'الزراعة والاقتصاد المحلي'],
    ['facilities', 'المرافق'],
  ].map(([module, title]) => ({
    module, title,
    records: approved(module).filter(row => present(row.name) || present(row.description)).slice(0, 3)
      .map(row => {
        let description = row.description?.trim()
        if (description?.length > 600) {
          description = description.slice(0, 600)
          const boundary = description.lastIndexOf(' ')
          description = description.slice(0, boundary > 0 ? boundary : 600) + '…'
        }
        return { ...row, name: row.name?.trim(), description }
      }),
  })).filter(section => section.records.length)
  const sources = new Map()
  for (const row of [...latestPopulation, ...sections.flatMap(section => section.records)]) {
    if (present(row.source?.title)) {
      const key = row.source.id ?? row.source.title
      if (!sources.has(key)) sources.set(key, { ...row.source, number: sources.size + 1 })
    }
  }
  const latitude = village.latitude
  const longitude = village.longitude
  const hasCoordinates = present(latitude) && present(longitude)
    && Number.isFinite(Number(latitude)) && Number.isFinite(Number(longitude))
    && Math.abs(Number(latitude)) <= 90 && Math.abs(Number(longitude)) <= 180
  return {
    village, sections, latestPopulation, sources: [...sources.values()],
    governorate: governorates.find(row => row.id === village.governorateId)?.nameAr,
    issuedAt: issuedAt.toLocaleDateString('ar-PS', { year: 'numeric', month: 'long', day: 'numeric' }),
    filename: cardFilename(village),
    mapUrl: hasCoordinates ? `https://www.openstreetmap.org/?mlat=${latitude}&mlon=${longitude}#map=14/${latitude}/${longitude}` : null,
  }
}

export function latestApprovedPopulation(records) {
  const population = records.filter(row => row.status === 'APPROVED' && row.workflowManaged !== false)
  const superseded = new Set(population.map(row => row.supersedesId).filter(present))
  const candidates = population.filter(row => !superseded.has(row.id)
    && Number.isInteger(row.referenceYear) && Number.isFinite(row.populationValue)
    && Number(row.populationValue) > 0)
  const year = candidates.reduce((latest, row) => Math.max(latest, row.referenceYear), -Infinity)
  return candidates.filter(row => row.referenceYear === year)
}

export async function loadPages(request, path, filters = {}, options) {
  const rows = []
  let page = 0
  let totalPages
  do {
    const query = new URLSearchParams({ page: String(page), size: '100', sort: 'id', direction: 'asc', ...filters })
    const data = await request(`${path}?${query}`, options)
    rows.push(...data.content)
    totalPages = data.totalPages
    page += 1
  } while (page < totalPages)
  return rows
}

export async function loadVillageCard(request, villageId, governorates) {
  async function collection(module) {
    const field = module === 'population-records' ? 'status' : 'verificationStatus'
    const rows = await loadPages(request, `/villages/${villageId}/${module}`, { [field]: 'APPROVED' })
    return [module, rows]
  }
  const [village, ...entries] = await Promise.all([
    request(`/villages/${villageId}`),
    ...['population-records', 'heritage-items', 'economic-activities', 'facilities'].map(collection),
  ])
  return buildVillageCard(village, governorates, Object.fromEntries(entries))
}
