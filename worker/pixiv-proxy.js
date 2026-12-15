/**
 * Pexiov 的 Cloudflare Worker 反向代理。
 *
 * 路径约定（App 里「接口中转」填这个 Worker 的域名即可）：
 *   /api/*   -> https://app-api.pixiv.net/*
 *   /web/*   -> https://www.pixiv.net/*
 *   /img/*   -> https://i.pximg.net/*
 *   /oauth/* -> https://oauth.secure.pixiv.net/*
 *
 * 部署：Cloudflare Dashboard → Workers & Pages → Create Worker → 粘贴本文件 → Deploy，
 *      拿到 https://<name>.<account>.workers.dev 填进 App 设置。
 */
const ROUTES = [
  ['/api/', 'https://app-api.pixiv.net/'],
  ['/web/', 'https://www.pixiv.net/'],
  ['/img/', 'https://i.pximg.net/'],
  ['/oauth/', 'https://oauth.secure.pixiv.net/'],
]

export default {
  async fetch(request) {
    const url = new URL(request.url)
    const route = ROUTES.find(([prefix]) => url.pathname.startsWith(prefix))
    if (!route) {
      return new Response('Pexiov pixiv proxy is running', { status: 200 })
    }
    const [prefix, origin] = route
    const target = origin + url.pathname.slice(prefix.length) + url.search

    const headers = new Headers(request.headers)
    headers.delete('host')
    headers.delete('cf-connecting-ip')
    // 图片域必须带 pixiv 的 Referer
    if (origin.includes('i.pximg.net')) {
      headers.set('Referer', 'https://www.pixiv.net/')
    }

    const upstream = await fetch(target, {
      method: request.method,
      headers,
      body: request.method === 'GET' || request.method === 'HEAD' ? null : request.body,
      redirect: 'follow',
    })

    const out = new Headers(upstream.headers)
    out.set('Access-Control-Allow-Origin', '*')
    out.delete('content-security-policy')
    // 图片走边缘缓存，省流量也快
    if (origin.includes('i.pximg.net') && upstream.ok) {
      out.set('Cache-Control', 'public, max-age=86400')
    }
    return new Response(upstream.body, { status: upstream.status, headers: out })
  },
}
