const bench = db.getSiblingDB('oliveconnect_bench');
const horloge = () => performance.now();
const chrono = (fn, n) => { fn(); const t0 = horloge(); for (let i = 0; i < n; i++) fn(); return (horloge() - t0) / n; };
const out = {};
const vergerId = bench.vergers.findOne()._id.toHexString();
// Time series : l'explain est enveloppé dans un pipeline (stages[0].$cursor)
for (const [cle, hint] of [['avec', null], ['sans', { $natural: 1 }]]) {
  let c = () => { let x = bench.donneesMeteo.find({ vergerId }).sort({ date: -1 }).limit(1); return hint ? x.hint(hint) : x; };
  const ex = c().explain('executionStats');
  const s = JSON.stringify(ex);
  const num = (k) => (s.match(new RegExp('"' + k + '":(\d+)', 'g')) || []).map((m) => +m.split(':')[1]);
  out['meteo_' + cle] = { stages: [...new Set((s.match(/"stage":"[A-Z_]+"/g) || []).map((m) => m.slice(9, -1)))].join(' > '),
    docs: Math.max(0, ...num('totalDocsExamined')), keys: Math.max(0, ...num('totalKeysExamined')), ms: chrono(() => c().toArray(), 10) };
}
// Sélectivité faible : {role: 1} contre composé {role: 1, statutCompte: 1}
const f = { role: 'AGRICULTEUR', statutCompte: 'EN_ATTENTE' };
bench.utilisateurs.createIndex({ role: 1, statutCompte: 1 });
for (const [cle, hint] of [['role', { role: 1 }], ['role_statut', { role: 1, statutCompte: 1 }], ['collscan', { $natural: 1 }]]) {
  const st = bench.utilisateurs.find(f).hint(hint).explain('executionStats').executionStats;
  out['attente_' + cle] = { keys: st.totalKeysExamined, docs: st.totalDocsExamined, n: st.nReturned, ms: chrono(() => bench.utilisateurs.find(f).hint(hint).toArray(), 50) };
}
bench.utilisateurs.dropIndex({ role: 1, statutCompte: 1 });
printjson(out);
