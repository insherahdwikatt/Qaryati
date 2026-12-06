import { useEffect, useRef, useState } from 'react'
import PalestineMap from './PalestineMap'
import VillageImage from './VillageImage'
import VillageMapPreview from './VillageMapPreview'
import { loadMapVillages, positionOf } from './mapData'
import './VillageAtlas.css'

export default function VillageAtlas({ request, governorates, onOpen }) {
  const [villages, setVillages] = useState([])
  const [status, setStatus] = useState('loading')
  const [selected, select] = useState(null)
  const [attempt, setAttempt] = useState(0)
  const picker = useRef(null)
  useEffect(() => {
    const controller = new AbortController()
    loadMapVillages(request, controller.signal).then(rows => {
      if (!controller.signal.aborted) { setVillages(rows); setStatus('ready') }
    }).catch(() => { if (!controller.signal.aborted) setStatus('error') })
    return () => controller.abort()
  }, [request, attempt])
  const nameOf = id => governorates.find(g => g.id === id)?.nameAr
  const missing = villages.filter(v => !positionOf(v))
  const mapped = villages.length - missing.length
  return <section className="village-atlas" aria-labelledby="atlas-title">
    <header className="atlas-heading">
      <h2 id="atlas-title">اكتشف فلسطين على الخريطة</h2>
      <p>لكل قرية موقع وحكاية، استكشف القرى الفلسطينية وتعرّف على تاريخها وتراثها.</p>
    </header>
    <div className="atlas-layout">
      <PalestineMap villages={villages} selected={selected} onSelect={select} onReset={() => select(null)} />
      <aside className="atlas-panel" aria-label="استكشاف القرى">
        {selected ? <VillageMapPreview key={selected.id} village={selected}
          governorate={nameOf(selected.governorateId)} request={request} onOpen={onOpen}
          onClose={() => { select(null); picker.current?.focus({ preventScroll: true }) }} />
          : <>
            <VillageImage name="بتير" governorate="بيت لحم" caption="بتير · بيت لحم" />
            <div className="atlas-copy">
              <h3>من أيّ قرية تبدأ الحكاية؟</h3>
              <p>اضغط على علامة لزيارة القرية، أو اختر اسمها من القائمة للاطّلاع على صورتها وبياناتها.</p>
            </div>
          </>}
        <div className="atlas-picker">
          <label htmlFor="atlas-village">اختر قرية</label>
          <select id="atlas-village" ref={picker} value={selected?.id ?? ''} disabled={!villages.length}
            onChange={e => select(villages.find(v => String(v.id) === e.target.value) || null)}>
            <option value="">عرض خريطة فلسطين</option>
            {villages.map(v => <option key={v.id} value={v.id}>{v.nameAr}
              {nameOf(v.governorateId) && ` · ${nameOf(v.governorateId)}`}{!positionOf(v) && ' (دون إحداثيات)'}</option>)}
          </select>
          <div role="status" className="atlas-status">
            {status === 'loading' && 'جارٍ تحميل مواقع القرى…'}
            {status === 'error' && <button className="atlas-retry" onClick={() => {
              setStatus('loading'); setAttempt(n => n + 1)
            }}>تعذّر تحميل القرى. أعد المحاولة</button>}
            {status === 'ready' && (!villages.length ? 'لا توجد قرى منشورة حاليًا.' :
              `مواقع موثّقة على الخريطة: ${mapped.toLocaleString('ar-PS')} من ${villages.length.toLocaleString('ar-PS')}`)}
          </div>
          {missing.length > 0 && <details className="atlas-missing">
            <summary>قرى بانتظار توثيق الموقع ({missing.length.toLocaleString('ar-PS')})</summary>
            <ul>{missing.map(v => <li key={v.id}><button onClick={() => select(v)}>{v.nameAr}</button></li>)}</ul>
          </details>}
        </div>
      </aside>
    </div>
  </section>
}
