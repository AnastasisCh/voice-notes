// Δοκιμή κατηγοριών με embeddings από το Ollama.
//   node category-test.mjs                      τρέχει όλα τα τεστ
//   node category-test.mjs "δική σου σημείωση"   δείχνει πού θα την έβαζε
// Άλλο μοντέλο:  $env:MODEL="jeffh/intfloat-multilingual-e5-small:f32"
const URL = process.env.OLLAMA_URL ?? 'http://127.0.0.1:11434';
const MODEL = process.env.MODEL ?? 'embeddinggemma';

// Άλλαξε ελεύθερα: λέξεις-κλειδιά και μερικές παλιές σημειώσεις για κάθε κατηγορία.
const CATS = {
  'Πειραιώς': { words: ['Key Vault', 'Service Bus', 'Event Hub', 'migration'],
    notes: ['Να αλλάξω τα configuration settings στο dev environment', 'Συνάντηση με την ομάδα της τράπεζας για το deployment'] },
  'AI evaluation': { words: ['transcript', 'agent', 'αξιολόγηση'],
    notes: ['Να βαθμολογήσω τις απαντήσεις του μοντέλου', 'Ο virtual agent δεν ακολούθησε τις οδηγίες στην κλήση'] },
  'Προσωπικά': { words: ['γυμναστήριο', 'ταξίδι', 'οικογένεια'],
    notes: ['Να πάρω τηλέφωνο τη μαμά', 'Να κλείσω ραντεβού στον οδοντίατρο'] },
  'Ψώνια': { words: ['σούπερ μάρκετ', 'γάλα', 'ψωμί'],
    notes: ['Να πάρω αυγά και καφέ', 'Τελείωσε το απορρυπαντικό'] },
};

// Οι περισσότερες επίτηδες ΔΕΝ έχουν λέξη-κλειδί.
const TESTS = [
  ['Να ελέγξω το Key Vault πριν το release', 'Πειραιώς'],
  ['Τα secrets στο Azure λήγουν την Παρασκευή', 'Πειραιώς'],
  ['Να ρωτήσω τους DevOps γιατί έσπασε το pipeline', 'Πειραιώς'],
  ['Να ελέγξω αν το bot απάντησε σωστά στον πελάτη', 'AI evaluation'],
  ['Να γράψω σχόλια για τη συνομιλία που βαθμολόγησα', 'AI evaluation'],
  ['Προπόνηση για πόδια στις οκτώ', 'Προσωπικά'],
  ['Να κλείσω ξενοδοχείο για τις διακοπές', 'Προσωπικά'],
  ['Γενέθλια της αδερφής μου την Κυριακή', 'Προσωπικά'],
  ['Μπριζόλες, ντομάτες και χαρτί κουζίνας', 'Ψώνια'],
  ['Μας τελείωσε το λάδι', 'Ψώνια'],
];

const norm = (s) => s.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const prefix = (t) => (/e5/i.test(MODEL) ? 'query: ' : /embeddinggemma/i.test(MODEL) ? 'task: classification | query: ' : '') + t;

async function embed(texts) {
  const r = await fetch(`${URL}/api/embed`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ model: MODEL, input: texts.map(prefix) }) });
  const b = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(b.error ?? `HTTP ${r.status}`);
  return b.embeddings.map((v) => { const n = Math.hypot(...v); return v.map((x) => x / n); });
}
const cos = (a, b) => a.reduce((s, x, i) => s + x * b[i], 0);
const byWords = (t) => Object.keys(CATS).find((c) => CATS[c].words.some((w) => norm(t).includes(norm(w)))) ?? '-';

async function main() {
  const own = process.argv.slice(2).join(' ').trim();
  const tests = own ? [[own, null]] : TESTS;
  const refs = Object.entries(CATS).flatMap(([c, { words, notes }]) => [c, ...words, ...notes].map((t) => ({ c, t })));
  const refVecs = await embed(refs.map((r) => r.t));
  await embed(['ζέσταμα']);
  let ok = 0, okWords = 0, ms = 0;
  console.log(`Μοντέλο: ${MODEL}\n`);
  for (const [text, want] of tests) {
    const t0 = performance.now(), [v] = await embed([text]); ms += performance.now() - t0;
    const best = {};
    refs.forEach((r, i) => { const s = cos(v, refVecs[i]); if (!best[r.c] || s > best[r.c].s) best[r.c] = { s, t: r.t }; });
    const rank = Object.entries(best).sort((a, b) => b[1].s - a[1].s), kw = byWords(text);
    if (rank[0][0] === want) ok++;
    if (kw === want) okWords++;
    console.log(`${want ? (rank[0][0] === want ? '[ΣΩΣΤΟ]' : '[ΛΑΘΟΣ]') : '[ΔΙΚΗ ΣΟΥ]'} ${text}`);
    console.log(`   ${rank.map(([c, x]) => `${c} ${x.s.toFixed(2)}`).join('  |  ')}`);
    console.log(`   έμοιασε με: "${rank[0][1].t}"   λέξεις-κλειδιά: ${kw}${want && rank[0][0] !== want ? `   ήθελε: ${want}` : ''}\n`);
  }
  if (!own) console.log(`Embeddings: ${ok}/${tests.length} σωστά    Μόνο λέξεις-κλειδιά: ${okWords}/${tests.length}`);
  console.log(`Χρόνος ανά σημείωση: ${(ms / tests.length).toFixed(0)} ms (στον υπολογιστή)`);
}
main().catch((e) => { console.error(e.cause?.code === 'ECONNREFUSED' ? 'Το Ollama δεν τρέχει. Άνοιξέ το και ξαναδοκίμασε.' : `Σφάλμα: ${e.message}`); process.exitCode = 1; });
