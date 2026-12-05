import test from 'node:test'
import assert from 'node:assert/strict'
import { buildVillageCard, cardFilename, loadVillageCard } from './villageCard.js'
const village = { id: 4, nameAr: 'بتير', nameEn: 'Battir', governorateId: 2 }
const source = { id: 8, title: 'مصدر موثق' }
const pop = (id, year, status = 'APPROVED', extra = {}) => ({id, referenceYear: year, populationValue: 1200, status, source, ...extra})
test('latest approved claims retain ties and exclude private states and superseded ancestors', () => {
 const card=buildVillageCard(village,[],{'population-records':[pop(1,2007),pop(2,2017),pop(3,2025,'PENDING'),pop(4,2024,'REJECTED'),pop(5,2017,'APPROVED',{supersedesId:2}),pop(6,2017)],'heritage-items':[{id:1,name:'خاص',verificationStatus:'PENDING',source},{id:2,name:'موثق',verificationStatus:'APPROVED',source}]})
 assert.deepEqual(card.latestPopulation.map(r=>r.id),[5,6]);assert.equal(card.sections[0].records[0].name,'موثق');assert.equal(card.sources.length,1)
})
test('missing values stay missing; coordinates require a valid pair, including valid zero',()=>{
 const c=buildVillageCard(village,[],{});assert.equal(c.mapUrl,null);assert.equal(c.governorate,undefined);assert.deepEqual(c.latestPopulation,[]);assert.deepEqual(c.sections,[]);assert.deepEqual(c.sources,[])
 assert.match(buildVillageCard({...village,latitude:0,longitude:0},[],{}).mapUrl,/mlat=0/)
 for(const coords of [{latitude:'',longitude:''},{latitude:31},{latitude:95,longitude:35},{latitude:'NaN',longitude:35}])assert.equal(buildVillageCard({...village,...coords},[],{}).mapUrl,null)
 assert.equal(cardFilename(village),'Qaryati_Battir.pdf');assert.equal(cardFilename({id:1,nameEn:'A/B: C'}),'Qaryati_AB_C.pdf')
})
test('only sources used by the three selected records are included',()=>{
 const c=buildVillageCard(village,[],{facilities:Array.from({length:4},(_,id)=>({id,name:'مرفق',verificationStatus:'APPROVED',source:{id,title:'مرجع '+id}}))});assert.equal(c.sections[0].records.length,3);assert.equal(c.sources.length,3);assert.ok(!c.sources.some(s=>s.id===3))
})
test('loader uses approved-filter GETs and checks every page for the latest year',async()=>{
 const paths=[];const card=await loadVillageCard(async path=>{paths.push(path);if(path==='/villages/4')return village;const u=new URL(path,'http://example.test');if(path.includes('population-records')){assert.equal(u.searchParams.get('status'),'APPROVED');return{content:[pop(Number(u.searchParams.get('page'))+1,u.searchParams.get('page')==='0'?2007:2017)],totalPages:2}}assert.equal(u.searchParams.get('verificationStatus'),'APPROVED');return{content:[],totalPages:0}},4,[])
 assert.equal(card.latestPopulation[0].referenceYear,2017);assert.equal(paths.length,6);assert.ok(paths.every(p=>p.startsWith('/villages/4')))
})
test('API failure rejects export instead of issuing a partial card',async()=>{await assert.rejects(loadVillageCard(async()=>{throw Error('offline')},4,[]),/offline/)})
test('blank optional text is hidden and long excerpts preserve existing words without inventing content',()=>{
 const original='كلمات عربية موثقة '.repeat(100)
 const c=buildVillageCard({...village,nameOrigin:'  ',locationDescription:'\n'},[],{facilities:[{id:1,name:' مرفق ',description:original,verificationStatus:'APPROVED',source}]})
 assert.equal(c.village.nameOrigin,null);assert.equal(c.village.locationDescription,null)
 const row=c.sections[0].records[0];assert.equal(row.name,'مرفق');assert.ok(row.description.length<=601);assert.ok(row.description.endsWith('…'));assert.ok(original.startsWith(row.description.slice(0,-1)))
})
