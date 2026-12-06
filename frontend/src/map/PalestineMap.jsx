import { useEffect, useRef, useState } from 'react'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import 'leaflet.markercluster'
import 'leaflet.markercluster/dist/MarkerCluster.css'
import boundary from './palestine-boundary.json'
import { extent, positionOf } from './mapData'
import { villageMarker } from './VillageMarker'

const moving = () => !window.matchMedia('(prefers-reduced-motion: reduce)').matches
const fitOptions = { padding: [12, 20], animate: false }

export default function PalestineMap({ villages, selected, onSelect, onReset }) {
  const container = useRef(null)
  const mapRef = useRef(null)
  const [tilesFailed, setTilesFailed] = useState(false)

  useEffect(() => {
    const map = L.map(container.current, {
      scrollWheelZoom: false, zoomControl: false, maxZoom: 19, minZoom: 3, zoomSnap: 0.25,
      zoomAnimation: moving(), fadeAnimation: moving(), markerZoomAnimation: moving(),
      keyboard: true, tap: true, dragging: true, doubleClickZoom: true,
    }).fitBounds(extent, fitOptions)
    mapRef.current = map
    const tiles = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19, attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    })
    tiles.on('tileerror', () => setTilesFailed(true))
    tiles.on('tileload', () => setTilesFailed(false))
    tiles.addTo(map)
    L.geoJSON(boundary, { interactive: false, style: {
      color: '#54723e', weight: 1.6, fillColor: '#a3b982', fillOpacity: 0.16,
    }, attribution: '<a href="https://www.geoboundaries.org/api/current/gbOpen/PSE/ADM0/">geoBoundaries</a> · <a href="https://creativecommons.org/licenses/by/4.0/">CC BY 4.0</a>' }).addTo(map)
    L.control.zoom({ position: 'topleft', zoomInTitle: 'تكبير الخريطة', zoomOutTitle: 'تصغير الخريطة' }).addTo(map)
    L.control.scale({ imperial: false, position: 'bottomleft' }).addTo(map)
    const observer = typeof ResizeObserver === 'undefined'
      ? null
      : new ResizeObserver(() => map.invalidateSize({ animate: false, pan: false }))
    if (observer) observer.observe(container.current)
    return () => {
      if (observer) observer.disconnect()
      tiles.off()
      map.off()
      map.remove()
      mapRef.current = null
    }
  }, [])

  const layers = useRef(null)
  useEffect(() => {
    const map = mapRef.current
    const group = L.markerClusterGroup({
      maxClusterRadius: 40, showCoverageOnHover: false, animate: moving(),
      iconCreateFunction: cluster => L.divIcon({
        className: 'village-cluster', iconSize: [40, 40],
        html: `<span aria-label="مجموعة من ${cluster.getChildCount()} قرى">${cluster.getChildCount().toLocaleString('ar-PS')}</span>`,
      }),
    }).addTo(map)
    const markers = new Map()
    for (const village of villages) {
      const point = positionOf(village)
      if (point) markers.set(village.id, villageMarker(village, point, onSelect))
    }
    group.addLayers([...markers.values()])
    layers.current = { group, markers }
    return () => {
      group.clearLayers()
      map.removeLayer(group)
      layers.current = null
    }
  }, [villages, onSelect])

  useEffect(() => {
    const map = mapRef.current
    if (!map) return undefined
    const point = selected && positionOf(selected)
    map.stop()
    if (!point) { map.fitBounds(extent, fitOptions); return undefined }
    if (!layers.current) return undefined
    const { group, markers } = layers.current
    const original = markers.get(selected.id)
    if (original) group.removeLayer(original)
    const active = villageMarker(selected, point, onSelect, true).addTo(map)
    if (moving()) map.flyTo(point, 15, { duration: 0.75 })
    else map.setView(point, 15, { animate: false })
    return () => { active.remove(); if (original) group.addLayer(original) }
  }, [selected, villages, onSelect])

  return <div className="atlas-map-frame">
    <div className="atlas-map" ref={container} dir="ltr" role="region" aria-label="خريطة فلسطين التفاعلية" />
    <button type="button" className="atlas-reset" onClick={() => {
      if (!mapRef.current) return
      mapRef.current.stop()
      mapRef.current.fitBounds(extent, fitOptions)
      onReset()
    }}><span aria-hidden="true">⛶</span> عرض فلسطين</button>
    {tilesFailed && <small className="tile-status" role="status">تعذّر تحميل بعض تفاصيل خريطة الأساس.</small>}
  </div>
}
