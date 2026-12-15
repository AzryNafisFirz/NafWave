// Worker publish lagu NafWave: upload/stream/hapus ke R2 (bucket nafwave-songs).
// Pengguna diverifikasi lewat token login Supabase. Kunci R2 tidak ada di aplikasi.

const MAX_AUDIO = 30 * 1024 * 1024;
const MAX_COVER = 5 * 1024 * 1024;
const EXT = {
  'audio/mpeg': 'mp3', 'audio/mp4': 'm4a', 'audio/aac': 'aac', 'audio/ogg': 'ogg',
  'audio/opus': 'opus', 'audio/flac': 'flac', 'audio/wav': 'wav', 'audio/webm': 'webm',
  'image/jpeg': 'jpg', 'image/png': 'png', 'image/webp': 'webp',
};
const KEY_RE = /^[0-9a-f-]{36}\/[0-9a-f-]{36}\.[a-z0-9]{3,4}$/;

const cors = () => ({
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, HEAD, PUT, DELETE, OPTIONS',
  'Access-Control-Allow-Headers': 'Authorization, Content-Type, Range',
  'Access-Control-Expose-Headers': 'Content-Range, Accept-Ranges, Content-Length',
});
const json = (body, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json', ...cors() } });

async function getUser(request, env) {
  const auth = request.headers.get('Authorization') || '';
  if (!auth.startsWith('Bearer ')) return null;
  const r = await fetch(`${env.SUPABASE_URL}/auth/v1/user`, {
    headers: { Authorization: auth, apikey: env.SUPABASE_ANON_KEY },
  });
  if (!r.ok) return null;
  const u = await r.json();
  return u && u.id ? u : null;
}

async function upload(request, env, isAudio) {
  const user = await getUser(request, env);
  if (!user) return json({ error: 'unauthorized' }, 401);
  const type = (request.headers.get('Content-Type') || '').split(';')[0].trim().toLowerCase();
  const ext = EXT[type];
  if (!ext || isAudio !== type.startsWith('audio/')) return json({ error: 'unsupported_type' }, 415);
  const len = parseInt(request.headers.get('Content-Length') || '', 10);
  if (!len) return json({ error: 'length_required' }, 411);
  if (len > (isAudio ? MAX_AUDIO : MAX_COVER)) return json({ error: 'too_large' }, 413);
  const key = `${user.id}/${crypto.randomUUID()}.${ext}`;
  await env.SONGS.put(key, request.body, { httpMetadata: { contentType: type } });
  return json({ key, url: `${new URL(request.url).origin}/media/${key}` });
}

async function serve(request, env, key) {
  if (!KEY_RE.test(key)) return json({ error: 'bad_key' }, 400);
  const obj = await env.SONGS.get(key, { range: request.headers });
  if (!obj) return json({ error: 'not_found' }, 404);
  const headers = new Headers(cors());
  obj.writeHttpMetadata(headers);
  headers.set('ETag', obj.httpEtag);
  headers.set('Accept-Ranges', 'bytes');
  headers.set('Cache-Control', 'public, max-age=31536000, immutable');
  let status = 200;
  if (obj.range) {
    let offset = obj.range.offset ?? 0;
    let length = obj.range.length ?? obj.size - offset;
    if (obj.range.suffix !== undefined) { length = obj.range.suffix; offset = obj.size - length; }
    headers.set('Content-Range', `bytes ${offset}-${offset + length - 1}/${obj.size}`);
    headers.set('Content-Length', String(length));
    status = 206;
  } else {
    headers.set('Content-Length', String(obj.size));
  }
  return new Response(request.method === 'HEAD' ? null : obj.body, { status, headers });
}

async function remove(request, env, key) {
  if (!KEY_RE.test(key)) return json({ error: 'bad_key' }, 400);
  const user = await getUser(request, env);
  if (!user) return json({ error: 'unauthorized' }, 401);
  if (!key.startsWith(user.id + '/')) return json({ error: 'forbidden' }, 403);
  await env.SONGS.delete(key);
  return json({ deleted: true });
}

export default {
  async fetch(request, env) {
    const { pathname } = new URL(request.url);
    if (request.method === 'OPTIONS') return new Response(null, { headers: cors() });
    try {
      if (request.method === 'PUT' && pathname === '/upload/audio') return await upload(request, env, true);
      if (request.method === 'PUT' && pathname === '/upload/cover') return await upload(request, env, false);
      if (pathname.startsWith('/media/')) {
        const key = decodeURIComponent(pathname.slice(7));
        if (request.method === 'GET' || request.method === 'HEAD') return await serve(request, env, key);
        if (request.method === 'DELETE') return await remove(request, env, key);
      }
      return json({ error: 'not_found' }, 404);
    } catch (e) {
      return json({ error: 'server_error' }, 500);
    }
  },
};
