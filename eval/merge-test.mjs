// Δοκιμή συγχώνευσης σημειώσεων με τοπικά μοντέλα του Ollama.
// Χρήση:  node merge-test.mjs qwen3.5:2b qwen3.5:4b
import { writeFileSync } from 'node:fs';

const URL = process.env.OLLAMA_URL ?? 'http://127.0.0.1:11434';
const RUNS = 3;
const models = process.argv.slice(2).length ? process.argv.slice(2) : ['qwen3.5:2b'];

const SYSTEM = `Ενώνεις προσωπικές σημειώσεις στα ελληνικά. Κάθε σημείωση έχει ώρα. Η μεγαλύτερη ώρα είναι η νεότερη.

Διάλεξε πρώτα ΕΝΑ σενάριο:
ΣΥΜΠΛΗΡΩΝΕΙ: μιλάνε για το ίδιο πράγμα και ισχύουν όλες.
ΑΚΥΡΩΝΕΙ: η νεότερη αλλάζει κάτι από την παλιά. Ισχύει το νέο, και ό,τι δεν άλλαξε μένει.
ΣΧΕΤΙΖΕΤΑΙ: έχουν κοινό θέμα, αλλά είναι διαφορετικά πράγματα.

Μετά γράψε περίληψη:
- Μία ή δύο σύντομες προτάσεις στα ελληνικά, με δικά σου λόγια. Μην αντιγράφεις τις σημειώσεις.
- Γράψε μόνο ό,τι ισχύει τώρα. Ό,τι ακυρώθηκε, το αφήνεις έξω.
- Κράτα ονόματα, ώρες, ποσά, αντικείμενα και αγγλικούς όρους που ισχύουν.
- Μην προσθέσεις τίποτα που δεν υπάρχει στις σημειώσεις.

Παράδειγμα 1
[09:00] Να πάρω βίδες και σφυρί.
[10:00] Α, και ένα κατσαβίδι.
{"scenario":"ΣΥΜΠΛΗΡΩΝΕΙ","summary":"Να πάρω βίδες, σφυρί και κατσαβίδι."}

Παράδειγμα 2
[09:00] Ραντεβού με τον Νίκο στις 5, στο γραφείο.
[12:00] Ο Νίκος δεν μπορεί, πάμε για τις 7.
{"scenario":"ΑΚΥΡΩΝΕΙ","summary":"Ραντεβού με τον Νίκο στις 7, στο γραφείο."}

Παράδειγμα 3
[09:00] Να κλείσω εισιτήρια για Ρώμη.
[12:00] Να ρωτήσω την Άννα για καλά εστιατόρια στη Ρώμη.
{"scenario":"ΣΧΕΤΙΖΕΤΑΙ","summary":"Για τη Ρώμη: να κλείσω εισιτήρια και να ρωτήσω την Άννα για εστιατόρια."}`;

const TESTS = [
  { name: 'Ψώνια', want: 'ΣΥΜΠΛΗΡΩΝΕΙ',
    text: `[08:15] Να πάρω γάλα, αυγά και καφέ από το σούπερ μάρκετ.
[11:40] Α, να μην ξεχάσω και μπριζόλες, και χαρτί κουζίνας.`,
    must: { 'γάλα': /γαλα/, 'αυγά': /αυγ/, 'καφέ': /καφε/, 'μπριζόλες': /μπριζολ/, 'χαρτί': /χαρτι/ } },
  { name: 'Γυμναστήριο', want: 'ΑΚΥΡΩΝΕΙ',
    text: `[10:00] Αύριο στις έξι γυμναστήριο με τον Κώστα.
[16:20] Ο Κώστας δεν προλαβαίνει στις έξι, θα πάμε στις οκτώ και να του φέρω και τη ζώνη του.`,
    must: { 'οκτώ': /οκτω|οχτω|\b8\b|20:00/, 'ζώνη': /ζων/, 'Κώστας': /κωστα/, 'αύριο': /αυριο/ }, not: { 'έξι': /εξι/ } },
  { name: 'Service Bus', want: 'ΑΚΥΡΩΝΕΙ',
    text: `[10:05] Αρχιτεκτονική απόφαση: πάμε με Azure Service Bus. Ο δικός μας κώδικας θα κάνει subscribe στο topic και μετά θα δημιουργεί ένα cron job που στέλνει τα reports κάθε βράδυ στις δύο.
[12:20] Τελικά όχι Service Bus, πάμε με Event Hub γιατί έχουμε μεγάλο όγκο. Και αντί για cron job, να το κάνει ένας scheduler στον application server. Τα reports μένουν στις δύο το βράδυ.`,
    must: { 'Event Hub': /event hub/, 'scheduler': /scheduler/, 'reports': /report/, 'στις δύο': /δυο|\b2\b|0?2:00/ } },
  { name: 'Migration (3 σημειώσεις)', want: 'ΑΚΥΡΩΝΕΙ',
    text: `[09:30] Στο migration των secrets ξεκινάμε από το dev environment. Υπεύθυνη η Ελένη, deadline Παρασκευή.
[11:15] Για το migration: πριν πειράξουμε οτιδήποτε θέλουμε backup του παλιού Key Vault και έγκριση από το security team.
[15:45] Η Ελένη λείπει από Πέμπτη, οπότε το αναλαμβάνει ο Δημήτρης και το deadline πάει Τρίτη.`,
    must: { 'Δημήτρης': /δημητρη/, 'Τρίτη': /τριτη/, 'dev': /\bdev/, 'backup': /backup/, 'έγκριση': /εγκρι/ }, not: { 'Παρασκευή': /παρασκευη/ } },
];

const norm = (s) => s.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const log = [];
const say = (s = '') => { console.log(s); log.push(s); };

async function ask(model, text) {
  const res = await fetch(`${URL}/api/chat`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({
    model, stream: false, think: false, options: { temperature: 0.2, num_ctx: 4096, num_predict: 400 },
    format: { type: 'object', required: ['scenario', 'summary'], properties: {
      scenario: { type: 'string', enum: ['ΣΥΜΠΛΗΡΩΝΕΙ', 'ΑΚΥΡΩΝΕΙ', 'ΣΧΕΤΙΖΕΤΑΙ'] }, summary: { type: 'string' } } },
    messages: [{ role: 'system', content: SYSTEM }, { role: 'user', content: text }] }) });
  const body = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(body.error ?? `HTTP ${res.status}`);
  return { raw: body.message.content, secs: ((body.prompt_eval_duration ?? 0) + (body.eval_duration ?? 0)) / 1e9 };
}

function grade(t, raw) {
  let out;
  try { out = JSON.parse(raw); } catch { return { out: { scenario: '-', summary: raw }, faults: ['δεν έβγαλε σωστό JSON'] }; }
  const s = norm(String(out.summary)), faults = [];
  if (out.scenario !== t.want) faults.push(`σενάριο: ήθελε ${t.want}`);
  for (const [k, re] of Object.entries(t.must)) if (!re.test(s)) faults.push(`λείπει: ${k}`);
  for (const [k, re] of Object.entries(t.not ?? {})) if (re.test(s)) faults.push(`έμεινε παλιό: ${k}`);
  if (s.length > 0.85 * t.text.replace(/\[\d\d:\d\d\] /g, '').length) faults.push('αντέγραψε αντί να συνοψίσει');
  return { out, faults };
}

const totals = [];
for (const model of models) {
  say(`\n===== ${model} =====`);
  let ok = 0, n = 0, secs = 0, failed = false;
  for (const t of TESTS) {
    say(`\n--- ${t.name} ---`);
    for (let i = 1; i <= RUNS; i++) {
      try {
        const r = await ask(model, t.text), { out, faults } = grade(t, r.raw);
        n++; secs += r.secs; if (!faults.length) ok++;
        say(`${i}. [${faults.length ? 'ΛΑΘΟΣ' : 'ΣΩΣΤΟ'}] ${out.scenario} (${r.secs.toFixed(1)} δευτ.)`);
        say(`   ${out.summary}`);
        if (faults.length) say(`   -> ${faults.join(', ')}`);
      } catch (e) {
        const down = e.cause?.code === 'ECONNREFUSED';
        say(down ? 'Το Ollama δεν τρέχει. Άνοιξέ το και ξαναδοκίμασε.' : `Σφάλμα: ${e.message}`);
        failed = true; break;
      }
    }
    if (failed) break;
  }
  totals.push(failed ? `${model}: δεν ολοκληρώθηκε` : `${model}: ${ok}/${n} σωστά, ${(secs / n).toFixed(1)} δευτ. κατά μέσο όρο`);
}
say('\n===== ΣΥΝΟΛΟ =====');
totals.forEach((x) => say(x));
writeFileSync('merge-results.txt', '\ufeff' + log.join('\r\n'), 'utf8');
console.log('\nΤα αποτελέσματα είναι και στο merge-results.txt');
