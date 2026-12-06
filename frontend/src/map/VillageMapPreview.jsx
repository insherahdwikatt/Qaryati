import { useEffect, useState } from 'react'
import VillageImage from './VillageImage'
import { loadPreviewPopulation, positionOf } from './mapData'

export default function VillageMapPreview({ village, governorate, request, onClose, onOpen }) {
  const [records, setRecords] = useState(null)
  const [failed, setFailed] = useState(false)
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    const controller = new AbortController()
    loadPreviewPopulation(request, village.id, controller.signal)
      .then(rows => { if (!controller.signal.aborted) setRecords(rows) })
      .catch(() => { if (!controller.signal.aborted) setFailed(true) })
    return () => controller.abort()
  }, [village.id, request, attempt])
  return <>
    <VillageImage name={village.nameAr} governorate={governorate} />
    <button className="atlas-close" aria-label="إغلاق معاينة القرية" onClick={onClose}>×</button>
    <div className="atlas-copy">
      <span className="atlas-place">{governorate && `محافظة ${governorate}`}</span>
      <h3>{village.nameAr}</h3>
      {village.nameEn && <small lang="en" dir="ltr">{village.nameEn}</small>}
      <p dir="auto">{village.locationDescription || 'لم يُضف وصف لهذه القرية بعد.'}</p>
      {!positionOf(village) && <p className="atlas-note">لم يُوثّق موقع مركز القرية على الخريطة بعد.</p>}
      <dl className="atlas-facts">
        {village.elevationM != null && <div><dt>الارتفاع</dt><dd>{village.elevationM} م</dd></div>}
        {village.landAreaKm2 != null && <div><dt>مساحة الأراضي</dt><dd>{village.landAreaKm2} كم²</dd></div>}
        {records?.map(row => <div key={row.id}>
          <dt>السكان · {row.referenceYear}</dt>
          <dd>{row.populationValue.toLocaleString('ar-PS')} نسمة</dd>
          {row.source?.title && <small dir="auto">{row.source.title}</small>}
        </div>)}
      </dl>
      <div role="status">{failed
        ? <button className="atlas-retry" onClick={() => { setFailed(false); setAttempt(n => n + 1) }}>تعذّر تحميل بيانات السكان. أعد المحاولة</button>
        : !records && <small>جارٍ تحميل بيانات السكان…</small>}</div>
      <button className="primary" onClick={() => onOpen(village.id)}>اقرأ المزيد ←</button>
    </div>
  </>
}
