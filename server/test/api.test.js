'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { start } = require('../server.js');

let app, base;
test.before(async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'nafwave-'));
  app = await start({ port: 0, host: '127.0.0.1', dataDir: dir, limits: false });
  base = `http://127.0.0.1:${app.port}`;
});
test.after(() => app.close());

async function api(method, p, { body, token, query } = {}) {
  const url = new URL(base + p);
  for (const [k, v] of Object.entries(query || {})) url.searchParams.set(k, v);
  const r = await fetch(url, {
    method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  return { status: r.status, json: await r.json() };
}
const signup = async (email, name) => {
  const r = await api('POST', '/auth/signup', { body: { email, password: 'rahasia123', name } });
  assert.equal(r.status, 200);
  return { token: r.json.access_token, refresh: r.json.refresh_token, id: r.json.user.id };
};
const SONG = 'https://music.youtube.com/watch?v=abc';

test('akun: daftar, masuk, salah sandi, refresh, tanpa token', async () => {
  const a = await signup('a@x.com', 'Ani');
  assert.equal((await api('POST', '/auth/signup', { body: { email: 'a@x.com', password: 'rahasia123', name: 'X' } })).status, 409);
  assert.equal((await api('POST', '/auth/signup', { body: { email: 'b@x.com', password: 'pendek', name: 'X' } })).status, 400);
  assert.equal((await api('POST', '/auth/login', { body: { email: 'a@x.com', password: 'salah-salah' } })).status, 400);
  const login = await api('POST', '/auth/login', { body: { email: 'A@x.com', password: 'rahasia123' } });
  assert.equal(login.status, 200);
  const ref = await api('POST', '/auth/refresh', { body: { refresh_token: a.refresh } });
  assert.equal(ref.status, 200);
  assert.equal((await api('POST', '/auth/refresh', { body: { refresh_token: a.refresh } })).status, 401); // dirotasi
  assert.equal((await api('GET', '/rating', { query: { song: SONG } })).status, 401);
  assert.equal((await api('GET', '/rating', { token: 'ngawur.ngawur', query: { song: SONG } })).status, 401);
});

test('rating dan komentar', async () => {
  const a = await signup('r1@x.com', 'Rani'), b = await signup('r2@x.com', 'Rudi');
  await api('PUT', '/rating', { token: a.token, body: { song: SONG, score: 8 } });
  await api('PUT', '/rating', { token: b.token, body: { song: SONG, score: 5 } });
  await api('PUT', '/rating', { token: b.token, body: { song: SONG, score: 6 } });
  assert.deepEqual((await api('GET', '/rating', { token: a.token, query: { song: SONG } })).json, { average: 7, total: 2 });
  assert.equal((await api('GET', '/my-rating', { token: b.token, query: { song: SONG } })).json.score, 6);
  assert.equal((await api('PUT', '/rating', { token: a.token, body: { song: SONG, score: 11 } })).status, 400);

  const c1 = await api('POST', '/comments', { token: a.token, body: { song: SONG, body: 'Bagus' } });
  const c2 = await api('POST', '/comments', { token: b.token, body: { song: SONG, body: 'Setuju', parent_id: c1.json.id } });
  assert.equal((await api('POST', '/comments', { token: b.token, body: { song: 'lain', body: 'x', parent_id: c1.json.id } })).status, 400);
  let list = (await api('GET', '/comments', { token: a.token, query: { song: SONG } })).json;
  assert.deepEqual(list.map((c) => [c.name, c.body, c.parent_id]), [['Rani', 'Bagus', null], ['Rudi', 'Setuju', c1.json.id]]);
  await api('DELETE', `/comments/${c1.json.id}`, { token: b.token }); // bukan miliknya: tidak terhapus
  assert.equal((await api('GET', '/comments', { token: a.token, query: { song: SONG } })).json.length, 2);
  await api('DELETE', `/comments/${c1.json.id}`, { token: a.token }); // induk hilang, balasan ikut hilang
  assert.equal((await api('GET', '/comments', { token: a.token, query: { song: SONG } })).json.length, 0);
  assert.ok(c2.json.id);
});

test('teman dan chat', async () => {
  const a = await signup('t1@x.com', 'Tono'), b = await signup('t2@x.com', 'Tika');
  const found = (await api('GET', '/users', { token: a.token, query: { q: 'tik' } })).json;
  assert.deepEqual(found, [{ id: b.id, name: 'Tika' }]);
  assert.equal((await api('POST', '/messages', { token: a.token, body: { receiver: b.id, body: 'hai' } })).status, 403);
  assert.equal((await api('POST', '/friendships', { token: a.token, body: { addressee: b.id } })).status, 200);
  assert.equal((await api('POST', '/friendships', { token: b.token, body: { addressee: a.id } })).status, 409);
  const fa = (await api('GET', '/friendships', { token: a.token })).json[0];
  const fb = (await api('GET', '/friendships', { token: b.token })).json[0];
  assert.deepEqual([fa.incoming, fa.accepted, fa.other.name], [false, false, 'Tika']);
  assert.deepEqual([fb.incoming, fb.other.name], [true, 'Tono']);
  assert.equal((await api('POST', `/friendships/${fb.id}/accept`, { token: a.token })).status, 404); // pengirim tak bisa menerima
  assert.equal((await api('POST', `/friendships/${fb.id}/accept`, { token: b.token })).status, 200);
  await api('POST', '/messages', { token: a.token, body: { receiver: b.id, body: 'hai' } });
  await api('POST', '/messages', { token: b.token, body: { receiver: a.id, body: 'halo' } });
  const msgs = (await api('GET', '/messages', { token: a.token, query: { friend: b.id } })).json;
  assert.deepEqual(msgs.map((m) => [m.mine, m.body]), [[true, 'hai'], [false, 'halo']]);
  const c = await signup('t3@x.com', 'Tuti');
  assert.deepEqual((await api('GET', '/messages', { token: c.token, query: { friend: b.id } })).json, []); // tak bisa mengintip
  await api('DELETE', `/friendships/${fa.id}`, { token: a.token });
  assert.equal((await api('GET', '/friendships', { token: b.token })).json.length, 0);
});

test('riwayat dengar: statistik, badge, recap, playlist otomatis', async () => {
  const a = await signup('p1@x.com', 'Pia');
  for (let i = 0; i < 3; i++) await api('POST', '/plays', { token: a.token, body: { song: SONG, title: 'Lagu A', artist: 'Band A' } });
  await api('POST', '/plays', { token: a.token, body: { song: SONG + '2', title: 'Lagu B', artist: 'Band B' } });
  const tz = 'Asia/Jakarta';
  const s = (await api('GET', '/stats', { token: a.token, query: { user: a.id, tz } })).json;
  assert.deepEqual([s.songs, s.plays, s.streak, s.friends, s.ratings], [2, 4, 1, 0, 0]);
  const pr = (await api('GET', '/progress', { token: a.token, query: { user: a.id, tz } })).json;
  assert.deepEqual([pr.top_song, pr.best_streak, pr.comments], [3, 1, 0]);
  const today = new Date().toISOString().slice(0, 10);
  const from = new Date(Date.now() - 2 * 86400000).toISOString().slice(0, 10);
  const to = new Date(Date.now() + 2 * 86400000).toISOString().slice(0, 10);
  const rc = (await api('GET', '/recap', { token: a.token, query: { from, to, tz } })).json;
  assert.deepEqual([rc.plays, rc.songs, rc.days], [4, 2, 1]);
  assert.deepEqual(rc.top_songs.map((x) => [x.title, x.n]), [['Lagu A', 3], ['Lagu B', 1]]);
  assert.deepEqual(rc.top_artists, [{ artist: 'Band A', n: 3 }, { artist: 'Band B', n: 1 }]);
  assert.equal((await api('GET', '/recap', { token: a.token, query: { from: 'x', to, tz } })).status, 400);
  const top = (await api('GET', '/auto-playlist', { token: a.token, query: { kind: 'top_all' } })).json;
  assert.deepEqual(top.map((x) => x.title), ['Lagu A', 'Lagu B']);
  const recent = (await api('GET', '/auto-playlist', { token: a.token, query: { kind: 'recent' } })).json;
  assert.equal(recent.length, 2);
  assert.ok(today);
});

test('playlist publik dan rating playlist', async () => {
  const a = await signup('q1@x.com', 'Qori'), b = await signup('q2@x.com', 'Qodir');
  const songs = [{ id: SONG, title: 'Lagu A', artist: 'Band A' }];
  assert.equal((await api('PUT', '/playlists', { token: a.token, body: { name: 'Santai', songs: [] } })).status, 400);
  await api('PUT', '/playlists', { token: a.token, body: { name: 'Santai', songs } });
  await api('PUT', '/playlists', { token: a.token, body: { name: 'Santai', songs: [...songs, ...songs] } }); // timpa
  assert.deepEqual((await api('GET', '/playlists/mine', { token: a.token })).json, ['Santai']);
  const list = (await api('GET', '/playlists', { token: b.token, query: { owner: a.id } })).json;
  assert.equal(list.length, 1);
  assert.deepEqual([list[0].name, list[0].owner_name, list[0].count], ['Santai', 'Qori', 2]);
  const id = list[0].id;
  assert.equal((await api('GET', `/playlists/${id}/songs`, { token: b.token })).json.length, 2);
  assert.equal((await api('PUT', `/playlists/${id}/rating`, { token: a.token, body: { score: 10 } })).status, 403);
  await api('PUT', `/playlists/${id}/rating`, { token: b.token, body: { score: 9 } });
  assert.deepEqual((await api('GET', `/playlists/${id}/rating`, { token: a.token })).json, { average: 9, total: 1 });
  assert.equal((await api('GET', `/playlists/${id}/my-rating`, { token: b.token })).json.score, 9);
  await api('DELETE', '/playlists', { token: a.token, query: { name: 'Santai' } });
  assert.deepEqual((await api('GET', '/playlists/mine', { token: a.token })).json, []);
});

test('health dan jalur tak dikenal', async () => {
  assert.equal((await api('GET', '/health')).json.ok, true);
  assert.equal((await api('GET', '/tidak-ada')).status, 404);
});

test('pembatas laju menolak pendaftaran beruntun', async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'nafwave-'));
  const lim = await start({ port: 0, host: '127.0.0.1', dataDir: dir });
  try {
    let last;
    for (let i = 0; i < 12; i++) {
      last = (await fetch(`http://127.0.0.1:${lim.port}/auth/signup`, {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email: `u${i}@x.com`, password: 'rahasia123', name: 'U' }),
      })).status;
    }
    assert.equal(last, 429);
  } finally { await lim.close(); }
});
