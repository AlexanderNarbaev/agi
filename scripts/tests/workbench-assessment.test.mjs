import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import { runInNewContext } from 'node:vm';

const page = new URL('../../matrix-core/src/main/resources/META-INF/resources/workbench/index.html', import.meta.url);
const script = readFileSync(page, 'utf8').match(/<script>([\s\S]*?)<\/script>/)[1];
const pending = 'ASSESSMENT_PREPARATION_INCOMPLETE';
const report = {
  filename: 'sample.txt', format: 'TEXT', segments: 2, claimsProposed: 1, conceptsCreated: 1,
  sourceId: 'source-42', contentHash: 'a'.repeat(64), assessmentReady: false, assessmentWarning: pending
};

function workbench() {
  const elements = new Map();
  function element(id) {
    if (!elements.has(id)) elements.set(id, {
      value: '', textContent: '', innerHTML: '',
      addEventListener(name, handler) { this[name] = handler; }
    });
    return elements.get(id);
  }
  const routes = new Map();
  const context = {
    location: { search: '' }, URLSearchParams, FormData,
    document: { getElementById: element, querySelectorAll: () => [], addEventListener() {} },
    fetch: async path => routes.get(path.split('/').pop())?.() ?? Response.json([])
  };
  runInNewContext(script, context);
  element('doc-file').files = [new Blob(['sample'])];
  element('assess-items').innerHTML = 'Previous form';
  element('exercise-item').innerHTML = 'Previous exercise';
  routes.set('documents', () => Response.json(report));
  return { element, routes, context };
}

test('saved import warns, clears practice and recovers on the same source', async () => {
  const { element, routes, context } = workbench();
  await element('btn-import').click();
  const note = element('doc-note');
  assert.match(note.textContent, /source-42/);
  assert.match(note.textContent, /practice is paused/i);
  assert.match(note.textContent, /retry/i);
  assert.equal(element('assess-items').innerHTML, '');
  assert.equal(element('exercise-item').innerHTML, '');
  assert.equal(element('btn-import').disabled, false);

  routes.set('documents', () => Response.json({ ...report, assessmentReady: true, assessmentWarning: undefined }));
  await element('btn-import').click();
  assert.match(note.textContent, /source-42/);
  assert.doesNotMatch(note.textContent, /paused/i);
  routes.set('assessment', () => Response.json({ items: [{ id: 'new', prompt: 'New exercise' }] }));
  await context.loadAssessment();
  assert.match(element('assess-items').innerHTML, /New exercise/);
});

test('pending state after reopening clears both views and explains the recovery', async () => {
  for (const [route, handler] of [['assessment', 'loadAssessment'], ['next', 'loadNextExercise']]) {
    const { element, routes, context } = workbench();
    routes.set(route, () => Response.json({ error: pending }, { status: 503 }));
    await context[handler]();
    assert.equal(element('assess-items').innerHTML, '');
    assert.equal(element('exercise-item').innerHTML, '');
    assert.match(element('assess-meta').textContent, /practice is paused/i);
    assert.match(element('exercise-note').textContent, /retry/i);
  }
});

test('an earlier request cannot restore practice after a pending import or workspace switch', async () => {
  for (const switchWorkspace of [false, true]) {
    const { element, routes, context } = workbench();
    let reply;
    const wait = new Promise(resolve => { reply = resolve; });
    routes.set('assessment', async () => { await wait; return Response.json({ items: [{ prompt: 'Old' }] }); });
    routes.set('next', async () => { await wait; return Response.json({ selection: { prompt: 'Old' } }); });
    const outstanding = [context.loadAssessment(), context.loadNextExercise()];
    if (switchWorkspace) {
      element('ws-select').value = 'logic';
      element('ws-select').change();
    } else {
      await element('btn-import').click();
    }
    reply();
    await Promise.all(outstanding);
    assert.equal(element('assess-items').innerHTML, '');
    assert.equal(element('exercise-item').innerHTML, '');
  }
});

test('a pending submission clears stale forms without showing a grade', async () => {
  const { element, routes, context } = workbench();
  context.document.querySelector = element;
  routes.set('assess', () => Response.json({ error: pending }, { status: 503 }));
  await context.submit('old');
  assert.equal(element('assess-items').innerHTML, '');
  assert.equal(element('exercise-item').innerHTML, '');
  assert.match(element('assess-meta').textContent, /practice is paused/i);
});

test('an upload in the previous workspace never reports success in the selected workspace', async () => {
  const { element } = workbench();
  const upload = element('btn-import').click();
  element('ws-select').value = 'logic';
  element('ws-select').change();
  await upload;
  assert.equal(element('doc-note').textContent, '');
  assert.equal(element('btn-import').disabled, false);
});

function teaching() {
  const app = workbench();
  app.element('teach-concept').value = 'target';
  app.element('teach-level').value = 'INTRODUCTORY';
  app.element('teach-plan').innerHTML = 'Old exercise';
  app.element('teach-result').innerHTML = 'Old grade';
  return app;
}

const lesson = {
  conceptName: 'Lighthouse', datasetId: 'test', datasetVersion: 1,
  steps: [{ level: 'INTRODUCTORY', statement: 'On a basalt cliff', exercise: 'Explain', check: 'Cite' }],
  warning: 'Only confirmed steps <remain>'
};
const route = 'target?level=INTRODUCTORY';

test('a partial plan explains the omission and shows observations without crediting gain', async () => {
  const { element, routes } = teaching();
  routes.set(route, () => Response.json(lesson));
  routes.set('teach-back-experiment', () => Response.json({
    gainMeasured: false, metExpectation: false, conceptId: 'target', datasetId: 'test', datasetVersion: 1,
    phases: [{ name: 'post', itemsMeasured: 1, correct: 1, accuracy: 1, note: 'one trial' }],
    conclusion: 'Insufficient data'
  }));
  await element('btn-teach').click();
  assert.match(element('teach-plan').innerHTML, /Only confirmed steps &lt;remain&gt;/);
  assert.match(element('teach-plan').innerHTML, /basalt cliff/);
  assert.match(element('teach-result').innerHTML, /Insufficient data/);
  assert.match(element('teach-result').innerHTML, /one trial/);
  assert.doesNotMatch(element('teach-result').innerHTML, /NOT met|Old grade|undefined/);
});

test('no steps clears the old exercise and avoids a measurement request', async () => {
  const { element, routes } = teaching();
  let evaluations = 0;
  routes.set(route, () => Response.json({ ...lesson, steps: [], warning: 'Evidence needs revalidation' }));
  routes.set('teach-back-experiment', () => { evaluations++; return Response.json({}); });
  await element('btn-teach').click();
  assert.match(element('teach-plan').innerHTML, /Evidence needs revalidation/);
  assert.doesNotMatch(element('teach-plan').innerHTML, /exercise/i);
  assert.doesNotMatch(element('teach-result').innerHTML, /Old grade/);
  assert.equal(evaluations, 0);
});

test('a refused plan cannot leave an earlier exercise or grade on screen', async () => {
  const { element, routes } = teaching();
  routes.set(route, () => Response.json({ error: 'Not available' }, { status: 404 }));
  await element('btn-teach').click();
  assert.equal(element('teach-plan').innerHTML, '');
  assert.match(element('teach-result').innerHTML, /Not available/);
});

test('a delayed reply cannot repopulate a lesson after changing workspace or concept', async () => {
  for (const select of ['ws-select', 'teach-concept']) {
    const { element, routes } = teaching();
    let release;
    routes.set(route, () => new Promise(resolve => { release = () => resolve(Response.json(lesson)); }));
    const old = element('btn-teach').click();
    element(select).value = 'other';
    element(select).change();
    release();
    await old;
    assert.equal(element('teach-plan').innerHTML, '');
    assert.equal(element('teach-result').innerHTML, '');
  }
});

test('only a measured comparison shows the threshold result', async () => {
  const { element, routes } = teaching();
  routes.set(route, () => Response.json({ ...lesson, warning: null }));
  routes.set('teach-back-experiment', () => Response.json({
    gainMeasured: true, metExpectation: true, expectedMinimumGain: 0.2,
    conceptId: 'target', datasetId: 'test', datasetVersion: 1, phases: [],
    structuredAccuracy: 0.7, legacyAccuracy: 0.8, lexicalBaselineAccuracy: 0.3, conclusion: 'Measured'
  }));
  await element('btn-teach').click();
  assert.match(element('teach-result').innerHTML, /expected gain 0.2 <strong>met/);
  assert.match(element('teach-result').innerHTML, /Structured learner 0.7/);
});

test('progress explains missing retention without awarding zero and clears it after a new attempt', async () => {
  const { element, routes, context } = workbench();
  const states = [{ conceptId: 'plant', dimension: 'RECALL', stage: 'PRACTICE', score: 1, evidenceCount: 1, variantCount: 1 }];
  routes.set('learning-state', () => Response.json({
    states, retentionPending: { plant: 'Insufficient data. Try <plant> again in a later session.' }
  }));
  await context.loadProgress();
  const view = element('progress-states');
  assert.match(view.innerHTML, /Insufficient data/);
  assert.match(view.innerHTML, /&lt;plant&gt;/);
  assert.doesNotMatch(view.innerHTML, /<td>0<\/td>/);
  states.push({ ...states[0], dimension: 'RETENTION', score: 0, stage: 'EXPLORATION' });
  routes.set('learning-state', () => Response.json({ states, retentionPending: {} }));
  await context.loadProgress();
  assert.doesNotMatch(view.innerHTML, /Insufficient data/);
  assert.match(view.innerHTML, /<td>RETENTION<\/td>/);
  assert.match(view.innerHTML, /<td>0<\/td>/);
});

test('comparison displays both coverages, measured zero and no mean when evidence is absent', () => {
  const { context } = workbench();
  const row = { conceptId: 'a', name: '<A>', attempts: 0, score: null, stage: 'UNKNOWN' };
  const empty = { sessions: 1, conceptsAvailable: 1, conceptsMeasured: 0, theRetentionEvidence: 0,
    retentionByConcept: [row] };
  const retentionComparison = { conceptIds: [], baselineMean: null, consolidationMean: null,
    reason: 'Insufficient data' };
  const display = () => context.retentionTable({ baseline: empty, consolidation: empty, retentionComparison });
  assert.match(display(), /Insufficient data/);
  assert.doesNotMatch(display(), /null|undefined|NaN|<A>/);
  Object.assign(row, { attempts: 3, score: 0, stage: 'EXPLORATION' });
  Object.assign(empty, { conceptsMeasured: 1, theRetentionEvidence: 3 });
  Object.assign(retentionComparison, { conceptIds: ['a'], baselineMean: 0, consolidationMean: 0 });
  assert.match(display(), /&lt;A&gt;/);
  assert.match(display(), /0\.0000/);
  assert.match(display(), /1 \/ 1/);
  assert.doesNotMatch(display(), /Insufficient data|winner/i);
});
