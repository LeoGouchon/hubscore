import fs from 'node:fs';
// node fetch.mjs [baseUrl] [outFile]: production API and data/matches.json by default
const [base='https://api.hubscore.leogouchon.com', outFile='data/matches.json']=process.argv.slice(2);
const out=[]; let pages=1;
for(let p=0;p<pages;p++){
  const r=await fetch(`${base}/api/v1/kicker/matches?page=${p}&size=50`);
  if(!r.ok) throw new Error(p+' HTTP '+r.status);
  const j=await r.json(); pages=j.totalPages;
  const pl=x=>x&&{id:x.id,g:x.globalEloBeforeMatch,s:x.seasonalEloBeforeMatch};
  for(const m of j.content) out.push({id:m.id,a1:pl(m.player1A),a2:pl(m.player2A),b1:pl(m.player1B),b2:pl(m.player2B),sa:m.scoreA,sb:m.scoreB,da:m.eloWinTeamA,db:m.eloWinTeamB,ds:m.deltaEloSeasonal,p:m.winChanceTeamA,t:m.createdAt});
  if(p===0) console.log('total',j.totalElements);
  await new Promise(r=>setTimeout(r,250));
}
fs.writeFileSync(outFile,JSON.stringify(out));
const ids=new Set(out.map(m=>m.id)); const ts={}; out.forEach(m=>ts[m.t]=(ts[m.t]||0)+1);
console.log({n:out.length,unique:ids.size,first:out[0].t,last:out.at(-1).t,dupTimestamps:Object.entries(ts).filter(([,c])=>c>1).length,nullP:out.filter(m=>m.p==null).length,p50:out.filter(m=>m.p===0.5).length,draws:out.filter(m=>m.sa===m.sb).length,v1:out.filter(m=>!m.a2).length,players:new Set(out.flatMap(m=>[m.a1,m.a2,m.b1,m.b2].filter(Boolean).map(x=>x.id))).size});
