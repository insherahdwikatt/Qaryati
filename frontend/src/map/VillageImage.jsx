import { useState } from 'react'
import photos from './photographs.json'
import { findPhotograph } from './mapData'
import './VillageImage.css'

export default function VillageImage({ name, governorate, caption }) {
  const photo = findPhotograph(photos, name, governorate)
  const [failedFile, setFailedFile] = useState(null)
  if (!photo || photo.file === failedFile) return (
    <div className="village-photo photo-fallback" role="img"
      aria-label={`لا تتوفر صورة موثّقة لقرية ${name || 'غير معروفة'}`}>
      <span aria-hidden="true">❧</span><small>لم تتوفر صورة موثّقة للقرية</small>
    </div>
  )
  return (
    <figure className="village-photo">
      <img loading="lazy" decoding="async" src={`${import.meta.env.BASE_URL}villages/${photo.file}`}
        alt={photo.alt} onError={() => setFailedFile(photo.file)} />
      <figcaption>{caption && <strong>{caption}</strong>}
        <span><a href={photo.source} target="_blank" rel="noreferrer" dir="auto">{photo.author}</a>
          {' · '}<a href={photo.licenseUrl} target="_blank" rel="noreferrer" dir="ltr">{photo.license}</a></span>
      </figcaption>
    </figure>
  )
}
