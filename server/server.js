'use strict';
// NafWave server: satu file, tanpa dependensi (Node >= 22.13, SQLite bawaan).
const http = require('node:http');
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const { DatabaseSync } = require('node:sqlite');

const ACCESS_TTL = 60 * 60 * 1000;            // 1 jam
const REFRESH_TTL = 90 * 24 * 60 * 60 * 1000; // 90 hari
const MAX_BODY = 300 * 1024;

class HttpError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
const bad = (m) => new HttpError(400, m);

function start({ port = 8080, host = '0.0.0.0', dataDir = path.join(__dirname, 'data'), secret, limits = true } = {}) {
  fs.mkdirSync(dataDir, { recursive: true });
  const key = secret || loadSecret(dataDir);
  const db = new DatabaseSync(path.join(dataDir, 'nafwave.db'));
  db.exec('PRAGMA journal_mode = WAL; PRAGMA foreign_keys = ON; PRAGMA busy_timeout = 5000;');
  migrate(db);

  const q = (sql) => db.prepare(sql);
  const stmt = {
    userByEmail: q('select * from users where email = ?'),
    userById: q('select id, name from users where id = ?'),
  };

  // ---------- token ----------
  const b64 = (b) => Buffer.from(b).toString('base64url');
  function signAccess(userId) {
    const payload = b64(JSON.stringify({ sub: userId, exp: Date.now() + ACCESS_TTL }));
    const mac = crypto.createHmac('sha256', key).update(payload).digest('base64url');
    return `${payload}.${mac}`;
  }
  function verifyAccess(token) {
    const [payload, mac] = String(token).split('.');
    if (!payload || !mac) return null;
    const want = crypto.createHmac('sha256', key).update(payload).digest();
    const got = Buffer.from(mac, 'base64url');
    if (got.length !== want.length || !crypto.timingSafeEqual(got, want)) return null;
    try {
      const p = JSON.parse(Buffer.from(payload, 'base64url').toString());
      return p.exp > Date.now() ? p.sub : null;
    } catch { return null; }
  }
  const sha = (s) => crypto.createHash('sha256').update(s).digest('hex');
  function newSession(userId) {
    const refresh = crypto.randomBytes(32).toString('base64url');
    q('insert into refresh_tokens (token_hash, user_id, expires_at) values (?,?,?)')
      .run(sha(refresh), userId, Date.now() + REFRESH_TTL);
    q('delete from refresh_tokens where expires_at < ?').run(Date.now());
    return { access_token: signAccess(userId), refresh_token: refresh, user: { id: userId } };
  }

  // ---------- kata sandi ----------
  const scrypt = (pw, salt) => new Promise((res, rej) =>
    crypto.scrypt(pw, salt, 32, { N: 16384, r: 8, p: 1 }, (e, k) => (e ? rej(e) : res(k))));
  async function hashPassword(pw) {
    const salt = crypto.randomBytes(16);
    return `scrypt$${salt.toString('base64')}$${(await scrypt(pw, salt)).toString('base64')}`;
  }
  async function checkPassword(pw, stored) {
    const [, s, h] = stored.split('$');
    const got = await scrypt(pw, Buffer.from(s, 'base64'));
    const want = Buffer.from(h, 'base64');
    return got.length === want.length && crypto.timingSafeEqual(got, want);
  }

  // ---------- pembatas laju ----------
  const hits = new Map();
  function limit(bucket, max, windowMs) {
    if (!limits) return;
    const now = Date.now();
    const e = hits.get(bucket);
    if (!e || e.reset < now) { hits.set(bucket, { n: 1, reset: now + windowMs }); return; }
    if (++e.n > max) throw new HttpError(429, 'Terlalu banyak percobaan. Coba lagi nanti.');
  }
  const sweep = setInterval(() => { const n = Date.now(); for (const [k, v] of hits) if (v.reset < n) hits.delete(k); }, 60_000);
  sweep.unref();

  // ---------- validasi ----------
  const str = (v, name, min, max) => {
    if (typeof v !== 'string') throw bad(`${name} tidak valid.`);
    const t = v.trim();
    if (t.length < min || t.length > max) throw bad(`${name} harus ${min}-${max} karakter.`);
    return t;
  };
  const songId = (v) => {
    if (typeof v !== 'string' || v.length < 1 || v.length > 300) throw bad('ID lagu tidak valid.');
    return v;
  };
  const score = (v) => {
    if (!Number.isInteger(v) || v < 0 || v > 10) throw bad('Rating harus 0-10.');
    return v;
  };
  const idNum = (v) => {
    const n = Number(v);
    if (!Number.isSafeInteger(n) || n < 1) throw bad('ID tidak valid.');
    return n;
  };
  const optText = (v, max) => (typeof v === 'string' && v.trim() ? v.trim().slice(0, max) : null);

  // ---------- tanggal per zona waktu ----------
  const fmts = new Map();
  function dayOf(ms, tz) {
    let f = fmts.get(tz);
    if (!f) {
      try { f = new Intl.DateTimeFormat('en-CA', { timeZone: tz, year: 'numeric', month: '2-digit', day: '2-digit' }); }
      catch { tz = 'UTC'; f = new Intl.DateTimeFormat('en-CA', { timeZone: 'UTC', year: 'numeric', month: '2-digit', day: '2-digit' }); }
      fmts.set(tz, f);
    }
    return f.format(ms);
  }
  const dayNum = (s) => { const [y, m, d] = s.split('-').map(Number); return Math.round(Date.UTC(y, m - 1, d) / 86400000); };
  const tzOf = (v) => (typeof v === 'string' && v.length <= 60 ? v : 'UTC');
  const dateParam = (v, name) => {
    if (typeof v !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(v)) throw bad(`${name} harus YYYY-MM-DD.`);
    return v;
  };
  function streaks(days, tz) {
    const nums = [...new Set(days.map(dayNum))].sort((a, b) => a - b);
    const runs = [];
    let len = 0, prev = null;
    for (const d of nums) {
      if (prev !== null && d === prev + 1) len++;
      else { if (prev !== null) runs.push({ len, last: prev }); len = 1; }
      prev = d;
    }
    if (prev !== null) runs.push({ len, last: prev });
    const today = dayNum(dayOf(Date.now(), tz));
    return {
      best: runs.reduce((m, r) => Math.max(m, r.len), 0),
      current: runs.filter((r) => r.last >= today - 1).reduce((m, r) => Math.max(m, r.len), 0),
    };
  }
  const playTimes = (uid) => q('select played_at from plays where user_id = ?').all(uid).map((r) => r.played_at);

  // ---------- rute ----------
  const routes = [];
  const route = (method, pattern, auth, fn) => routes.push({ method, re: new RegExp(`^${pattern}$`), auth, fn });
  const likeEscape = (s) => s.replace(/[\\%_]/g, (c) => '\\' + c);

  route('GET', '/health', false, () => ({ ok: true }));

  // Akun
  route('POST', '/auth/signup', false, async ({ body, ip }) => {
    limit(`signup:${ip}`, 10, 60 * 60 * 1000);
    const email = str(body.email, 'Email', 3, 200).toLowerCase();
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) throw bad('Email tidak valid.');
    if (typeof body.password !== 'string' || body.password.length < 8 || body.password.length > 200)
      throw bad('Kata sandi minimal 8 karakter.');
    const name = str(body.name ?? 'Pengguna', 'Nama', 1, 30);
    if (stmt.userByEmail.get(email)) throw new HttpError(409, 'Email sudah terdaftar.');
    const id = crypto.randomUUID();
    q('insert into users (id, email, pass, name, created_at) values (?,?,?,?,?)')
      .run(id, email, await hashPassword(body.password), name, Date.now());
    return newSession(id);
  });

  route('POST', '/auth/login', false, async ({ body, ip }) => {
    limit(`login:${ip}`, 20, 15 * 60 * 1000);
    const email = typeof body.email === 'string' ? body.email.trim().toLowerCase() : '';
    limit(`login-email:${email}`, 10, 15 * 60 * 1000);
    const u = stmt.userByEmail.get(email);
    const ok = u && typeof body.password === 'string' && (await checkPassword(body.password, u.pass));
    if (!ok) throw new HttpError(400, 'Email atau kata sandi salah.');
    return newSession(u.id);
  });

  route('POST', '/auth/refresh', false, ({ body, ip }) => {
    limit(`refresh:${ip}`, 60, 60 * 60 * 1000);
    if (typeof body.refresh_token !== 'string') throw new HttpError(401, 'Silakan masuk lagi.');
    const h = sha(body.refresh_token);
    const row = q('select * from refresh_tokens where token_hash = ?').get(h);
    if (!row || row.expires_at < Date.now()) throw new HttpError(401, 'Silakan masuk lagi.');
    q('delete from refresh_tokens where token_hash = ?').run(h); // dirotasi
    return newSession(row.user_id);
  });

  route('POST', '/auth/logout', true, ({ body, uid }) => {
    if (typeof body.refresh_token === 'string')
      q('delete from refresh_tokens where token_hash = ? and user_id = ?').run(sha(body.refresh_token), uid);
    return { ok: true };
  });

  // Rating lagu
  route('GET', '/rating', true, ({ query }) => {
    const r = q('select coalesce(round(avg(score), 1), 0) as average, count(*) as total from ratings where song_id = ?')
      .get(songId(query.song));
    return { average: r.average, total: r.total };
  });
  route('GET', '/my-rating', true, ({ query, uid }) => {
    const r = q('select score from ratings where user_id = ? and song_id = ?').get(uid, songId(query.song));
    return { score: r ? r.score : null };
  });
  route('PUT', '/rating', true, ({ body, uid }) => {
    q('insert into ratings (user_id, song_id, score) values (?,?,?) on conflict (user_id, song_id) do update set score = excluded.score')
      .run(uid, songId(body.song), score(body.score));
    return { ok: true };
  });

  // Komentar
  route('GET', '/comments', true, ({ query }) => {
    const rows = q(`select c.id, c.user_id, c.parent_id, c.body, u.name from comments c
      join users u on u.id = c.user_id where c.song_id = ? order by c.created_at desc, c.id desc limit 200`)
      .all(songId(query.song));
    return rows.reverse();
  });
  route('POST', '/comments', true, ({ body, uid }) => {
    const song = songId(body.song);
    const text = str(body.body, 'Komentar', 1, 500);
    let parent = null;
    if (body.parent_id != null) {
      parent = idNum(body.parent_id);
      if (!q('select 1 from comments where id = ? and song_id = ?').get(parent, song)) throw bad('Komentar induk tidak ditemukan.');
    }
    const r = q('insert into comments (user_id, song_id, parent_id, body, created_at) values (?,?,?,?,?)')
      .run(uid, song, parent, text, Date.now());
    return { id: Number(r.lastInsertRowid) };
  });
  route('DELETE', '/comments/(\\d+)', true, ({ params, uid }) => {
    q('delete from comments where id = ? and user_id = ?').run(idNum(params[0]), uid);
    return { ok: true };
  });

  // Pengguna dan teman
  route('GET', '/users', true, ({ query, uid }) => {
    const s = String(query.q ?? '').replace(/[^\p{L}\p{N} _.]/gu, '').trim().slice(0, 30);
    if (!s) return [];
    return q(`select id, name from users where name like ? escape '\\' and id <> ? order by name limit 20`)
      .all(`%${likeEscape(s)}%`, uid);
  });

  route('GET', '/friendships', true, ({ uid }) => {
    const rows = q(`select f.id, f.requester, f.addressee, f.status, a.name as req_name, b.name as adr_name
      from friendships f join users a on a.id = f.requester join users b on b.id = f.addressee
      where f.requester = ?1 or f.addressee = ?1 order by f.created_at desc limit 200`).all(uid);
    return rows.map((r) => {
      const incoming = r.addressee === uid;
      return {
        id: r.id, accepted: r.status === 'accepted', incoming,
        other: incoming ? { id: r.requester, name: r.req_name } : { id: r.addressee, name: r.adr_name },
      };
    });
  });
  route('POST', '/friendships', true, ({ body, uid }) => {
    const other = str(body.addressee, 'Pengguna', 1, 60);
    if (other === uid) throw bad('Tidak bisa berteman dengan diri sendiri.');
    if (!stmt.userById.get(other)) throw new HttpError(404, 'Pengguna tidak ditemukan.');
    try {
      q('insert into friendships (requester, addressee, status, created_at) values (?,?,?,?)')
        .run(uid, other, 'pending', Date.now());
    } catch (e) {
      if (/UNIQUE/i.test(e.message)) throw new HttpError(409, 'Permintaan pertemanan sudah ada.');
      throw e;
    }
    return { ok: true };
  });
  route('POST', '/friendships/(\\d+)/accept', true, ({ params, uid }) => {
    const r = q("update friendships set status = 'accepted' where id = ? and addressee = ? and status = 'pending'")
      .run(idNum(params[0]), uid);
    if (!r.changes) throw new HttpError(404, 'Permintaan tidak ditemukan.');
    return { ok: true };
  });
  route('DELETE', '/friendships/(\\d+)', true, ({ params, uid }) => {
    q('delete from friendships where id = ? and (requester = ? or addressee = ?)').run(idNum(params[0]), uid, uid);
    return { ok: true };
  });

  // Chat
  route('GET', '/messages', true, ({ query, uid }) => {
    const f = str(query.friend, 'Teman', 1, 60);
    const rows = q(`select id, sender, body from messages
      where (sender = ?1 and receiver = ?2) or (sender = ?2 and receiver = ?1)
      order by created_at desc, id desc limit 100`).all(uid, f);
    return rows.reverse().map((r) => ({ id: r.id, mine: r.sender === uid, body: r.body }));
  });
  route('POST', '/messages', true, ({ body, uid }) => {
    const to = str(body.receiver, 'Penerima', 1, 60);
    const text = str(body.body, 'Pesan', 1, 1000);
    const ok = q(`select 1 from friendships where status = 'accepted'
      and ((requester = ?1 and addressee = ?2) or (requester = ?2 and addressee = ?1))`).get(uid, to);
    if (!ok) throw new HttpError(403, 'Hanya bisa mengirim pesan ke teman.');
    q('insert into messages (sender, receiver, body, created_at) values (?,?,?,?)').run(uid, to, text, Date.now());
    return { ok: true };
  });

  // Riwayat dengar
  route('POST', '/plays', true, ({ body, uid }) => {
    q('insert into plays (user_id, song_id, title, artist, played_at) values (?,?,?,?,?)')
      .run(uid, songId(body.song).slice(0, 300), optText(body.title, 200), optText(body.artist, 200), Date.now());
    return { ok: true };
  });

  route('GET', '/stats', true, ({ query }) => {
    const user = str(query.user, 'Pengguna', 1, 60);
    const tz = tzOf(query.tz);
    const c = (sql) => q(sql).get(user).n;
    return {
      friends: c("select count(*) n from friendships where status = 'accepted' and (requester = ?1 or addressee = ?1)"),
      songs: c('select count(distinct song_id) n from plays where user_id = ?'),
      plays: c('select count(*) n from plays where user_id = ?'),
      ratings: c('select count(*) n from ratings where user_id = ?'),
      streak: streaks(playTimes(user).map((t) => dayOf(t, tz)), tz).current,
    };
  });

  route('GET', '/progress', true, ({ query }) => {
    const user = str(query.user, 'Pengguna', 1, 60);
    const tz = tzOf(query.tz);
    return {
      comments: q('select count(*) n from comments where user_id = ?').get(user).n,
      top_song: q('select coalesce(max(c), 0) n from (select count(*) c from plays where user_id = ? group by song_id)').get(user).n,
      best_streak: streaks(playTimes(user).map((t) => dayOf(t, tz)), tz).best,
    };
  });

  route('GET', '/recap', true, ({ query, uid }) => {
    const from = dateParam(query.from, 'from'), to = dateParam(query.to, 'to');
    const tz = tzOf(query.tz);
    const lo = Date.parse(from) - 2 * 86400000, hi = Date.parse(to) + 3 * 86400000;
    const rows = q('select song_id, title, artist, played_at from plays where user_id = ? and played_at between ? and ? order by played_at')
      .all(uid, lo, hi)
      .map((r) => ({ ...r, day: dayOf(r.played_at, tz) }))
      .filter((r) => r.day >= from && r.day <= to);
    const bySong = new Map(), byArtist = new Map();
    for (const r of rows) {
      const s = bySong.get(r.song_id) ?? { song_id: r.song_id, title: null, artist: null, n: 0 };
      s.n++; if (r.title) s.title = r.title; if (r.artist) s.artist = r.artist;
      bySong.set(r.song_id, s);
      if (r.artist) byArtist.set(r.artist, (byArtist.get(r.artist) ?? 0) + 1);
    }
    return {
      plays: rows.length,
      songs: bySong.size,
      days: new Set(rows.map((r) => r.day)).size,
      top_songs: [...bySong.values()].sort((a, b) => b.n - a.n || (a.song_id < b.song_id ? -1 : 1)).slice(0, 5),
      top_artists: [...byArtist].map(([artist, n]) => ({ artist, n }))
        .sort((a, b) => b.n - a.n || (a.artist < b.artist ? -1 : 1)).slice(0, 5),
    };
  });

  route('GET', '/auto-playlist', true, ({ query, uid }) => {
    const kind = query.kind;
    if (!['top_month', 'top_all', 'recent'].includes(kind)) throw bad('Jenis tidak dikenal.');
    const since = kind === 'top_month' ? Date.now() - 30 * 86400000 : 0;
    const order = kind === 'recent' ? 'max(played_at) desc' : 'count(*) desc, song_id';
    return q(`select song_id, max(title) as title, max(artist) as artist from plays
      where user_id = ? and song_id like 'http%' and played_at > ? group by song_id order by ${order} limit 30`)
      .all(uid, since);
  });

  // Playlist publik
  route('PUT', '/playlists', true, ({ body, uid }) => {
    const name = str(body.name, 'Nama playlist', 1, 50);
    if (!Array.isArray(body.songs) || body.songs.length < 1 || body.songs.length > 200) throw bad('Playlist harus 1-200 lagu.');
    const json = JSON.stringify(body.songs);
    if (Buffer.byteLength(json) > 200000) throw bad('Playlist terlalu besar.');
    q(`insert into shared_playlists (owner, name, songs, song_count, updated_at) values (?,?,?,?,?)
      on conflict (owner, name) do update set songs = excluded.songs, song_count = excluded.song_count, updated_at = excluded.updated_at`)
      .run(uid, name, json, body.songs.length, Date.now());
    return { ok: true };
  });
  route('DELETE', '/playlists', true, ({ query, uid }) => {
    q('delete from shared_playlists where owner = ? and name = ?').run(uid, str(query.name, 'Nama playlist', 1, 50));
    return { ok: true };
  });
  route('GET', '/playlists/mine', true, ({ uid }) =>
    q('select name from shared_playlists where owner = ?').all(uid).map((r) => r.name));
  route('GET', '/playlists', true, ({ query }) => {
    const owner = query.owner ? str(query.owner, 'Pemilik', 1, 60) : null;
    return q(`select p.id, p.name, p.owner, u.name as owner_name, p.song_count as count
      from shared_playlists p join users u on u.id = p.owner
      where (?1 is null or p.owner = ?1) order by p.updated_at desc limit 30`).all(owner);
  });
  route('GET', '/playlists/(\\d+)/songs', true, ({ params }) => {
    const r = q('select songs from shared_playlists where id = ?').get(idNum(params[0]));
    return r ? JSON.parse(r.songs) : [];
  });
  route('GET', '/playlists/(\\d+)/rating', true, ({ params }) => {
    const r = q('select coalesce(round(avg(score), 1), 0) as average, count(*) as total from playlist_ratings where playlist_id = ?')
      .get(idNum(params[0]));
    return { average: r.average, total: r.total };
  });
  route('GET', '/playlists/(\\d+)/my-rating', true, ({ params, uid }) => {
    const r = q('select score from playlist_ratings where playlist_id = ? and user_id = ?').get(idNum(params[0]), uid);
    return { score: r ? r.score : null };
  });
  route('PUT', '/playlists/(\\d+)/rating', true, ({ params, body, uid }) => {
    const id = idNum(params[0]);
    const p = q('select owner from shared_playlists where id = ?').get(id);
    if (!p) throw new HttpError(404, 'Playlist tidak ditemukan.');
    if (p.owner === uid) throw new HttpError(403, 'Tidak bisa menilai playlist sendiri.');
    q(`insert into playlist_ratings (user_id, playlist_id, score) values (?,?,?)
      on conflict (user_id, playlist_id) do update set score = excluded.score`).run(uid, id, score(body.score));
    return { ok: true };
  });

  // ---------- server HTTP ----------
  async function readBody(req) {
    const chunks = [];
    let size = 0;
    for await (const c of req) {
      size += c.length;
      if (size > MAX_BODY) throw new HttpError(413, 'Permintaan terlalu besar.');
      chunks.push(c);
    }
    if (!size) return {};
    try {
      const v = JSON.parse(Buffer.concat(chunks).toString('utf8'));
      return v && typeof v === 'object' && !Array.isArray(v) ? v : {};
    } catch { throw bad('JSON tidak valid.'); }
  }

  const server = http.createServer(async (req, res) => {
    const send = (status, obj) => {
      const text = JSON.stringify(obj);
      res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Content-Length': Buffer.byteLength(text), 'Cache-Control': 'no-store' });
      res.end(text);
    };
    try {
      const url = new URL(req.url, 'http://x');
      const ip = req.headers['cf-connecting-ip'] || req.socket.remoteAddress || '?';
      for (const r of routes) {
        if (r.method !== req.method) continue;
        const m = r.re.exec(url.pathname);
        if (!m) continue;
        let uid = null;
        if (r.auth) {
          const h = req.headers.authorization || '';
          uid = h.startsWith('Bearer ') ? verifyAccess(h.slice(7)) : null;
          if (!uid || !stmt.userById.get(uid)) throw new HttpError(401, 'Silakan masuk lagi.');
        }
        const body = req.method === 'GET' || req.method === 'DELETE' ? {} : await readBody(req);
        const out = await r.fn({ query: Object.fromEntries(url.searchParams), body, params: m.slice(1), uid, ip });
        return send(200, out);
      }
      send(404, { error: 'Tidak ditemukan.' });
    } catch (e) {
      if (e instanceof HttpError) return send(e.status, { error: e.message });
      console.error(new Date().toISOString(), req.method, req.url, e);
      send(500, { error: 'Kesalahan server.' });
    }
  });
  server.requestTimeout = 30_000;

  return new Promise((resolve, reject) => {
    server.once('error', reject);
    server.listen(port, host, () => resolve({
      server, db, port: server.address().port,
      close: () => new Promise((r) => { clearInterval(sweep); server.close(() => { db.close(); r(); }); }),
    }));
  });
}

function loadSecret(dir) {
  if (process.env.SECRET) return process.env.SECRET;
  const f = path.join(dir, 'secret');
  if (fs.existsSync(f)) return fs.readFileSync(f, 'utf8').trim();
  const s = crypto.randomBytes(32).toString('hex');
  fs.writeFileSync(f, s, { mode: 0o600 });
  return s;
}

function migrate(db) {
  db.exec(`
    create table if not exists users (
      id text primary key, email text not null unique, pass text not null,
      name text not null check (length(name) between 1 and 30), created_at integer not null);
    create table if not exists refresh_tokens (
      token_hash text primary key, user_id text not null references users(id) on delete cascade, expires_at integer not null);
    create table if not exists ratings (
      user_id text not null references users(id) on delete cascade, song_id text not null,
      score integer not null check (score between 0 and 10), primary key (user_id, song_id));
    create index if not exists ratings_song on ratings (song_id);
    create table if not exists comments (
      id integer primary key autoincrement, user_id text not null references users(id) on delete cascade,
      song_id text not null, parent_id integer references comments(id) on delete cascade,
      body text not null, created_at integer not null);
    create index if not exists comments_song on comments (song_id, created_at);
    create table if not exists friendships (
      id integer primary key autoincrement,
      requester text not null references users(id) on delete cascade,
      addressee text not null references users(id) on delete cascade,
      status text not null default 'pending' check (status in ('pending','accepted')),
      created_at integer not null, check (requester <> addressee));
    create unique index if not exists friendships_pair on friendships (min(requester, addressee), max(requester, addressee));
    create index if not exists friendships_addressee on friendships (addressee);
    create table if not exists messages (
      id integer primary key autoincrement, sender text not null references users(id) on delete cascade,
      receiver text not null references users(id) on delete cascade, body text not null, created_at integer not null);
    create index if not exists messages_pair on messages (sender, receiver, created_at);
    create index if not exists messages_rev on messages (receiver, sender, created_at);
    create table if not exists plays (
      id integer primary key autoincrement, user_id text not null references users(id) on delete cascade,
      song_id text not null, title text, artist text, played_at integer not null);
    create index if not exists plays_user on plays (user_id, played_at);
    create table if not exists shared_playlists (
      id integer primary key autoincrement, owner text not null references users(id) on delete cascade,
      name text not null, songs text not null, song_count integer not null, updated_at integer not null,
      unique (owner, name));
    create index if not exists shared_playlists_updated on shared_playlists (updated_at desc);
    create table if not exists playlist_ratings (
      user_id text not null references users(id) on delete cascade,
      playlist_id integer not null references shared_playlists(id) on delete cascade,
      score integer not null check (score between 0 and 10), primary key (user_id, playlist_id));
  `);
}

module.exports = { start };

if (require.main === module) {
  const port = Number(process.env.PORT || 8080);
  start({ port, host: process.env.HOST || '0.0.0.0', dataDir: process.env.DATA_DIR || path.join(__dirname, 'data') })
    .then((s) => {
      console.log(`NafWave server jalan di port ${s.port}`);
      const stop = () => s.close().then(() => process.exit(0));
      process.on('SIGINT', stop);
      process.on('SIGTERM', stop);
    })
    .catch((e) => { console.error('Gagal start:', e.message); process.exit(1); });
}
