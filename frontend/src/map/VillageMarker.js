import L from 'leaflet'

export function villageMarker(village, point, onSelect, selected = false) {
  const name = document.createElement('bdi')
  name.textContent = village.nameAr
  const marker = L.marker(point, {
    title: village.nameAr, alt: village.nameAr, keyboard: true,
    icon: L.divIcon({
      className: selected ? 'village-pin is-selected' : 'village-pin',
      html: '<span aria-hidden="true"></span>', iconSize: [38, 44], iconAnchor: [19, 40],
    }),
    zIndexOffset: selected ? 1000 : 0,
  })
  marker.on('add', () => marker.getElement().setAttribute('aria-label', village.nameAr))
  marker.bindTooltip(name, { permanent: selected, direction: 'top', offset: [0, -34], className: 'village-label' })
  marker.on('click', () => onSelect(village))
  return marker
}
