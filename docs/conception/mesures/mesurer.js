// Mesure chaque requête fréquente du code AVEC son index puis SANS (hint {$natural: 1}
// force le parcours complet COLLSCAN). Écrit les résultats dans resultats.json.
const fs = require('fs');
const bench = db.getSiblingDB('oliveconnect_bench');
const SORTIE = process.env.SORTIE;
const horloge = () => (typeof performance !== 'undefined' ? performance.now() : Date.now());
const resultats = { requetes: [], ecriture: [], tailles: {}, croissance: [], precalcul: {}, ttl: {}, buckets: {} };

function etapes(plan, acc = []) {
  if (plan && typeof plan === 'object') {
    if (typeof plan.stage === 'string') acc.push(plan.stage);
    for (const k of Object.keys(plan)) if (k !== 'rejectedPlans') etapes(plan[k], acc);
  }
  return acc;
}
function chrono(fn, n) {
  fn(); // préchauffage (cache)
  const t0 = horloge();
  for (let i = 0; i < n; i++) fn();
  return (horloge() - t0) / n;
}
function curseur(r, hint) {
  let c = bench[r.coll].find(r.filtre, r.projection || {});
  if (r.sort) c = c.sort(r.sort);
  if (r.limit) c = c.limit(r.limit);
  if (hint) c = c.hint(hint);
  return c;
}
function mesurer(r) {
  const total = bench[r.coll].estimatedDocumentCount();
  const res = { ...r, filtre: JSON.stringify(r.filtre), sort: r.sort ? JSON.stringify(r.sort) : null, total };
  for (const [cle, hint] of [['avec', null], ['sans', { $natural: 1 }]]) {
    try {
      const ex = curseur(r, hint).explain('executionStats');
      const st = ex.executionStats;
      res[cle] = { etapes: [...new Set(etapes(ex.queryPlanner.winningPlan))].join(' > '), nReturned: st.nReturned,
        keys: st.totalKeysExamined, docs: st.totalDocsExamined,
        ms: chrono(() => curseur(r, hint).toArray(), r.n || 30) };
    } catch (e) { res[cle] = { erreur: e.message.split('\n')[0].slice(0, 140) }; }
  }
  res.selectivite = res.avec.nReturned !== undefined ? res.avec.nReturned / total : null;
  resultats.requetes.push(res);
}

// Valeurs réelles prises dans la base générée
const agri = bench.utilisateurs.findOne({ role: 'AGRICULTEUR' }, { _id: 1 })._id.toHexString();
const verger = bench.vergers.findOne({ agriculteurId: agri });
const vergerId = verger._id.toHexString();
const pressoir = bench.utilisateurs.findOne({ role: 'RESPONSABLE_PRESSOIR' }).profil.pressoirId;
const benneTournee = bench.tournees.findOne({ statut: 'TERMINEE' });
const ressource = benneTournee.ressourcesAffectees[0].ressourceId;
const d = (s) => new Date(s);

const REQUETES = [
  { cas: 'Connexion', methode: 'UtilisateurRepository.findByEmail', coll: 'utilisateurs', index: '{email: 1} unique', filtre: { email: 'agri123@coop.tn' } },
  { cas: 'Demandes de compte en attente', methode: 'findByRoleAndStatutCompte', coll: 'utilisateurs', index: '{role: 1}', filtre: { role: 'AGRICULTEUR', statutCompte: 'EN_ATTENTE' } },
  { cas: 'Comptes d\'un rôle rare', methode: 'findByRole(RESPONSABLE_PRESSOIR)', coll: 'utilisateurs', index: '{role: 1}', filtre: { role: 'RESPONSABLE_PRESSOIR' } },
  { cas: 'Mes vergers', methode: 'VergerRepository.findByAgriculteurId', coll: 'vergers', index: '{agriculteurId: 1, statut: 1} (préfixe)', filtre: { agriculteurId: agri } },
  { cas: 'Carte : vergers à moins de 5 km', methode: 'findByLocalisationNear', coll: 'vergers', index: '{localisation: "2dsphere"}', filtre: { localisation: { $nearSphere: { $geometry: verger.localisation, $maxDistance: 5000 } } } },
  { cas: 'Carte : vergers dans un rayon (sans tri)', methode: '$geoWithin (comparaison)', coll: 'vergers', index: '{localisation: "2dsphere"}', filtre: { localisation: { $geoWithin: { $centerSphere: [verger.localisation.coordinates, 5 / 6378.1] } } } },
  { cas: 'Parcelles d\'un verger', methode: 'ParcelleRepository.findByVergerIdOrderByNomAsc', coll: 'parcelles', index: '{vergerId: 1}', filtre: { vergerId }, sort: { nom: 1 } },
  { cas: 'File de planification', methode: 'RecolteRepository.findByStatutOrderByDateSouhaiteeAsc', coll: 'recoltes', index: '{statut: 1, dateSouhaitee: 1} (ESR)', filtre: { statut: 'DEMANDEE' }, sort: { dateSouhaitee: 1 } },
  { cas: 'Mes récoltes', methode: 'RecolteRepository.findByAgriculteurId', coll: 'recoltes', index: '{agriculteurId: 1}', filtre: { agriculteurId: agri } },
  { cas: 'File des alertes ouvertes', methode: 'findByStatutInOrderByDateSignalementDesc', coll: 'alertes', index: '{statut: 1, dateSignalement: -1} (ESR)', filtre: { statut: { $in: ['NOUVELLE', 'EN_COURS_TRAITEMENT'] } }, sort: { dateSignalement: -1 } },
  { cas: 'Mes signalements', methode: 'AlerteVergerRepository.findByAgriculteurId', coll: 'alertes', index: '{agriculteurId: 1}', filtre: { agriculteurId: agri } },
  { cas: 'Tournées d\'une semaine', methode: 'TourneeRepository.findByDateTourneeBetween', coll: 'tournees', index: '{dateTournee: 1}', filtre: { dateTournee: { $gte: d('2026-12-01'), $lt: d('2026-12-08') } } },
  { cas: 'Tournées occupantes du jour', methode: 'TourneeRepository.findOccupantesDuJour', coll: 'tournees', index: '{statut: 1, dateTournee: 1} (ESR)', filtre: { statut: { $in: ['PLANIFIEE', 'EN_COURS'] }, dateTournee: { $gte: d('2026-12-06'), $lt: d('2026-12-07') } } },
  { cas: 'Calendrier d\'une ressource', methode: 'findByRessourcesAffecteesRessourceIdOrderByDateTourneeAsc', coll: 'tournees', index: '{"ressourcesAffectees.ressourceId": 1, dateTournee: 1} (multikey)', filtre: { 'ressourcesAffectees.ressourceId': ressource }, sort: { dateTournee: 1 } },
  { cas: 'Réceptions d\'un pressoir', methode: 'findByPressoirIdOrderByDateReceptionDesc', coll: 'receptionsPressoir', index: '{pressoirId: 1, dateReception: -1}', filtre: { pressoirId: pressoir }, sort: { dateReception: -1 } },
  { cas: 'Une pesée par benne et par tournée', methode: 'existsByTourneeIdAndBenneRessourceId', coll: 'receptionsPressoir', index: '{tourneeId: 1}', filtre: { tourneeId: benneTournee._id.toHexString(), benneRessourceId: ressource }, limit: 1 },
  { cas: 'Compteur de charge du jour', methode: 'ChargePressoirRepository.findByPressoirIdAndJour', coll: 'chargesPressoir', index: '{pressoirId: 1, jour: 1} unique', filtre: { pressoirId: pressoir, jour: '2026-12-06' } },
  { cas: 'Tableau de bord d\'un mois', methode: 'StatistiqueAgregeeRepository.findByPeriode', coll: 'statistiquesAgregees', index: '{periode: 1}', filtre: { periode: '2026-11' } },
  { cas: 'Tendance sur 6 mois', methode: 'StatistiqueAgregeeRepository.findTendance', coll: 'statistiquesAgregees', index: '{type: 1, cibleId: 1, periode: 1} unique (ESR)', filtre: { type: 'GLOBAL', cibleId: 'GLOBAL', periode: { $gte: '2026-07', $lte: '2026-12' } }, sort: { periode: 1 } },
  { cas: 'Dernière mesure météo d\'un verger', methode: 'DonneeMeteoRepository.findTopByVergerIdOrderByDateDesc', coll: 'donneesMeteo', index: '{vergerId, date} (automatique, time series)', filtre: { vergerId }, sort: { date: -1 }, limit: 1, n: 10 },
];
REQUETES.forEach(mesurer);

// ---------- Requête précalculée (vue matérialisée) contre agrégation à la volée
const debutMois = d('2026-11-01'), finMois = d('2026-12-01');
const aLaVolee = () => {
  bench.recoltes.aggregate([
    { $match: { statut: 'TERMINEE', dateSouhaitee: { $gte: debutMois, $lt: finMois } } },
    { $lookup: { from: 'vergers', let: { v: { $toObjectId: '$vergerId' } },
                 pipeline: [{ $match: { $expr: { $eq: ['$_id', '$$v'] } } }, { $project: { superficie: 1 } }], as: 'verger' } },
    { $facet: { parVerger: [{ $group: { _id: '$vergerId', q: { $sum: '$quantiteRecoltee' }, e: { $sum: '$quantiteEstimee' }, n: { $sum: 1 } } }],
                global: [{ $group: { _id: null, q: { $sum: '$quantiteRecoltee' }, n: { $sum: 1 } } }] } },
  ]).toArray();
  bench.receptionsPressoir.aggregate([
    { $match: { dateReception: { $gte: debutMois, $lt: finMois } } },
    { $facet: { global: [{ $group: { _id: null, p: { $sum: '$poids' }, n: { $sum: 1 } } }],
                parQualite: [{ $group: { _id: '$qualite', p: { $sum: '$poids' } } }],
                parPressoir: [{ $group: { _id: '$pressoirId', p: { $sum: '$poids' } } }] } },
  ]).toArray();
};
resultats.precalcul = {
  aLaVoleeMs: chrono(aLaVolee, 10),
  precalculeMs: chrono(() => bench.statistiquesAgregees.find({ periode: '2026-11' }).toArray(), 30),
  docsSources: bench.recoltes.countDocuments({ statut: 'TERMINEE', dateSouhaitee: { $gte: debutMois, $lt: finMois } })
    + bench.receptionsPressoir.countDocuments({ dateReception: { $gte: debutMois, $lt: finMois } }),
  docsLus: bench.statistiquesAgregees.countDocuments({ periode: '2026-11' }),
};

// ---------- Coût d'écriture d'un index : 20 000 notifications, sans index puis avec les 3 du code
const notif = (i, agris) => ({ destinataireId: agris[i % agris.length], typeEvenement: 'RECOLTE_PLANIFIEE', message: 'Votre récolte est planifiée',
  lue: i % 5 !== 0, dateEnvoi: new Date(Date.UTC(2026, 11, 6) - (i % 90) * 86400000) });
const agrisIds = bench.utilisateurs.find({ role: 'AGRICULTEUR' }, { _id: 1 }).toArray().map((u) => u._id.toHexString());
for (const [nom, indexer] of [['aucun index (sauf _id)', false], ['3 index du code', true]]) {
  const essais = [];
  for (let e = 0; e < 3; e++) {
    bench.ecriture.drop();
    bench.createCollection('ecriture');
    if (indexer) {
      bench.ecriture.createIndex({ destinataireId: 1, lue: 1 });
      bench.ecriture.createIndex({ destinataireId: 1, dateEnvoi: -1 });
      bench.ecriture.createIndex({ dateEnvoi: 1 }, { expireAfterSeconds: 7776000 });
    }
    const docs = Array.from({ length: 20000 }, (_, i) => notif(i, agrisIds));
    const t0 = horloge();
    for (let i = 0; i < docs.length; i += 1000) bench.ecriture.insertMany(docs.slice(i, i + 1000));
    essais.push(horloge() - t0);
  }
  essais.sort((a, b) => a - b);
  resultats.ecriture.push({ cas: nom, docs: 20000, ms: essais[1], tailleIndexKo: Math.round(bench.ecriture.stats().totalIndexSize / 1024) });
}
bench.ecriture.drop();

// ---------- Croissance : compteur de non-lues sur 35 000 (TTL 90 j), 225 000 (5 ans sans TTL), 1 000 000
for (const taille of [35000, 225000, 1000000]) {
  bench.notifications.drop();
  for (let i = 0; i < taille; i += 20000) {
    bench.notifications.insertMany(Array.from({ length: Math.min(20000, taille - i) }, (_, k) => notif(i + k, agrisIds)), { ordered: false });
  }
  bench.notifications.createIndex({ destinataireId: 1, lue: 1 });
  bench.notifications.createIndex({ destinataireId: 1, dateEnvoi: -1 });
  const filtre = { destinataireId: agri, lue: false };
  const ligne = { taille };
  for (const [cle, hint] of [['avec', { destinataireId: 1, lue: 1 }], ['sans', { $natural: 1 }]]) {
    const ex = bench.notifications.explain('executionStats').count(filtre, { hint });
    ligne[cle] = { etapes: [...new Set(etapes(ex.queryPlanner.winningPlan))].join(' > '), docs: ex.executionStats.totalDocsExamined,
      keys: ex.executionStats.totalKeysExamined, ms: chrono(() => bench.notifications.countDocuments(filtre, { hint }), 10) };
  }
  resultats.croissance.push(ligne);
}

// ---------- Tailles : données et index par collection
for (const c of bench.getCollectionNames().filter((n) => !n.startsWith('system.')).sort()) {
  const s = bench[c].stats();
  resultats.tailles[c] = { docs: s.count, donneesKo: Math.round(s.size / 1024), stockageKo: Math.round(s.storageSize / 1024),
    indexKo: Math.round(s.totalIndexSize / 1024), index: Object.fromEntries(Object.entries(s.indexSizes || {}).map(([k, v]) => [k, Math.round(v / 1024)])) };
}
resultats.buckets = { mesures: bench.donneesMeteo.estimatedDocumentCount(), buckets: bench.getCollection('system.buckets.donneesMeteo').estimatedDocumentCount() };

// ---------- TTL : 225 000 notifications sur 5 ans, l'index TTL purge ce qui dépasse 90 jours
bench.notifications.drop();
for (let i = 0; i < 225000; i += 20000) {
  bench.notifications.insertMany(Array.from({ length: Math.min(20000, 225000 - i) }, (_, k) => ({
    destinataireId: agrisIds[(i + k) % agrisIds.length], lue: true, typeEvenement: 'RECOLTE_TERMINEE', message: 'x',
    dateEnvoi: new Date(Date.now() - ((i + k) % 1825) * 86400000) })), { ordered: false });
}
resultats.ttl.avant = bench.notifications.countDocuments({});
resultats.ttl.attendusApres = bench.notifications.countDocuments({ dateEnvoi: { $gt: new Date(Date.now() - 7776000 * 1000) } });
bench.notifications.createIndex({ dateEnvoi: 1 }, { expireAfterSeconds: 7776000 });
const t0 = Date.now();
while (bench.notifications.countDocuments({}) > resultats.ttl.attendusApres && Date.now() - t0 < 240000) sleep(5000);
resultats.ttl.apres = bench.notifications.countDocuments({});
resultats.ttl.secondes = Math.round((Date.now() - t0) / 1000);

fs.writeFileSync(SORTIE, JSON.stringify(resultats, null, 2));
print('ok ' + resultats.requetes.length + ' requêtes');
