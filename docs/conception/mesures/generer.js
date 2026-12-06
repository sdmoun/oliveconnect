// Génère une base OliveConnect aux volumes estimés (5 saisons d'historique) sur un
// MongoDB JETABLE (port 27019). Mêmes champs et mêmes index que le code
// (entités @Document, @Indexed, @CompoundIndex, DatabaseBootstrap).
// Pseudo-aléatoire déterministe : la même graine redonne les mêmes données.
const bench = db.getSiblingDB('oliveconnect_bench');
bench.dropDatabase();

let graine = 42;
const alea = () => { graine = (graine * 1103515245 + 12345) % 2147483648; return graine / 2147483648; };
const entier = (min, max) => min + Math.floor(alea() * (max - min + 1));
const choix = (t) => t[Math.floor(alea() * t.length)];
const pondere = (paires) => { let r = alea(), c = 0; for (const [v, p] of paires) { c += p; if (r < c) return v; } return paires[paires.length - 1][0]; };
const id = () => new ObjectId().toHexString();
const jour = 86400000;
const inserer = (coll, docs) => { for (let i = 0; i < docs.length; i += 10000) bench[coll].insertMany(docs.slice(i, i + 10000), { ordered: false }); };
// Saison s (0 = 2022 … 4 = 2026) : 1er octobre → 28 janvier (120 jours).
const debutSaison = (s) => new Date(Date.UTC(2022 + s, 9, 1)).getTime();
const dateEnSaison = (s) => new Date(debutSaison(s) + entier(0, 119) * jour + entier(6, 17) * 3600000);
const MAINTENANT = new Date(Date.UTC(2026, 11, 6, 12)); // 6 décembre 2026, pleine saison 4

// ---------------- utilisateurs : 800 agriculteurs + 40 personnels
const agriculteurs = [], utilisateurs = [];
const pressoirIds = Array.from({ length: 5 }, id);
for (let i = 0; i < 800; i++) {
  const u = { _id: new ObjectId(), nom: 'Agri' + i, prenom: 'P' + i, email: `agri${i}@coop.tn`, role: 'AGRICULTEUR',
    actif: true, statutCompte: pondere([['VALIDE', 0.95], ['EN_ATTENTE', 0.04], ['REFUSE', 0.01]]),
    dateCreation: dateEnSaison(entier(0, 4)), profil: { cin: String(10000000 + i), adresse: 'Sfax' } };
  utilisateurs.push(u); agriculteurs.push(u._id.toHexString());
}
const personnel = [['RESPONSABLE_COLLECTE', 10], ['CHEF_EQUIPE', 15], ['RESPONSABLE_LOGISTIQUE', 5], ['RESPONSABLE_PRESSOIR', 5], ['ADMINISTRATEUR', 5]];
const parRole = {};
for (const [role, n] of personnel) {
  parRole[role] = [];
  for (let i = 0; i < n; i++) {
    const u = { _id: new ObjectId(), nom: role + i, prenom: 'X', email: `${role.toLowerCase()}${i}@coop.tn`, role, actif: true,
      statutCompte: 'VALIDE', dateCreation: dateEnSaison(0), profil: role === 'RESPONSABLE_PRESSOIR' ? { pressoirId: pressoirIds[i] } : {} };
    utilisateurs.push(u); parRole[role].push(u._id.toHexString());
  }
}
inserer('utilisateurs', utilisateurs);

// ---------------- vergers (2 par agriculteur) et parcelles (4 en moyenne)
const varietes = ['Chemlali', 'Chetoui', 'Oueslati'].map((nom) => ({ _id: new ObjectId(), nom }));
inserer('varietesOlive', varietes);
const vergers = [], parcelles = [];
for (let i = 0; i < 1600; i++) {
  const v = { _id: new ObjectId(), nom: 'Verger ' + i, agriculteurId: agriculteurs[i % 800],
    localisation: { type: 'Point', coordinates: [10.40 + alea() * 0.5, 34.50 + alea() * 0.5] },
    superficie: entier(10, 200) / 10,
    statut: pondere([['RECOLTE', 0.40], ['EN_ATTENTE', 0.30], ['MATURITE_OPTIMALE', 0.15], ['EN_COURS_RECOLTE', 0.10], ['PROBLEME_SIGNALE', 0.05]]),
    niveauMaturite: alea(), dateCreation: dateEnSaison(entier(0, 4)) };
  vergers.push(v);
  const nb = pondere([[2, 0.3], [4, 0.5], [8, 0.2]]);
  for (let p = 0; p < nb; p++) {
    const va = choix(varietes);
    parcelles.push({ vergerId: v._id.toHexString(), nom: 'P' + p, superficie: 0.5, nombreArbres: entier(40, 300),
      variete: { varieteId: va._id.toHexString(), nom: va.nom } });
  }
}
inserer('vergers', vergers); inserer('parcelles', parcelles);
const vergerIds = vergers.map((v) => v._id.toHexString());
const proprietaire = Object.fromEntries(vergers.map((v) => [v._id.toHexString(), v.agriculteurId]));

// ---------------- ressources : 200 ouvriers, 30 tracteurs, 60 bennes, 20 matériels
const ressources = [];
for (const [type, n] of [['OUVRIER', 200], ['TRACTEUR', 30], ['BENNE', 60], ['MATERIEL', 20]]) {
  for (let i = 0; i < n; i++) ressources.push({ _id: new ObjectId(), type, libelle: `${type} ${i}`,
    statut: pondere([['DISPONIBLE', 0.9], ['MAINTENANCE', 0.07], ['INDISPONIBLE', 0.03]]),
    responsableLogistiqueId: choix(parRole.RESPONSABLE_LOGISTIQUE),
    attributsSpecifiques: type === 'BENNE' ? { capaciteKg: 1000 } : {} });
}
inserer('ressources', ressources);
const bennes = ressources.filter((r) => r.type === 'BENNE').map((r) => r._id.toHexString());
const autres = ressources.filter((r) => r.type !== 'BENNE').map((r) => r._id.toHexString());

// ---------------- récoltes (3 200/saison), tournées (~4 récoltes/tournée), réceptions (2 bennes/tournée)
const recoltes = [], tournees = [], receptions = [];
for (let s = 0; s < 5; s++) {
  const courante = s === 4;
  const lot = [];
  for (let i = 0; i < 3200; i++) {
    const vergerId = choix(vergerIds);
    const statut = courante
      ? pondere([['DEMANDEE', 0.10], ['VALIDEE', 0.10], ['PLANIFIEE', 0.15], ['EN_COURS', 0.05], ['TERMINEE', 0.55], ['ANNULEE', 0.05]])
      : pondere([['TERMINEE', 0.9], ['ANNULEE', 0.1]]);
    const r = { _id: new ObjectId(), vergerId, agriculteurId: proprietaire[vergerId], type: pondere([['PLANIFIEE', 0.8], ['URGENTE', 0.2]]),
      statut, dateSouhaitee: dateEnSaison(s), quantiteEstimee: entier(300, 3000), dateCreation: dateEnSaison(s) };
    if (statut === 'TERMINEE') r.quantiteRecoltee = Math.round(r.quantiteEstimee * (0.8 + alea() * 0.4));
    recoltes.push(r); lot.push(r);
  }
  const aPlanifier = lot.filter((r) => ['PLANIFIEE', 'EN_COURS', 'TERMINEE'].includes(r.statut));
  for (let i = 0; i < aPlanifier.length; i += 4) {
    const groupe = aPlanifier.slice(i, i + 4);
    const statutT = groupe[0].statut === 'TERMINEE' ? 'TERMINEE' : groupe[0].statut === 'EN_COURS' ? 'EN_COURS' : 'PLANIFIEE';
    const dateTournee = groupe[0].dateSouhaitee;
    const t = { _id: new ObjectId(), dateTournee, responsableCollecteId: choix(parRole.RESPONSABLE_COLLECTE),
      chefEquipeId: choix(parRole.CHEF_EQUIPE), statut: statutT, recolteIds: groupe.map((r) => r._id.toHexString()),
      ressourcesAffectees: [choix(bennes), choix(bennes), ...Array.from({ length: entier(3, 6) }, () => choix(autres))]
        .map((rid) => ({ ressourceId: rid, type: bennes.includes(rid) ? 'BENNE' : 'OUVRIER', creneauDebut: dateTournee, creneauFin: dateTournee })),
      avancement: statutT === 'TERMINEE' ? 1 : 0 };
    groupe.forEach((r) => { r.tourneeId = t._id.toHexString(); });
    tournees.push(t);
    if (statutT === 'TERMINEE') {
      for (const a of t.ressourcesAffectees.filter((x) => x.type === 'BENNE')) {
        receptions.push({ tourneeId: t._id.toHexString(), pressoirId: choix(pressoirIds), benneRessourceId: a.ressourceId,
          poids: entier(400, 1000), qualite: pondere([['EXTRA', 0.3], ['COURANTE', 0.55], ['LAMPANTE', 0.15]]),
          dateReception: new Date(dateTournee.getTime() + 5 * 3600000), responsablePressoirId: choix(parRole.RESPONSABLE_PRESSOIR) });
      }
    }
  }
}
inserer('recoltes', recoltes); inserer('tournees', tournees); inserer('receptionsPressoir', receptions);

// ---------------- alertes : 3 par verger et par saison (4 800/saison)
const alertes = [];
for (let s = 0; s < 5; s++) for (let i = 0; i < 4800; i++) {
  const v = choix(vergers);
  alertes.push({ vergerId: v._id.toHexString(), vergerSnapshot: { nom: v.nom, localisation: v.localisation }, agriculteurId: v.agriculteurId,
    type: pondere([['MATURITE_OPTIMALE', 0.5], ['PLUIE', 0.2], ['RAVAGEUR', 0.2], ['AUTRE', 0.1]]), description: 'Signalement',
    geolocalisation: v.localisation,
    statut: s === 4 ? pondere([['NOUVELLE', 0.08], ['EN_COURS_TRAITEMENT', 0.07], ['TRAITEE', 0.75], ['IGNOREE', 0.10]]) : pondere([['TRAITEE', 0.9], ['IGNOREE', 0.1]]),
    dateSignalement: dateEnSaison(s) });
}
inserer('alertes', alertes);

// ---------------- chargesPressoir : 5 pressoirs × 120 jours × 5 saisons
const charges = [];
for (let s = 0; s < 5; s++) for (let d = 0; d < 120; d++) for (const p of pressoirIds) {
  charges.push({ pressoirId: p, jour: new Date(debutSaison(s) + d * jour).toISOString().slice(0, 10), poidsRecu: entier(0, 5000) });
}
inserer('chargesPressoir', charges);

// ---------------- statistiquesAgregees : 36 mois × (vergers actifs du mois + 5 pressoirs + 1 global)
const stats = [];
for (let m = 0; m < 36; m++) {
  const periode = new Date(Date.UTC(2024, m, 1)).toISOString().slice(0, 7);
  for (const v of vergerIds.slice(0, 800)) stats.push({ type: 'VERGER', cibleId: v, periode, quantiteRecoltee: entier(0, 3000), nbRecoltes: entier(0, 3) });
  for (const p of pressoirIds) stats.push({ type: 'PRESSOIR', cibleId: p, periode, poidsRecu: entier(0, 90000) });
  stats.push({ type: 'GLOBAL', cibleId: 'GLOBAL', periode, quantiteRecoltee: entier(0, 900000) });
}
inserer('statistiquesAgregees', stats);

// ---------------- index : exactement ceux du code
bench.utilisateurs.createIndex({ email: 1 }, { unique: true });
bench.utilisateurs.createIndex({ role: 1 });
bench.utilisateurs.createIndex({ 'profil.pressoirId': 1 }, { unique: true, name: 'un_compte_par_pressoir',
  partialFilterExpression: { role: 'RESPONSABLE_PRESSOIR', 'profil.pressoirId': { $type: 'string' } } });
bench.vergers.createIndex({ localisation: '2dsphere' });
bench.vergers.createIndex({ agriculteurId: 1, statut: 1 });
bench.vergers.createIndex({ statut: 1 });
bench.parcelles.createIndex({ vergerId: 1 });
bench.alertes.createIndex({ statut: 1, dateSignalement: -1 });
bench.alertes.createIndex({ geolocalisation: '2dsphere' });
bench.alertes.createIndex({ agriculteurId: 1 });
bench.recoltes.createIndex({ agriculteurId: 1 });
bench.recoltes.createIndex({ statut: 1, dateSouhaitee: 1 });
bench.tournees.createIndex({ statut: 1, dateTournee: 1 });
bench.tournees.createIndex({ chefEquipeId: 1 });
bench.tournees.createIndex({ 'ressourcesAffectees.ressourceId': 1, dateTournee: 1 });
bench.tournees.createIndex({ dateTournee: 1 });
bench.ressources.createIndex({ type: 1, statut: 1 });
bench.chargesPressoir.createIndex({ pressoirId: 1, jour: 1 }, { unique: true });
bench.receptionsPressoir.createIndex({ pressoirId: 1, dateReception: -1 });
bench.receptionsPressoir.createIndex({ tourneeId: 1 });
bench.statistiquesAgregees.createIndex({ type: 1, cibleId: 1, periode: 1 }, { unique: true });
bench.statistiquesAgregees.createIndex({ periode: 1 });

// ---------------- météo : collection time series, 1 relevé/heure/verger pendant 30 jours
bench.createCollection('donneesMeteo', { timeseries: { timeField: 'date', metaField: 'vergerId', granularity: 'hours' } });
const debutMeteo = MAINTENANT.getTime() - 30 * jour;
let lotMeteo = [];
for (const v of vergerIds) {
  for (let h = 0; h < 30 * 24; h++) {
    lotMeteo.push({ vergerId: v, date: new Date(debutMeteo + h * 3600000), temperature: 10 + alea() * 15,
      pluviometrieMm: alea() < 0.05 ? alea() * 8 : 0, humidite: entier(40, 95) });
    if (lotMeteo.length === 20000) { bench.donneesMeteo.insertMany(lotMeteo, { ordered: false }); lotMeteo = []; }
  }
}
if (lotMeteo.length) bench.donneesMeteo.insertMany(lotMeteo, { ordered: false });

const bilan = {};
for (const c of bench.getCollectionNames().sort()) bilan[c] = bench[c].estimatedDocumentCount();
printjson(bilan);
