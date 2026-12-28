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
