// Local GitHub Releases-style feed used to test the ActiveDuels auto-updater without publishing.
// Usage:
//   FEED_PORT=8765 FEED_TAG=v9.9.9 FEED_JAR=path/to/ActiveDuels-9.9.9.jar node update-feed.js
// Optional: FEED_BAD_SHA=1 serves a wrong checksum on purpose; FEED_ETAG='"test-1"' adds an ETag.
const http = require('http');
const fs = require('fs');
const crypto = require('crypto');
const path = require('path');

const port = Number(process.env.FEED_PORT || 8765);
const tag = process.env.FEED_TAG || 'v9.9.9';
const version = tag.replace(/^v/i, '');
const jarPath = process.env.FEED_JAR || path.join(__dirname, 'ActiveDuels-9.9.9.jar');
const badSha = process.env.FEED_BAD_SHA === '1';
const etag = process.env.FEED_ETAG || '';
const jarName = `ActiveDuels-${version}.jar`;
const jarBytes = fs.readFileSync(jarPath);
const realSha = crypto.createHash('sha256').update(jarBytes).digest('hex');
const servedSha = badSha ? '0'.repeat(64) : realSha;
const base = `http://127.0.0.1:${port}`;

function log(line) {
  console.log(`[feed] ${line}`);
}

http.createServer((req, res) => {
  log(`${req.method} ${req.url} if-none-match=${req.headers['if-none-match'] || ''}`);
  if (req.url === '/releases/latest') {
    if (etag && req.headers['if-none-match'] === etag) {
      res.writeHead(304, { ETag: etag });
      res.end();
      return;
    }
    const body = JSON.stringify({
      tag_name: tag,
      name: `ActiveDuels ${tag}`,
      html_url: `https://example.invalid/releases/${tag}`,
      draft: false,
      prerelease: false,
      assets: [
        {
          name: jarName,
          browser_download_url: `${base}/${jarName}`,
          url: `${base}/api/assets/jar`,
          size: jarBytes.length,
          digest: `sha256:${servedSha}`,
          state: 'uploaded'
        },
        {
          name: `${jarName}.sha256`,
          browser_download_url: `${base}/${jarName}.sha256`,
          url: `${base}/api/assets/sha`,
          size: 88,
          state: 'uploaded'
        }
      ]
    });
    const headers = { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(body) };
    if (etag) headers.ETag = etag;
    res.writeHead(200, headers);
    res.end(body);
    return;
  }
  if (req.url === `/${jarName}`) {
    res.writeHead(200, {
      'Content-Type': 'application/java-archive',
      'Content-Length': jarBytes.length,
      'Last-Modified': 'Mon, 28 Dec 2026 00:00:00 GMT'
    });
    res.end(jarBytes);
    return;
  }
  if (req.url === `/${jarName}.sha256`) {
    const body = `${servedSha}  ${jarName}\n`;
    res.writeHead(200, { 'Content-Type': 'text/plain', 'Content-Length': Buffer.byteLength(body) });
    res.end(body);
    return;
  }
  res.writeHead(404, { 'Content-Type': 'text/plain' });
  res.end('not found');
}).listen(port, '127.0.0.1', () => {
  log(`listening on ${base} tag=${tag} jar=${jarName} size=${jarBytes.length} sha=${servedSha}`);
});
