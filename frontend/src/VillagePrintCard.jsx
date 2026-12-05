import { useEffect } from 'react'
import { createPortal } from 'react-dom'
import './VillagePrintCard.css'

export default function VillagePrintCard({ card, onClose }) {
  useEffect(() => {
    const originalTitle = document.title
    const root = document.getElementById('root')
    const originalInert = root.inert
    const previousFocus = document.activeElement
    const originalOverflow = document.body.style.overflow
    const alreadyOpen = document.body.classList.contains('village-card-open')
    document.body.classList.add('village-card-open')
    root.inert = true
    document.body.style.overflow = 'hidden'
    document.title = card.filename.replace(/\.pdf$/i, '')
    function keydown(event) { if (event.key === 'Escape') onClose() }
    document.addEventListener('keydown', keydown)
    return () => {
      document.title = originalTitle
      root.inert = originalInert
      document.body.style.overflow = originalOverflow
      if (!alreadyOpen) document.body.classList.remove('village-card-open')
      previousFocus?.focus()
      document.removeEventListener('keydown', keydown)
    }
  }, [card.filename, onClose])

  const { village } = card
  function reference(row) {
    const source = card.sources.find(source => source.id != null
      ? source.id === row.source?.id : source.title === row.source?.title)
    return source ? <span className="vpc-reference"> [{source.number}]</span> : null
  }
  return createPortal(
    <div className="village-print-layer" dir="rtl" role="dialog" aria-modal="true" aria-label="معاينة بطاقة القرية">
      <div className="vpc-toolbar">
        <p>معاينة البطاقة — اختر «حفظ بتنسيق PDF» من وجهة الطباعة. اسم الملف المقترح: <bdi>{card.filename}</bdi></p>
        <button autoFocus onClick={() => window.print()}>طباعة أو حفظ PDF</button>
        <button onClick={onClose}>إغلاق المعاينة</button>
      </div>
      <article className="vpc-sheet" aria-label={`بطاقة قرية ${village.nameAr}`}>
        <header className="vpc-header">
          <div className="vpc-brand">قريتي <bdi>Qaryati</bdi></div>
          <p>بطاقة القرية</p>
          <h1>{village.nameAr}</h1>
          {village.nameEn && <p className="vpc-english" dir="ltr">{village.nameEn}</p>}
          {card.governorate && <p>{card.governorate}</p>}
        </header>
        {village.locationDescription && <section><h2>الموقع</h2><p dir="auto">{village.locationDescription}</p></section>}
        {village.nameOrigin && <section><h2>أصل التسمية</h2><p dir="auto">{village.nameOrigin}</p></section>}
        {card.latestPopulation.length > 0 && <section>
          <h2>أحدث سنة سكان معتمدة: <bdi>{card.latestPopulation[0].referenceYear}</bdi></h2>
          <p className="vpc-note">سجل تاريخي موثق، وليس تقديرًا لعدد السكان الحالي.</p>
          {card.latestPopulation.length > 1 && <p className="vpc-note">توجد عدة سجلات معتمدة للسنة نفسها؛ تُعرض بمصادرها دون ترجيح.</p>}
          {card.latestPopulation.map(row => <div className="vpc-record" key={row.id}>
            <p><strong><bdi>{row.populationValue.toLocaleString('ar-PS')}</bdi> نسمة</strong>{reference(row)}</p>
            {row.referenceDate && <p>تاريخ السجل: <bdi>{row.referenceDate}</bdi></p>}
            {row.comparisonContext && <p dir="auto">{row.comparisonContext}</p>}
            {row.citationDetails && <p className="vpc-note" dir="auto">{row.citationDetails}</p>}
          </div>)}
        </section>}
        {card.sections.map(section => <section key={section.module}>
          <h2>{section.title}</h2>
          {section.records.map(row => <div className="vpc-record" key={row.id}>
            {row.name && <h3 dir="auto">{row.name}{reference(row)}</h3>}
            {row.description && <p dir="auto">{row.description}{!row.name && reference(row)}</p>}
          </div>)}
        </section>)}
        {card.mapUrl && <section>
          <h2>إحداثيات الموقع المسجلة</h2>
          <p>خط العرض: <bdi>{village.latitude}</bdi> — خط الطول: <bdi>{village.longitude}</bdi></p>
          <a href={card.mapUrl} target="_blank" rel="noreferrer">فتح الموقع على الخريطة</a>
          <p className="vpc-url" dir="ltr">{card.mapUrl}</p>
        </section>}
        {card.sources.length > 0 && <section className="vpc-sources">
          <h2>مصادر السجلات المدرجة</h2>
          <ol>{card.sources.map(source => <li key={source.number}>
            <span dir="auto">{source.title}</span>
            {source.publicationDate && <> — <bdi>{source.publicationDate}</bdi></>}
          </li>)}</ol>
        </section>}
        <footer className="vpc-footer">
          <p>Qaryati · تاريخ إصدار البطاقة: {card.issuedAt}</p>
          <p>بيانات التعريف من ملف القرية. المختارات من السجلات المعتمدة المتاحة وقت الإصدار.</p>
        </footer>
      </article>
    </div>, document.body,
  )
}
